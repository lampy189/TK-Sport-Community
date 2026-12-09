using be_da.Application.DTOs;
using be_da.Application.Interfaces.Services;
using be_da.Presentation.Controllers;
using Microsoft.AspNetCore.Antiforgery;
using Microsoft.AspNetCore.Mvc;
using Moq;
using System.Security.Claims;
using Xunit;

namespace TKSC.Api.Tests;

/// <summary>
/// Unit Tests for InvitationsController
/// Based on PAY-02 Sponsored Invitations and UC-10/UC-11
/// 
/// Test Structure:
/// - UT-INV-01 to UT-INV-07: Send Invitation Tests
/// - UT-INV-08 to UT-INV-12: List/Query Invitation Tests  
/// - UT-INV-13 to UT-INV-18: Reply/Accept Invitation Tests
/// </summary>
public class InvitationsControllerTests
{
    private readonly Mock<IInvitationService> _mockInvitationService;
    private readonly Mock<IAntiforgery> _mockAntiforgery;
    private readonly InvitationsController _controller;
    private const long TestUserId = 100;
    private const long TestFriendId = 200;
    private const long TestSessionId = 1;

    public InvitationsControllerTests()
    {
        _mockInvitationService = new Mock<IInvitationService>();
        _mockAntiforgery = new Mock<IAntiforgery>();
        _controller = new InvitationsController(_mockInvitationService.Object, _mockAntiforgery.Object);
        
        // Setup default user claims
        var claims = new[] { new Claim(ClaimTypes.NameIdentifier, TestUserId.ToString()) };
        var identity = new ClaimsIdentity(claims);
        var principal = new ClaimsPrincipal(identity);
        _controller.ControllerContext = new ControllerContext
        {
            HttpContext = new DefaultHttpContext { User = principal }
        };
    }

    #region UT-INV-01: Send Invitation - Separate Payment (Normal)
    
