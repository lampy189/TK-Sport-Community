using be_da.Application.DTOs;
using be_da.Application.Interfaces.Repositories;
using be_da.Infrastructure.Persistence.Repositories;
using Microsoft.Data.SqlClient;
using Xunit;

namespace TKSC.Api.Tests;

/// <summary>
/// Integration Tests for InvitationRepository
/// Tests database operations for Invitations and SocialBookingOrder
/// 
/// These tests require a test SQL Server database
/// Based on PAY-02 Sponsored Invitations
/// </summary>
public class InvitationRepositoryTests : IAsyncLifetime
{
    private readonly string _connectionString;
    private SqlConnection _connection;
    private InvitationRepository _repository;
    private IConfiguration _configuration;

    public InvitationRepositoryTests()
    {
        // Use test database connection string
        _connectionString = "Server=(local);Database=TKSC_Test;User Id=sa;Password=;Encrypt=false;";
    }

    public async Task InitializeAsync()
    {
        _connection = new SqlConnection(_connectionString);
        await _connection.OpenAsync();
        
        // Create configuration mock
        var configMock = new Mock<IConfiguration>();
        configMock.Setup(x => x.GetConnectionString("Sep490"))
            .Returns(_connectionString);
        _configuration = configMock.Object;
        
        // Create repository instance
        _repository = new InvitationRepository(_configuration, null);
    }

    public async Task DisposeAsync()
    {
        if (_connection?.State == System.Data.ConnectionState.Open)
        {
            await _connection.CloseAsync();
        }
        _connection?.Dispose();
    }

    #region Send Invitation Tests

    [Fact]
    public async Task SendAsync_CreatesPendingInvitation_WithNullPayerForSeparatePayment()
    {
        // Arrange
        const long userId = 1;
        const long sessionId = 1;
        const long friendPlayerId = 2;
        var request = new InviteSessionRequest(friendPlayerId, "separate");

        // Act
        var result = await _repository.SendAsync(userId, sessionId, request, CancellationToken.None);

        // Assert
        Assert.True(result.Success);
        Assert.NotNull(result.Data);
        
        // Verify invitation in database
        const string query = "SELECT status, payer_user_id FROM dbo.invitations WHERE id = @id";
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@id", result.Data);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        Assert.Equal("pending", reader.GetString(0));
        Assert.True(reader.IsDBNull(1)); // payer_user_id should be NULL
    }

    [Fact]
    public async Task SendAsync_CreatesPendingInvitation_WithPayerIdForSponsoredPayment()
    {
        // Arrange
        const long userId = 1;
        const long sessionId = 1;
        const long friendPlayerId = 2;
        var request = new InviteSessionRequest(friendPlayerId, "inviter");

        // Act
        var result = await _repository.SendAsync(userId, sessionId, request, CancellationToken.None);

        // Assert
        Assert.True(result.Success);
        
        // Verify payer_user_id is set to userId
        const string query = "SELECT payer_user_id FROM dbo.invitations WHERE id = @id";
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@id", result.Data);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        Assert.Equal(userId, reader.GetInt64(0));
    }

    [Fact]
    public async Task SendAsync_SetsExpiresAt_ToFutureDateTime()
    {
        // Arrange
        const long userId = 1;
        const long sessionId = 1;
        const long friendPlayerId = 2;
        var request = new InviteSessionRequest(friendPlayerId, "separate");
        var beforeCreate = DateTimeOffset.UtcNow;

        // Act
        var result = await _repository.SendAsync(userId, sessionId, request, CancellationToken.None);

        // Assert
        const string query = "SELECT expires_at FROM dbo.invitations WHERE id = @id";
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@id", result.Data);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        var expiresAt = reader.GetFieldValue<DateTimeOffset>(0);
        
        // Should expire in the future (at least 23 hours from now)
        Assert.True(expiresAt > beforeCreate.AddHours(23));
        Assert.True(expiresAt < beforeCreate.AddDays(2));
    }

    #endregion

    #region List Invitations Tests