    [Fact]
    public async Task UT_INV_01_SendInvitation_SeparatePayment_ReturnsOkWithPendingStatus()
    {
        // Arrange
        var request = new InviteSessionRequest(TestFriendId, "separate");
        var expectedInvitation = new OperationResult { Success = true, Data = new { invitationId = 1, status = "pending" } };
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()))
            .ReturnsAsync(expectedInvitation);

        // Act
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-02: Send Invitation - Sponsored (Normal)
    
    [Fact]
    public async Task UT_INV_02_SendInvitation_SponsoredPayment_CreatesWithPayerUserId()
    {
        // Arrange
        var request = new InviteSessionRequest(TestFriendId, "inviter");
        var expectedInvitation = new OperationResult { Success = true, Data = new { invitationId = 1, status = "pending", payerUserId = TestUserId } };
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()))
            .ReturnsAsync(expectedInvitation);

        // Act
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-03: Send Invitation - Invalid Payment Choice (Abnormal)
    
    [Theory]
    [InlineData("invalid")]
    [InlineData("both")]
    [InlineData("")]
    public async Task UT_INV_03_SendInvitation_InvalidPaymentChoice_ReturnsBadRequest(string paymentChoice)
    {
        // Arrange
        var request = new InviteSessionRequest(TestFriendId, paymentChoice);
        var errorResult = OperationResult.Invalid(new { code = "invalid_invitation", message = "Người thanh toán phải là người mời hoặc người nhận." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);

        // Assert
        var badRequestResult = Assert.IsType<BadRequestObjectResult>(result);
        Assert.Equal(400, badRequestResult.StatusCode);
    }

    #endregion

    #region UT-INV-04: Send Invitation - Invalid FriendPlayerId (Abnormal)
    
    [Theory]
    [InlineData(-1)]
    [InlineData(0)]
    public async Task UT_INV_04_SendInvitation_InvalidFriendId_ReturnsBadRequest(long invalidFriendId)
    {
        // Arrange
        var request = new InviteSessionRequest(invalidFriendId, "separate");
        
        // Act & Assert - Service validation should catch this
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);
        
        var badRequestResult = Assert.IsType<BadRequestObjectResult>(result);
        Assert.Equal(400, badRequestResult.StatusCode);
    }

    #endregion

    #region UT-INV-05: Send Invitation - No Friend Relationship (Abnormal)
    
    [Fact]
    public async Task UT_INV_05_SendInvitation_NoFriendship_ReturnsForbidden()
    {
        // Arrange
        var request = new InviteSessionRequest(999, "separate");
        var errorResult = OperationResult.Forbidden(new { code = "not_friend", message = "Bạn không phải là bạn bè của người này." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);

        // Assert
        var forbiddenResult = Assert.IsType<ObjectResult>(result);
        Assert.Equal(403, forbiddenResult.StatusCode);
    }

    #endregion

    #region UT-INV-06: Send Invitation - Session Not Found (Abnormal)
    
    [Fact]
    public async Task UT_INV_06_SendInvitation_SessionNotFound_ReturnsNotFound()
    {
        // Arrange
        var request = new InviteSessionRequest(TestFriendId, "separate");
        var errorResult = OperationResult.NotFound(new { code = "session_not_found", message = "Buổi chơi không tồn tại." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.SendAsync(TestUserId, 99999, request, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Send(99999, request, CancellationToken.None);

        // Assert
        var notFoundResult = Assert.IsType<NotFoundObjectResult>(result);
        Assert.Equal(404, notFoundResult.StatusCode);
    }

    #endregion

    #region UT-INV-07: Send Invitation - Session Status Invalid (Abnormal)
    
    [Fact]
    public async Task UT_INV_07_SendInvitation_SessionClosed_ReturnsConflict()
    {
        // Arrange
        var request = new InviteSessionRequest(TestFriendId, "separate");
        var errorResult = OperationResult.Conflict(new { code = "session_unavailable", message = "Buổi chơi không còn mở để mời." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.SendAsync(TestUserId, TestSessionId, request, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);

        // Assert
        var conflictResult = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflictResult.StatusCode);
    }

    #endregion

    #region UT-INV-08: List Invitations - Mixed Sent and Received (Normal)
    
    [Fact]
    public async Task UT_INV_08_ListInvitations_MixedSentAndReceived_ReturnsAllInvitations()
    {
        // Arrange
        var invitations = new List<SessionInvitation>
        {
            new(1, TestSessionId, 10, "Venue 1", "Court A", new DateOnly(2026, 12, 20), new TimeOnly(18, 0), "Badminton", 100000, TestUserId, "Me", TestFriendId, "Friend", TestUserId, "pending", DateTimeOffset.UtcNow.AddDays(1), null, null, null, null),
            new(2, TestSessionId + 1, 11, "Venue 2", "Court B", new DateOnly(2026, 12, 21), new TimeOnly(19, 0), "Pickleball", 150000, TestFriendId, "Friend", TestUserId, "Me", TestFriendId, "accepted", DateTimeOffset.UtcNow.AddDays(1), 100, 500, "pending", DateTimeOffset.UtcNow.AddMinutes(10))
        };
        
        _mockInvitationService.Setup(x => x.ListAsync(TestUserId, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(invitations));

        // Act
        var result = await _controller.List(CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.ListAsync(TestUserId, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-09: List Invitations - Empty (Normal)
    
    [Fact]
    public async Task UT_INV_09_ListInvitations_NoInvitations_ReturnsEmptyArray()
    {
        // Arrange
        var emptyList = new List<SessionInvitation>();
        
        _mockInvitationService.Setup(x => x.ListAsync(TestUserId, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(emptyList));

        // Act
        var result = await _controller.List(CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
    }

    #endregion

    #region UT-INV-10: List Candidates for Session (Normal)
    
    [Fact]
    public async Task UT_INV_10_GetCandidates_FriendsWithEligibility_ReturnsCandidateList()
    {
        // Arrange
        var candidates = new List<InvitationCandidate>
        {
            new(TestFriendId, "Friend 1", true, null),
            new(TestFriendId + 1, "Friend 2", false, "SKILL_INELIGIBLE"),
            new(TestFriendId + 2, "Friend 3", true, null)
        };
        
        _mockInvitationService.Setup(x => x.CandidatesAsync(TestUserId, TestSessionId, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(candidates));

        // Act
        var result = await _controller.Candidates(TestSessionId, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.CandidatesAsync(TestUserId, TestSessionId, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-11: List Candidates - No Friends (Normal)
    
    [Fact]
    public async Task UT_INV_11_GetCandidates_NoFriends_ReturnsEmptyList()
    {
        // Arrange
        var emptyCandidates = new List<InvitationCandidate>();
        
        _mockInvitationService.Setup(x => x.CandidatesAsync(TestUserId, TestSessionId, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(emptyCandidates));

        // Act
        var result = await _controller.Candidates(TestSessionId, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
    }

    #endregion

    #region UT-INV-12: List Eligible Sessions for Friend (Normal)
    
    [Fact]
    public async Task UT_INV_12_GetEligibleSessions_ReturnsSessionIds()
    {
        // Arrange
        var eligibleSessions = new List<long> { 1, 3, 5, 7 };
        
        _mockInvitationService.Setup(x => x.EligibleSessionIdsAsync(TestUserId, TestFriendId, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(eligibleSessions));

        // Act
        var result = await _controller.EligibleSessions(TestFriendId, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.EligibleSessionIdsAsync(TestUserId, TestFriendId, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-13: Reply Accept Invitation - Sponsored (Normal)
    
    [Fact]
    public async Task UT_INV_13_ReplyAccept_SponsoredInvitation_CreatesOrderAndReserveTicket()
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(true);
        var expectedTicket = new 
        { 
            orderId = 100L, 
            playerId = TestUserId, 
            payerId = TestFriendId,  // Inviter is payer
            ticketStatus = "reserved",
            expiresAt = DateTimeOffset.UtcNow.AddMinutes(15)
        };
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.ReplyAsync(TestUserId, invitationId, true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(expectedTicket));

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.ReplyAsync(TestUserId, invitationId, true, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-14: Reply Accept - Insufficient Skill Level (Abnormal)
    
    [Fact]
    public async Task UT_INV_14_ReplyAccept_InsufficientSkill_ReturnsConflict()
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(true);
        var errorResult = OperationResult.Conflict(new { code = "SKILL_INELIGIBLE", message = "Kỹ năng không đủ cho buổi này." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.ReplyAsync(TestUserId, invitationId, true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var conflictResult = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflictResult.StatusCode);
    }

    #endregion

    #region UT-INV-15: Reply Accept - Time Conflict (Abnormal)
    
    [Fact]
    public async Task UT_INV_15_ReplyAccept_TimeConflict_ReturnsConflict()
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(true);
        var errorResult = OperationResult.Conflict(new { code = "TIME_CONFLICT", message = "Bạn đã đăng ký buổi chơi trùng giờ." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.ReplyAsync(TestUserId, invitationId, true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var conflictResult = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflictResult.StatusCode);
    }

    #endregion

    #region UT-INV-16: Reply Accept - Session Full (Abnormal)
    
    [Fact]
    public async Task UT_INV_16_ReplyAccept_SessionFull_ReturnsConflict()
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(true);
        var errorResult = OperationResult.Conflict(new { code = "SESSION_FULL", message = "Buổi chơi đã đầy." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.ReplyAsync(TestUserId, invitationId, true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var conflictResult = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflictResult.StatusCode);
    }

    #endregion

    #region UT-INV-17: Reply Decline Invitation (Normal)
    
    [Fact]
    public async Task UT_INV_17_ReplyDecline_UpdatesInvitationStatus_ReturnsOk()
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(false);
        var expectedInvitation = new { status = "declined", respondedAt = DateTimeOffset.UtcNow };
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.ReplyAsync(TestUserId, invitationId, false, It.IsAny<CancellationToken>()))
            .ReturnsAsync(OperationResult.Success(expectedInvitation));

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var okResult = Assert.IsType<OkObjectResult>(result);
        Assert.Equal(200, okResult.StatusCode);
        _mockInvitationService.Verify(x => x.ReplyAsync(TestUserId, invitationId, false, It.IsAny<CancellationToken>()), Times.Once);
    }

    #endregion

    #region UT-INV-18: Reply Accept - Invalid Invitation Status (Abnormal)
    
    [Theory]
    [InlineData("accepted")]
    [InlineData("declined")]
    [InlineData("expired")]
    public async Task UT_INV_18_ReplyAccept_InvalidStatus_ReturnsConflict(string invalidStatus)
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(true);
        var errorResult = OperationResult.Conflict(new { code = "INVITATION_NOT_PENDING", message = "Lời mời không ở trạng thái chờ trả lời." });
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .Returns(Task.CompletedTask);
        _mockInvitationService.Setup(x => x.ReplyAsync(TestUserId, invitationId, true, It.IsAny<CancellationToken>()))
            .ReturnsAsync(errorResult);

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var conflictResult = Assert.IsType<ObjectResult>(result);
        Assert.Equal(409, conflictResult.StatusCode);
    }

    #endregion

    #region CSRF Protection Tests

    [Fact]
    public async Task SendInvitation_InvalidCsrf_ReturnsBadRequest()
    {
        // Arrange
        var request = new InviteSessionRequest(TestFriendId, "separate");
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .ThrowsAsync(new AntiforgeryValidationException("Invalid CSRF token"));

        // Act
        var result = await _controller.Send(TestSessionId, request, CancellationToken.None);

        // Assert
        var badRequestResult = Assert.IsType<BadRequestObjectResult>(result);
        Assert.Equal(400, badRequestResult.StatusCode);
    }

    [Fact]
    public async Task ReplyInvitation_InvalidCsrf_ReturnsBadRequest()
    {
        // Arrange
        var invitationId = 1L;
        var reply = new InvitationReply(true);
        
        _mockAntiforgery.Setup(x => x.ValidateRequestAsync(It.IsAny<HttpContext>()))
            .ThrowsAsync(new AntiforgeryValidationException("Invalid CSRF token"));

        // Act
        var result = await _controller.Reply(invitationId, reply, CancellationToken.None);

        // Assert
        var badRequestResult = Assert.IsType<BadRequestObjectResult>(result);
        Assert.Equal(400, badRequestResult.StatusCode);
    }

    #endregion
}