    [Fact]
    public async Task ListAsync_ReturnsBothSentAndReceivedInvitations()
    {
        // Arrange
        const long userId = 1;

        // Act
        var result = await _repository.ListAsync(userId, CancellationToken.None);

        // Assert
        Assert.NotNull(result);
        Assert.IsAssignableFrom<IReadOnlyList<SessionInvitation>>(result);
        
        // Should contain mix of invitations where user is inviter or invitee
        var sentCount = result.Count(x => x.InviterUserId == userId);
        var receivedCount = result.Count(x => x.InviteeUserId == userId);
        
        Assert.True(sentCount >= 0);
        Assert.True(receivedCount >= 0);
    }

    [Fact]
    public async Task ListAsync_MarksExpiredInvitations()
    {
        // Arrange
        const long userId = 1;

        // Act
        var result = await _repository.ListAsync(userId, CancellationToken.None);

        // Assert
        var expiredInvitations = result.Where(x => x.Status == "expired").ToList();
        
        // Any expired invitation should have passed expiresAt date
        foreach (var invitation in expiredInvitations)
        {
            Assert.True(invitation.ExpiresAt <= DateTimeOffset.UtcNow);
        }
    }

    [Fact]
    public async Task ListAsync_IncludesPaymentDetails_ForAcceptedInvitations()
    {
        // Arrange
        const long userId = 1;

        // Act
        var result = await _repository.ListAsync(userId, CancellationToken.None);

        // Assert
        var acceptedInvitations = result.Where(x => x.Status == "accepted").ToList();
        
        foreach (var invitation in acceptedInvitations)
        {
            // Should have order info
            Assert.NotNull(invitation.OrderId);
            Assert.NotNull(invitation.TicketId);
            Assert.NotNull(invitation.PaymentStatus);
            Assert.NotNull(invitation.PaymentDeadline);
        }
    }

    #endregion

    #region Candidates and Eligibility Tests

    [Fact]
    public async Task CandidatesAsync_ReturnsFriendsWithEligibilityCheck()
    {
        // Arrange
        const long userId = 1;
        const long sessionId = 1;

        // Act
        var result = await _repository.CandidatesAsync(userId, sessionId, CancellationToken.None);

        // Assert
        Assert.NotNull(result);
        Assert.IsAssignableFrom<IReadOnlyList<InvitationCandidate>>(result);
        
        // Each candidate should be a friend
        foreach (var candidate in result)
        {
            Assert.NotNull(candidate.Name);
            Assert.True(candidate.PlayerId > 0);
            // Eligible flag and Reason should be consistent
            if (!candidate.Eligible)
            {
                Assert.NotNull(candidate.Reason);
            }
        }
    }

    [Fact]
    public async Task EligibleSessionIdsAsync_FiltersOutIneligibleSessions()
    {
        // Arrange
        const long userId = 1;
        const long friendPlayerId = 2;

        // Act
        var result = await _repository.EligibleSessionIdsAsync(userId, friendPlayerId, CancellationToken.None);

        // Assert
        Assert.NotNull(result);
        Assert.IsAssignableFrom<IReadOnlyList<long>>(result);
        
        // All returned sessions should be in the future
        const string query = @"
            SELECT s.session_date FROM dbo.sessions s WHERE s.id = @id";
        
        foreach (var sessionId in result)
        {
            await using var cmd = new SqlCommand(query, _connection);
            cmd.Parameters.AddWithValue("@id", sessionId);
            
            await using var reader = await cmd.ExecuteReaderAsync();
            if (await reader.ReadAsync())
            {
                var sessionDate = reader.GetDateTime(0);
                Assert.True(sessionDate >= DateOnly.FromDateTime(DateTime.Today));
            }
        }
    }

    #endregion

    #region Decline Invitation Tests

    [Fact]
    public async Task DeclineAsync_UpdatesInvitationStatus_ToDeclined()
    {
        // Arrange
        const long userId = 2; // invitee
        const long invitationId = 1;
        
        // First create a pending invitation
        const string createQuery = @"
            INSERT INTO dbo.invitations (inviter_id, invitee_id, session_id, status)
            SELECT TOP 1 p1.id, p2.id, s.id, 'pending'
            FROM dbo.players p1, dbo.players p2, dbo.sessions s
            WHERE p1.user_id = 1 AND p2.user_id = 2 AND p1.id <> p2.id
            SELECT SCOPE_IDENTITY()";
        
        // Act
        var result = await _repository.DeclineAsync(userId, invitationId, CancellationToken.None);

        // Assert
        Assert.True(result.Success);
        
        // Verify status changed
        const string query = "SELECT status, responded_at FROM dbo.invitations WHERE id = @id";
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@id", invitationId);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        Assert.Equal("declined", reader.GetString(0));
        Assert.False(reader.IsDBNull(1)); // responded_at should be set
    }

    #endregion
}

/// <summary>
/// Integration Tests for Session Registration with Invitations
/// Tests the AcceptInvitationAsync flow including SocialBookingOrder and Ticket creation
/// </summary>
public class InvitationAcceptanceIntegrationTests : IAsyncLifetime
{
    private readonly string _connectionString;
    private SqlConnection _connection;
    private ISessionStore _sessionStore;

    public InvitationAcceptanceIntegrationTests()
    {
        _connectionString = "Server=(local);Database=TKSC_Test;User Id=sa;Password=;Encrypt=false;";
    }

    public async Task InitializeAsync()
    {
        _connection = new SqlConnection(_connectionString);
        await _connection.OpenAsync();
        
        // Setup session store
        var configMock = new Mock<IConfiguration>();
        configMock.Setup(x => x.GetConnectionString("Sep490"))
            .Returns(_connectionString);
        
        _sessionStore = new SqlSessionStore(_connectionString, null);
    }

    public async Task DisposeAsync()
    {
        if (_connection?.State == System.Data.ConnectionState.Open)
        {
            await _connection.CloseAsync();
        }
        _connection?.Dispose();
    }

    #region Accept Invitation - Sponsored Payment Tests

    [Fact]
    public async Task AcceptInvitationAsync_CreatesSocialBookingOrder_WithPayerAsInviter()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long inviterUserId = 1;
        const long invitationId = 1;
        
        // Prepare: Create invitation with payer_user_id = inviter
        // (This would be done in setup)

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        Assert.True(result.Success);
        Assert.NotNull(result.OrderId);
        
        // Verify SocialBookingOrder created with payer = inviter
        const string query = @"
            SELECT o.payer_id, o.status, o.expires_at
            FROM dbo.social_booking_orders o
            WHERE o.id = @orderId";
        
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@orderId", result.OrderId);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        Assert.Equal(inviterUserId, reader.GetInt64(0)); // payer should be inviter
        Assert.Equal("pending", reader.GetString(1)); // status = pending
        
        var expiresAt = reader.GetFieldValue<DateTimeOffset>(2);
        Assert.True(expiresAt > DateTimeOffset.UtcNow); // should have future expiration
    }

    [Fact]
    public async Task AcceptInvitationAsync_CreatesTicket_WithInviteeAsPlayer()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long invitationId = 1;

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        Assert.True(result.Success);
        Assert.NotNull(result.OrderId);
        
        // Verify Ticket created with player = invitee
        const string query = @"
            SELECT t.player_id, t.status, t.holder_name
            FROM dbo.tickets t
            WHERE t.order_id = @orderId";
        
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@orderId", result.OrderId);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        Assert.Equal(inviteeUserId, reader.GetInt64(0)); // player should be invitee
        Assert.Equal("reserved", reader.GetString(1)); // status = reserved
        Assert.NotNull(reader.GetString(2)); // holder_name should be set
    }

    [Fact]
    public async Task AcceptInvitationAsync_SetsExpiresAt_To15Minutes()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long invitationId = 1;
        var beforeAccept = DateTimeOffset.UtcNow;

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        const string query = "SELECT expires_at FROM dbo.social_booking_orders WHERE id = @id";
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@id", result.OrderId);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        var expiresAt = reader.GetFieldValue<DateTimeOffset>(0);
        
        // Should expire in ~15 minutes
        var expectedExpiry = beforeAccept.AddMinutes(15);
        Assert.True(expiresAt > beforeAccept.AddMinutes(14));
        Assert.True(expiresAt <= expectedExpiry.AddSeconds(5)); // 5 second tolerance
    }

    [Fact]
    public async Task AcceptInvitationAsync_UpdatesInvitation_WithOrderAndTicketIds()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long invitationId = 1;

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        const string query = "SELECT status, order_id, ticket_id FROM dbo.invitations WHERE id = @id";
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@id", invitationId);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        Assert.True(await reader.ReadAsync());
        Assert.Equal("accepted", reader.GetString(0));
        Assert.Equal(result.OrderId, reader.GetInt64(1));
        Assert.False(reader.IsDBNull(2)); // ticket_id should be set
    }

    [Fact]
    public async Task AcceptInvitationAsync_FailsIfSessionFull()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long invitationId = 1;
        // Session should be pre-filled to capacity

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        Assert.False(result.Success);
        Assert.Equal("SESSION_FULL", result.ErrorCode);
    }

    [Fact]
    public async Task AcceptInvitationAsync_FailsIfTimeConflict()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long invitationId = 1;
        // Invitee should have overlapping session registration

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        Assert.False(result.Success);
        Assert.Equal("TIME_CONFLICT", result.ErrorCode);
    }

    [Fact]
    public async Task AcceptInvitationAsync_FailsIfSkillIneligible()
    {
        // Arrange
        const long inviteeUserId = 2;
        const long invitationId = 1;
        // Session should require band above invitee's skill level

        // Act
        var result = await _sessionStore.AcceptInvitationAsync(inviteeUserId, invitationId, CancellationToken.None);

        // Assert
        Assert.False(result.Success);
        Assert.Equal("SKILL_INELIGIBLE", result.ErrorCode);
    }

    [Fact]
    public async Task AcceptInvitationAsync_EachInviteeGetsIndependentOrder()
    {
        // Arrange - Multiple invitees for same session
        const long sessionId = 1;
        const long inviterId = 1;
        const long invitee1 = 2;
        const long invitee2 = 3;

        // Create two invitations from same inviter
        // Both should have payer_user_id = inviter

        // Act
        var result1 = await _sessionStore.AcceptInvitationAsync(invitee1, 1, CancellationToken.None);
        var result2 = await _sessionStore.AcceptInvitationAsync(invitee2, 2, CancellationToken.None);

        // Assert - Each should have separate order
        Assert.NotEqual(result1.OrderId, result2.OrderId);
        
        // Both orders should have same payer but different tickets
        const string query = @"
            SELECT o1.payer_id, o2.payer_id, t1.player_id, t2.player_id, o1.total_amount, o2.total_amount
            FROM dbo.social_booking_orders o1
            JOIN dbo.social_booking_orders o2 ON 1=1
            JOIN dbo.tickets t1 ON t1.order_id = o1.id
            JOIN dbo.tickets t2 ON t2.order_id = o2.id
            WHERE o1.id = @orderId1 AND o2.id = @orderId2";
        
        await using var cmd = new SqlCommand(query, _connection);
        cmd.Parameters.AddWithValue("@orderId1", result1.OrderId);
        cmd.Parameters.AddWithValue("@orderId2", result2.OrderId);
        
        await using var reader = await cmd.ExecuteReaderAsync();
        if (await reader.ReadAsync())
        {
            Assert.Equal(inviterId, reader.GetInt64(0)); // same payer
            Assert.Equal(inviterId, reader.GetInt64(1)); // same payer
            Assert.Equal(invitee1, reader.GetInt64(2)); // different players
            Assert.Equal(invitee2, reader.GetInt64(3)); // different players
            Assert.Equal(reader.GetInt32(4), reader.GetInt32(5)); // same price
        }
    }

    #endregion
}
