using be_da.Application.DTOs;
using System.Data;
using TKSC.Domain.Payments;
using Microsoft.Data.SqlClient;
using be_da.Application.Interfaces.Repositories;
using be_da.Domain.Entities;

namespace be_da.Infrastructure.Persistence.Repositories;
public sealed partial class SqlSessionStore(string connectionString, be_da.Application.Interfaces.External.IDataAccessContext? dataScope = null, RentalLimits? rentalLimits = null) : ISessionStore
{
    public async Task<IReadOnlyList<TimeSlotSummary>> GetTimeSlotsAsync(CancellationToken cancellationToken)
    {
        await using var connection = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(connection, cancellationToken, dataScope);
        const string sql = """
            SELECT id, start_time, end_time, label
            FROM dbo.time_slots
            WHERE label IS NULL OR label NOT LIKE 'RENTAL:%'
            ORDER BY start_time ASC, id ASC;
            """;
        await using var command = new SqlCommand(sql, connection);
        var slots = new List<TimeSlotSummary>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            var id = reader.GetInt64(0);
            var startTime = reader.GetTimeSpan(1);
            var endTime = reader.GetTimeSpan(2);
            var label = reader.IsDBNull(3) ? $"{startTime:hh\\:mm} - {endTime:hh\\:mm}" : reader.GetString(3);
            slots.Add(new TimeSlotSummary(id, startTime, endTime, label));
        }

        return slots;
    }

    public async Task<IReadOnlyList<VenueSummary>> GetVenuesAsync(CancellationToken cancellationToken)
    {
        await using var connection = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(connection, cancellationToken, dataScope);
        const string sql = """
            SELECT id, name, address
            FROM dbo.venues
            WHERE is_active = 1
            ORDER BY id ASC;
            """;
        await using var command = new SqlCommand(sql, connection);
        // Public login choices are filtered by CenterSelection using the freshly loaded account.
        var venues = new List<VenueSummary>();
        await using var reader = await command.ExecuteReaderAsync(cancellationToken);
        while (await reader.ReadAsync(cancellationToken))
        {
            venues.Add(new VenueSummary(Id: reader.GetInt64(0), Name: reader.GetString(1), Address: reader.IsDBNull(2) ? null : reader.GetString(2)));
        }

        return venues;
    }

    public async Task<IReadOnlyList<SessionSummary>> GetSessionsAsync(SessionFilter filter, long? currentUserId, CancellationToken cancellationToken)
    {
        await using var connection = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(connection, cancellationToken, dataScope);
        var sql = $"""
            SELECT 
                s.id, s.sport_id, sp.code AS sport_code, sp.name AS sport_name,
                s.court_id, c.name AS court_name, v.name AS venue_name,
                s.time_slot_id, ts.start_time, ts.end_time, ts.label AS time_label,
                s.session_date, s.band, s.capacity, dbo.OwnerEffectivePrice('session',s.id,s.price_vnd,SYSDATETIMEOFFSET()), s.status, s.created_by,
                CASE WHEN {OverlappingRental} THEN CONVERT(int, s.capacity) ELSE ISNULL(occ.occupied_count, 0) END AS occupied_places,
                v.id AS venue_id, v.address AS venue_address, skill.average_score, mine.current_score
            FROM dbo.sessions s
            JOIN dbo.sports sp ON sp.id = s.sport_id
            JOIN dbo.courts c ON c.id = s.court_id
            JOIN dbo.venues v ON v.id = c.venue_id
            JOIN dbo.time_slots ts ON ts.id = s.time_slot_id
            OUTER APPLY (
                SELECT CASE WHEN MAX(CASE WHEN o.order_code LIKE 'SBO-COURT-%' THEN 1 ELSE 0 END)=1 THEN s.capacity ELSE COUNT(*) END AS occupied_count
                FROM dbo.tickets t
                LEFT JOIN dbo.social_booking_orders o ON o.id = t.order_id
                WHERE t.session_id = s.id
                  AND (
                      LOWER(t.status) IN ('valid', 'paid', 'confirmed', 'checkedin')
                      OR (LOWER(t.status) IN ('pending', 'reserved') AND o.expires_at > SYSUTCDATETIME())
                  )
            ) occ
            {WorkflowSql.AverageSessionSkill}
            OUTER APPLY (
                SELECT psp.current_score FROM dbo.player_sport_profiles psp
                JOIN dbo.players p ON p.id=psp.player_id
                WHERE p.user_id=@viewer AND psp.sport_id=s.sport_id
            ) mine
            WHERE s.status IN ('Open','Published') AND (@status IS NULL OR s.status = @status)
              AND c.is_active=1 AND v.is_active=1
              AND (@sportId IS NULL OR s.sport_id = @sportId)
              AND (@sport IS NULL OR sp.code = @sport OR sp.name = @sport)
              AND (@sessionDate IS NULL OR s.session_date = @sessionDate)
              AND (@fromDate IS NULL OR s.session_date >= @fromDate)
              AND (@toDate IS NULL OR s.session_date <= @toDate)
              AND (@timeSlotId IS NULL OR s.time_slot_id = @timeSlotId)
              AND (@venueId IS NULL OR c.venue_id = @venueId) AND (@accessVenue IS NULL OR c.venue_id=@accessVenue)
              AND (@venue IS NULL OR v.name = @venue)
              AND (
                  @sessionType IS NULL
                  OR (LOWER(@sessionType) IN ('hourlycourt', 'hourly', '1h') AND DATEDIFF(MINUTE, ts.start_time, ts.end_time) <= 60)
                  OR (LOWER(@sessionType) IN ('social', '2h') AND DATEDIFF(MINUTE, ts.start_time, ts.end_time) > 60)
              )
            ORDER BY s.session_date ASC, ts.start_time ASC;
            """;
        await using var command = new SqlCommand(sql, connection);
        CenterAccess.Bind(command, dataScope, browsing: true);
        command.Parameters.Add("@viewer", SqlDbType.BigInt).Value = (object?)currentUserId ?? DBNull.Value;
        command.Parameters.Add("@status", SqlDbType.VarChar, 100).Value = (object? )filter.Status ?? DBNull.Value;
        command.Parameters.Add("@sportId", SqlDbType.BigInt).Value = (object? )filter.SportId ?? DBNull.Value;
        command.Parameters.Add("@sport", SqlDbType.NVarChar, 100).Value = (object? )filter.Sport ?? DBNull.Value;
        command.Parameters.Add("@sessionDate", SqlDbType.Date).Value = filter.Date.HasValue ? filter.Date.Value.ToDateTime(TimeOnly.MinValue) : DBNull.Value;
        command.Parameters.Add("@fromDate", SqlDbType.Date).Value = filter.FromDate.HasValue ? filter.FromDate.Value.ToDateTime(TimeOnly.MinValue) : DBNull.Value;
        command.Parameters.Add("@toDate", SqlDbType.Date).Value = filter.ToDate.HasValue ? filter.ToDate.Value.ToDateTime(TimeOnly.MinValue) : DBNull.Value;
        command.Parameters.Add("@timeSlotId", SqlDbType.BigInt).Value = (object? )filter.TimeSlotId ?? DBNull.Value;
        command.Parameters.Add("@venueId", SqlDbType.BigInt).Value = (object? )filter.VenueId ?? DBNull.Value;
        command.Parameters.Add("@venue", SqlDbType.NVarChar, 255).Value = (object? )filter.Venue ?? DBNull.Value;
        command.Parameters.Add("@sessionType", SqlDbType.VarChar, 50).Value = (object? )filter.SessionType ?? DBNull.Value;
        var rawSessions = new List<SessionSummary>();
        await using (var reader = await command.ExecuteReaderAsync(cancellationToken))
        {
            while (await reader.ReadAsync(cancellationToken))
            {
                rawSessions.Add(ReadSessionSummary(reader));
            }
        }

        return rawSessions;
    }

    public async Task<SessionDetails?> GetSessionByIdAsync(long id, long? currentUserId, CancellationToken cancellationToken)
    {
        await using var connection = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(connection, cancellationToken, dataScope);
        var sessionSql = $"""
            SELECT 
                s.id, s.sport_id, sp.code AS sport_code, sp.name AS sport_name,
                s.court_id, c.name AS court_name, v.name AS venue_name,
                s.time_slot_id, ts.start_time, ts.end_time, ts.label AS time_label,
                s.session_date, s.band, s.capacity, dbo.OwnerEffectivePrice('session',s.id,s.price_vnd,SYSDATETIMEOFFSET()), s.status, s.created_by,
                CASE WHEN {OverlappingRental} THEN CONVERT(int, s.capacity) ELSE ISNULL(occ.occupied_count, 0) END AS occupied_places,
                v.id AS venue_id, v.address AS venue_address, skill.average_score, mine.current_score
            FROM dbo.sessions s
            JOIN dbo.sports sp ON sp.id = s.sport_id
            JOIN dbo.courts c ON c.id = s.court_id
            JOIN dbo.venues v ON v.id = c.venue_id
            JOIN dbo.time_slots ts ON ts.id = s.time_slot_id
            OUTER APPLY (
                SELECT CASE WHEN MAX(CASE WHEN o.order_code LIKE 'SBO-COURT-%' THEN 1 ELSE 0 END)=1 THEN s.capacity ELSE COUNT(*) END AS occupied_count
                FROM dbo.tickets t
                LEFT JOIN dbo.social_booking_orders o ON o.id = t.order_id
                WHERE t.session_id = s.id
                  AND (
                      LOWER(t.status) IN ('valid', 'paid', 'confirmed', 'checkedin')
                      OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at > SYSUTCDATETIME())
                  )
            ) occ
            {WorkflowSql.AverageSessionSkill}
            OUTER APPLY (
                SELECT psp.current_score FROM dbo.player_sport_profiles psp
                JOIN dbo.players p ON p.id=psp.player_id
                WHERE p.user_id=@viewer AND psp.sport_id=s.sport_id
            ) mine
            WHERE s.id = @id AND s.status <> 'Rental' AND (@accessVenue IS NULL OR c.venue_id=@accessVenue);
            """;
        SessionSummary? summary = null;
        await using (var command = new SqlCommand(sessionSql, connection))
        {
            CenterAccess.Bind(command, dataScope, browsing: true);
            command.Parameters.Add("@viewer", SqlDbType.BigInt).Value = (object?)currentUserId ?? DBNull.Value;
            command.Parameters.Add("@id", SqlDbType.BigInt).Value = id;
            await using var reader = await command.ExecuteReaderAsync(cancellationToken);
            if (await reader.ReadAsync(cancellationToken))
            {
                summary = ReadSessionSummary(reader);
            }
        }

        if (summary == null)
            return null;
        // Fetch public participants
        const string participantsSql = """
            SELECT 
                t.id AS ticket_id,
                p.id AS player_id,
                u.full_name,
                p.avatar_url,
                psp.current_band,
                t.status AS ticket_status,
                psp.current_score,
                t.ticket_code,
                u.email
            FROM dbo.tickets t
            JOIN dbo.players p ON p.id = t.player_id
            JOIN dbo.users u ON u.id = p.user_id
            LEFT JOIN dbo.social_booking_orders o ON o.id = t.order_id
            LEFT JOIN dbo.player_sport_profiles psp ON psp.player_id = p.id AND psp.sport_id = @sportId
            WHERE t.session_id = @sessionId
              AND (
                  LOWER(t.status) IN ('valid', 'paid', 'confirmed', 'checkedin')
                  OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at > SYSUTCDATETIME())
              )
            ORDER BY t.id ASC;
            """;
        var participants = new List<SessionParticipant>();
        await using (var command = new SqlCommand(participantsSql, connection))
        {
            command.Parameters.Add("@sessionId", SqlDbType.BigInt).Value = id;
            command.Parameters.Add("@sportId", SqlDbType.BigInt).Value = summary.SportId;
            await using var reader = await command.ExecuteReaderAsync(cancellationToken);
            while (await reader.ReadAsync(cancellationToken))
            {
                var rawBand = reader.IsDBNull(4) ? null : reader.GetString(4);
                short? rawScore = reader.IsDBNull(6) ? null : reader.GetInt16(6);
                var ticketCode = reader.IsDBNull(7) ? null : reader.GetString(7);
                var isGuest = GroupTicketCode.IsGuest(ticketCode);
                var walkIn = !reader.IsDBNull(8) && reader.GetString(8).EndsWith("@counter.invalid", StringComparison.OrdinalIgnoreCase);
                participants.Add(new SessionParticipant(TicketId: reader.GetInt64(0), PlayerId: isGuest || walkIn ? 0 : reader.GetInt64(1),
                    FullName: isGuest ? "Khách đi cùng" : walkIn ? "Khách tại quầy" : reader.GetString(2),
                    AvatarUrl: isGuest || walkIn || reader.IsDBNull(3) ? null : reader.GetString(3),
                    CurrentBand: isGuest ? null : NormalizeBand(rawBand, rawScore), TicketStatus: reader.GetString(5)));
            }
        }

        return new SessionDetails(summary, participants);
    }

    public Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, CancellationToken cancellationToken) => RegisterCoreAsync(userId, sessionId, null, cancellationToken);
    public Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, CancellationToken ct) =>
        RegisterCoreAsync(userId, sessionId, null, ct, quantity: quantity);
    public Task<RegisterSessionResult> RegisterWholeCourtAsync(long userId, long sessionId, CancellationToken ct) =>
        RegisterCoreAsync(userId, sessionId, null, ct, wholeCourt: true);

    public Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, bool requestAssessment, CancellationToken ct)
        => RegisterCoreAsync(userId, sessionId, null, ct, quantity: quantity, requestAssessment: requestAssessment);

    public Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, bool requestAssessment, CancellationToken ct)
        => RegisterCoreAsync(userId, sessionId, expectedRevision, ct, quantity: quantity, requestAssessment: requestAssessment);

    public Task<RegisterSessionResult> RegisterZaloAsync(long userId, ZaloBookingConfirmation confirmation, CancellationToken ct)
        => RegisterCoreAsync(userId, confirmation.Quote.Id, null, ct, zalo: confirmation);
    public Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, CancellationToken cancellationToken) => RegisterCoreAsync(userId, sessionId, expectedRevision, cancellationToken);
    public Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, CancellationToken ct) =>
        RegisterCoreAsync(userId, sessionId, expectedRevision, ct, quantity: quantity);
    public Task<RegisterSessionResult> AcceptInvitationAsync(long userId, long invitationId, CancellationToken ct)
        => AcceptInvitationAsync(userId, invitationId, false, ct);

    public async Task<RegisterSessionResult> AcceptInvitationAsync(long userId, long invitationId, bool requestAssessment, CancellationToken ct)
    {
        await using var c = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(c,ct,dataScope);
        await WorkflowSql.RequireInvitations(c,null,ct);
        var session = await WorkflowSql.Scalar(c,null,"SELECT i.session_id FROM dbo.invitations i JOIN dbo.players p ON p.id=i.invitee_id WHERE i.id=@id AND p.user_id=@user",ct,("@id",invitationId),("@user",userId));
        return session==0 ? new(false,"INVITATION_NOT_FOUND","Không tìm thấy lời mời.") : await RegisterCoreAsync(userId,session,null,ct,invitationId,requestAssessment: requestAssessment);
    }
    private async Task<RegisterSessionResult> RegisterCoreAsync(long userId, long sessionId, long? lateRevision, CancellationToken cancellationToken, long? invitationId = null, ZaloBookingConfirmation? zalo = null, int quantity = 1, bool requestAssessment = false, CounterSessionRequest? counter = null, bool wholeCourt = false)
    {
        await using var connection = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(connection, cancellationToken, dataScope);
        await using var transaction = (SqlTransaction)await connection.BeginTransactionAsync(IsolationLevel.Serializable, cancellationToken);
        try
        {
            var result = await RegisterInTransactionAsync(connection, transaction, userId, sessionId, lateRevision, cancellationToken, invitationId, zalo, quantity, wholeCourt, requestAssessment: requestAssessment, counter: counter);
            if (result.Success) await transaction.CommitAsync(cancellationToken);
            return result;
        }
        catch (SqlException ex) when (ex.Number is 2601 or 2627 or 1205)
        {
            return new(false, "CONCURRENCY_CONFLICT", "Slot vừa thay đổi. Vui lòng tải lại và thử lại.");
        }
    }

    public async Task<RegisterSessionResult> RegisterCourtSlotsAsync(long userId, IReadOnlyList<long> sessionIds, bool needsReferee, CancellationToken ct)
    {
        if (sessionIds.Count == 0 || sessionIds.Count > 12 || sessionIds.Any(id => id <= 0) || sessionIds.Distinct().Count() != sessionIds.Count)
            return new(false, "INVALID_SLOTS", "Chọn từ 1 đến 12 slot liên tiếp của cùng một sân.");
        await using var connection = new SqlConnection(connectionString);
        await be_da.Infrastructure.Persistence.SportCenterConnection.OpenAsync(connection, ct, dataScope);
        await using var transaction = (SqlTransaction)await connection.BeginTransactionAsync(IsolationLevel.Serializable, ct);
        try
        {
            var slots = new List<WholeCourtSlot>();
            foreach (var id in sessionIds.Order())
            {
                await using var cmd = WorkflowSql.Command(connection, transaction, """
                    SELECT s.court_id,s.sport_id,s.session_date,ts.start_time,ts.end_time
                    FROM dbo.sessions s WITH(UPDLOCK,HOLDLOCK) JOIN dbo.time_slots ts ON ts.id=s.time_slot_id
                    JOIN dbo.courts c ON c.id=s.court_id
                    WHERE s.id=@id AND (@center IS NULL OR c.venue_id=@center)
                    """, ("@id", id), ("@center", (object?)CenterAccess.BrowsingVenue(dataScope) ?? DBNull.Value));
                await using var row = await cmd.ExecuteReaderAsync(ct);
                if (!await row.ReadAsync(ct)) return new(false, "SESSION_NOT_FOUND", "Không tìm thấy slot tại cơ sở đang chọn.");
                slots.Add(new(id, row.GetInt64(0), row.GetInt64(1), DateOnly.FromDateTime(row.GetDateTime(2)), row.GetTimeSpan(3), row.GetTimeSpan(4)));
            }
            if (!WholeCourtBooking.AreConsecutive(slots))
                return new(false, "NON_CONSECUTIVE_SLOTS", "Các slot phải cùng sân, cùng ngày, cùng môn và nối tiếp nhau.");
            RegisterSessionResult? result = null;
            foreach (var slot in slots.OrderBy(s => s.Start))
            {
                result = await RegisterInTransactionAsync(connection, transaction, userId, slot.Id, null, ct,
                    wholeCourt: true, needsReferee: needsReferee, previousOrder: result);
                if (!result.Success) return result;
            }
            await transaction.CommitAsync(ct);
            return result!;
        }
        catch (SqlException ex) when (ex.Number is 2601 or 2627 or 1205)
        {
            return new(false, "CONCURRENCY_CONFLICT", "Slot vừa có người đặt. Vui lòng tải lại và chọn lại.");
        }
    }

    private async Task<RegisterSessionResult> RegisterInTransactionAsync(SqlConnection connection, SqlTransaction transaction,
        long userId, long sessionId, long? lateRevision, CancellationToken cancellationToken, long? invitationId = null,
        ZaloBookingConfirmation? zalo = null, int quantity = 1, bool wholeCourt = false, bool needsReferee = false, RegisterSessionResult? previousOrder = null, bool requestAssessment = false, CounterSessionRequest? counter = null, bool flexibleRental = false)
    {
        if (quantity is < 1 or > 8) return new(false, "INVALID_QUANTITY", "Số vé phải từ 1 đến 8.");
            if (zalo is not null)
            {
                await using var identity = new SqlCommand("SELECT COUNT(*) FROM dbo.zalo_customers WITH(UPDLOCK,HOLDLOCK) WHERE id=@customer AND user_id=@user", connection, transaction);
                identity.Parameters.AddWithValue("@customer",zalo.CustomerId);
                identity.Parameters.AddWithValue("@user",userId);
                if (Convert.ToInt32(await identity.ExecuteScalarAsync(cancellationToken))!=1)
                    return new(false,"ZALO_IDENTITY_INVALID","Không tìm thấy hồ sơ của người nhắn.");
                await using var existing = new SqlCommand("SELECT order_id FROM dbo.zalo_booking_orders WITH(UPDLOCK,HOLDLOCK) WHERE customer_id=@customer AND confirmation_message_id=@message",connection,transaction);
                existing.Parameters.AddWithValue("@customer",zalo.CustomerId);
                existing.Parameters.AddWithValue("@message",zalo.MessageId);
                if (await existing.ExecuteScalarAsync(cancellationToken) is long prior)
                    return new(true,null,"Đơn đã được tạo.",OrderId:prior);
                if(zalo.ExpiresAt<=DateTimeOffset.UtcNow)
                    return new(false,"QUOTE_EXPIRED","Báo giá đã hết hạn. Vui lòng chọn lại vé.");
            }
            // Serialize contenders on the session before taking any player locks.
            var sessionLockSql = $"""
                SELECT s.id, s.sport_id, s.band, s.capacity, dbo.OwnerEffectivePrice('session',s.id,s.price_vnd,@quoteAt), s.status, s.session_date, ts.start_time, ts.end_time, dbo.OwnerPriceVersion('session',s.id,@quoteAt),c.id,c.venue_id
                FROM dbo.sessions s WITH (UPDLOCK, HOLDLOCK)
                JOIN dbo.time_slots ts ON ts.id = s.time_slot_id
                JOIN dbo.courts c ON c.id=s.court_id JOIN dbo.venues v ON v.id=c.venue_id
                  WHERE s.id = @sessionId AND v.is_active=1 AND c.is_active=1
                    AND (@selectedCenter IS NULL OR c.venue_id=@selectedCenter)
                    AND (@flexible=1 OR NOT ({OverlappingRental}));
                """;
            long sportId;
            short capacity;
            int priceVnd;
            long? priceVersionId;
            var quoteAt=DateTimeOffset.UtcNow;
            string sessionStatus;
            DateOnly sessionDate;
            TimeSpan startTime;
            TimeSpan endTime;
            await using (var sessionCmd = new SqlCommand(sessionLockSql, connection, transaction))
            {
                sessionCmd.Parameters.AddWithValue("@quoteAt",quoteAt);
                sessionCmd.Parameters.AddWithValue("@flexible", flexibleRental);
                sessionCmd.Parameters.Add("@sessionId", SqlDbType.BigInt).Value = sessionId;
                sessionCmd.Parameters.Add("@late", SqlDbType.Bit).Value = lateRevision.HasValue;
                sessionCmd.Parameters.Add("@selectedCenter", SqlDbType.BigInt).Value = (object? )CenterAccess.BrowsingVenue(dataScope) ?? DBNull.Value;
                await using var reader = await sessionCmd.ExecuteReaderAsync(cancellationToken);
                if (!await reader.ReadAsync(cancellationToken))
                    return new RegisterSessionResult(false, "SESSION_NOT_FOUND", "Buổi chơi không tồn tại.");

                sportId = reader.GetInt64(1);
                capacity = reader.GetInt16(3);
                priceVnd = reader.GetInt32(4);
                sessionStatus = reader.GetString(5);
                sessionDate = DateOnly.FromDateTime(reader.GetDateTime(6));
                startTime = reader.GetTimeSpan(7);
                endTime = reader.GetTimeSpan(8);
                priceVersionId=reader.IsDBNull(9)?null:reader.GetInt64(9);
                if(zalo is not null && (zalo.Quote.PriceVnd!=priceVnd || zalo.Quote.SportId!=sportId
                    || zalo.Quote.SessionDate!=sessionDate || zalo.Quote.StartTime!=startTime || zalo.Quote.EndTime!=endTime
                    || zalo.Quote.CourtId!=reader.GetInt64(10) || zalo.Quote.VenueId!=reader.GetInt64(11)))
                    return new(false,"QUOTE_CHANGED","Giá hoặc lịch vừa thay đổi. Vui lòng chọn lại vé để xác nhận thông tin mới.");
            }

            var staffId = counter is null ? (long?)null : userId;
            var counterCode = counter is null ? null : $"SBO-POS-{staffId}-{counter.RequestId:N}";
            if (counter is not null)
            {
                var previous = await FindCounterSaleAsync(connection, transaction, sessionId, counterCode!, cancellationToken);
                if (previous is not null)
                    return previous;
                if (checked(priceVnd * quantity) != counter.ReceivedAmount)
                    return new(false, "COUNTER_PRICE_CHANGED", "Số tiền nhận phải đúng tổng tiền vé hiện tại.");

                userId = await ResolveCounterPlayerAsync(connection, transaction, counter, cancellationToken);
                if (userId == 0)
                    return new(false, "PLAYER_NOT_FOUND", "Không tìm thấy tài khoản người chơi đang hoạt động theo email.");
            }

            // Find player ID for user
            long playerId;
            await using (var playerCmd = new SqlCommand("SELECT p.id FROM dbo.players p WITH (UPDLOCK,HOLDLOCK) JOIN dbo.users u ON u.id=p.user_id WHERE p.user_id=@userId AND LOWER(u.status)='active' AND u.deleted_at IS NULL;", connection, transaction))
            {
                playerCmd.Parameters.Add("@userId", SqlDbType.BigInt).Value = userId;
                var res = await playerCmd.ExecuteScalarAsync(cancellationToken);
                if (res == null)
                {
                    return new RegisterSessionResult(false, "REGISTRATION_INELIGIBLE", "Tài khoản người chơi không hoạt động.");
                }

                playerId = Convert.ToInt64(res);
            }

            var payerId = userId;
            // Consent and the hold share a transaction; only the invitee can accept.
            if (invitationId.HasValue)
            {
                await WorkflowSql.RequireInvitations(connection,transaction,cancellationToken);
                await using var invite = WorkflowSql.Command(connection,transaction,"""
                    SELECT i.status,i.expires_at,i.payer_user_id,i.order_id,i.ticket_id,o.order_code,t.ticket_code,t.amount_vnd,o.expires_at,inviter.user_id
                    FROM dbo.invitations i WITH(UPDLOCK,HOLDLOCK) JOIN dbo.players p ON p.id=i.invitee_id
                    JOIN dbo.players inviter ON inviter.id=i.inviter_id
                    LEFT JOIN dbo.social_booking_orders o ON o.id=i.order_id LEFT JOIN dbo.tickets t ON t.id=i.ticket_id
                    WHERE i.id=@id AND p.user_id=@user AND i.session_id=@session;
                    """,("@id",invitationId.Value),("@user",userId),("@session",sessionId));
                await using var row=await invite.ExecuteReaderAsync(cancellationToken);
                if(!await row.ReadAsync(cancellationToken)) return new(false,"INVITATION_NOT_FOUND","Không tìm thấy lời mời.");
                if(string.Equals(row.GetString(0),"accepted",StringComparison.OrdinalIgnoreCase) && !row.IsDBNull(3) && !row.IsDBNull(4))
                    return new(true,null,"Lời mời đã được chấp nhận.",null,row.GetInt64(3),row.GetString(5),row.GetInt64(4),row.GetString(6),row.GetInt32(7),row.GetFieldValue<DateTimeOffset>(8));
                if(!string.Equals(row.GetString(0),"pending",StringComparison.OrdinalIgnoreCase) || row.IsDBNull(1) || row.GetFieldValue<DateTimeOffset>(1)<=DateTimeOffset.UtcNow || row.IsDBNull(2))
                    return new(false,"INVITATION_EXPIRED","Lời mời đã xử lý hoặc hết hạn.");
                payerId = row.GetInt64(2);
                if (payerId != userId && payerId != row.GetInt64(9))
                    return new(false, "PAYER_UNAVAILABLE", "Người thanh toán không hợp lệ.");
            }

            if (flexibleRental ? sessionStatus != "Rental" :
                !string.Equals(sessionStatus, "Open", StringComparison.OrdinalIgnoreCase) && !string.Equals(sessionStatus, "Published", StringComparison.OrdinalIgnoreCase) && !(lateRevision.HasValue && string.Equals(sessionStatus, "ongoing", StringComparison.OrdinalIgnoreCase)))
            {
                return new RegisterSessionResult(false, "SESSION_NOT_OPEN", "Buổi chơi chưa mở hoặc đã kết thúc đăng ký.");
            }

            var nowVn = DateTimeOffset.UtcNow.ToOffset(TimeSpan.FromHours(7)).DateTime;
            var sessionStartVn = sessionDate.ToDateTime(TimeOnly.FromTimeSpan(startTime));
            var now = DateTimeOffset.UtcNow;
            var endsAt = TKSC.Domain.Payments.LateEntryRules.End(sessionDate, TimeOnly.FromTimeSpan(endTime));
            if(!lateRevision.HasValue && !wholeCourt)
            {
                var reason=await WorkflowSql.Eligibility(connection,transaction,sessionId,playerId,cancellationToken);
                if(reason is not null) return new(false,reason.Contains("giữ chỗ",StringComparison.Ordinal)?"ALREADY_REGISTERED":reason.Contains("đủ người",StringComparison.Ordinal)?"SESSION_FULL":"REGISTRATION_INELIGIBLE",reason);
            }
            if(await WorkflowSql.Scalar(connection,transaction,"SELECT COUNT(*) FROM dbo.users u JOIN dbo.roles r ON r.id=u.role_id WHERE u.id=@payer AND u.deleted_at IS NULL AND LOWER(u.status)='active' AND r.code='Player'",cancellationToken,("@payer",payerId))!=1)
                return new(false,"PAYER_UNAVAILABLE","Người thanh toán không còn hoạt động.");
            if (lateRevision.HasValue)
            {
                await LateEntrySql.RequireSchema(connection, transaction, cancellationToken);
                if (!TKSC.Domain.Payments.LateEntryRules.Running(TKSC.Domain.Payments.LateEntryRules.End(sessionDate, TimeOnly.FromTimeSpan(startTime)), endsAt, sessionStatus, now))
                    return new(false, "LATE_ENTRY_ENDED", "Buổi chưa bắt đầu hoặc đã kết thúc, không thể mua suất giờ lẻ.");
                await using (var retry = new SqlCommand("""
                    SELECT TOP(1) o.id,o.order_code,t.id,t.ticket_code,o.total_amount,o.expires_at,t.amount_vnd
                    FROM dbo.tickets t JOIN dbo.late_entry_tickets lt ON lt.ticket_id=t.id
                    JOIN dbo.social_booking_orders o ON o.id=t.order_id
                    WHERE t.session_id=@session AND t.player_id=@player AND o.payer_id=@user
                      AND LOWER(t.status) IN ('pending','reserved') AND LOWER(o.status)='pending' AND o.expires_at>@now
                    ORDER BY o.id DESC, t.id ASC
                    """, connection, transaction))
                {
                    retry.Parameters.AddWithValue("@session", sessionId);
                    retry.Parameters.AddWithValue("@player", playerId);
                    retry.Parameters.AddWithValue("@user", userId);
                    retry.Parameters.AddWithValue("@now", now);
                    await using var previous = await retry.ExecuteReaderAsync(cancellationToken);
                    if (await previous.ReadAsync(cancellationToken))
                        return new(true, null, "Tiếp tục thanh toán chỗ đang giữ.", null, previous.GetInt64(0), previous.GetString(1), previous.GetInt64(2), previous.GetString(3), previous.GetInt32(4), previous.GetFieldValue<DateTimeOffset>(5))
                        {
                            BeforeVatVnd = previous.GetInt32(6) > 0 ? VatBreakdown.Net(previous.GetInt32(6)) * (previous.GetInt32(4) / previous.GetInt32(6)) : 0
                        };
                }

                if (await WorkflowSql.Scalar(connection, transaction,
                    "SELECT COUNT(*) FROM dbo.late_entry_offers WHERE session_id=@session AND is_open=0",
                    cancellationToken, ("@session", sessionId)) != 0)
                    return new(false, "LATE_ENTRY_PAUSED", "Quản lý đã tạm dừng bán vé giờ lẻ cho buổi này.");

                var quote = TKSC.Domain.Payments.LateEntryRules.Quote(TKSC.Domain.Payments.LateEntryRules.End(sessionDate, TimeOnly.FromTimeSpan(startTime)), endsAt, sessionStatus, now, priceVnd);
                if (quote is null)
                    return new(false, "LATE_ENTRY_CLOSED", "Buổi không còn đủ điều kiện bán vé giờ lẻ.");
                if (quote.Revision != lateRevision.Value)
                    return new(false, "LATE_ENTRY_CHANGED", "Giá theo thời gian vừa thay đổi. Tải lại và xác nhận giá mới.");
                priceVnd = quote.PriceVnd;
                // A read never writes an offer. Materialize its automatic quote atomically
                // with the first hold, under the session lock, for the ticket's FK/history.
                await using (var offerCmd = new SqlCommand("""
                    IF EXISTS(SELECT 1 FROM dbo.late_entry_offers WHERE session_id=@session)
                      UPDATE dbo.late_entry_offers SET max_tickets=@capacity,price_vnd=@price,
                        revision=@revision,updated_by=@actor,updated_at=@now WHERE session_id=@session;
                    ELSE INSERT dbo.late_entry_offers(session_id,max_tickets,price_vnd,is_open,revision,updated_by,updated_at)
                      VALUES(@session,@capacity,@price,1,@revision,@actor,@now);
                    """, connection, transaction))
                {
                    offerCmd.Parameters.AddWithValue("@session", sessionId);
                    offerCmd.Parameters.AddWithValue("@capacity", Math.Min((int)capacity, 8));
                    offerCmd.Parameters.AddWithValue("@price", priceVnd);
                    offerCmd.Parameters.AddWithValue("@revision", quote.Revision);
                    offerCmd.Parameters.AddWithValue("@actor", userId);
                    offerCmd.Parameters.AddWithValue("@now", now);
                    await offerCmd.ExecuteNonQueryAsync(cancellationToken);
                }

                if (!await LateEntrySql.Eligible(connection, transaction, sessionId, playerId, now, cancellationToken))
                    return new(false, "REGISTRATION_INELIGIBLE", "Tài khoản không hoạt động hoặc đã có vé trùng giờ.");
            }

            if (!lateRevision.HasValue && sessionStartVn <= nowVn)
            {
                return new RegisterSessionResult(false, "SESSION_PAST_START", "Buổi chơi đã qua thời điểm bắt đầu và đã khóa đăng ký.");
            }

            if (!lateRevision.HasValue)
            {
                await using var conflict = new SqlCommand("""
                    SELECT COUNT(*) FROM dbo.tickets t WITH (UPDLOCK,HOLDLOCK)
                    JOIN dbo.social_booking_orders o ON o.id=t.order_id
                    JOIN dbo.sessions s ON s.id=t.session_id
                    JOIN dbo.time_slots ts ON ts.id=s.time_slot_id
                    WHERE t.player_id=@player AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%') AND t.session_id<>@session AND s.session_date=@date
                      AND LOWER(s.status) NOT IN ('cancelled','suspended','completed')
                      AND ts.start_time<@end AND ts.end_time>@start
                      AND (LOWER(t.status) IN ('confirmed','checkedin','valid','paid')
                        OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>@now));
                    """, connection, transaction);
                conflict.Parameters.AddWithValue("@player", playerId);
                conflict.Parameters.AddWithValue("@session", sessionId);
                conflict.Parameters.AddWithValue("@date", sessionDate.ToDateTime(TimeOnly.MinValue));
                conflict.Parameters.AddWithValue("@start", startTime);
                conflict.Parameters.AddWithValue("@end", endTime);
                conflict.Parameters.AddWithValue("@now", now);
                if (Convert.ToInt32(await conflict.ExecuteScalarAsync(cancellationToken)) > 0)
                    return new(false, "TIME_CONFLICT", "Bạn đã có vé hoặc giữ chỗ trùng giờ.");
            }

            // Check if player already registered
            await using (var checkCmd = new SqlCommand("""
                SELECT COUNT(*)
                FROM dbo.tickets t WITH (UPDLOCK, HOLDLOCK)
                LEFT JOIN dbo.social_booking_orders o WITH (UPDLOCK, HOLDLOCK) ON o.id = t.order_id
                WHERE t.session_id = @sessionId AND t.player_id = @playerId
                  AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%')
                  AND (
                      LOWER(t.status) IN ('valid', 'paid', 'confirmed', 'checkedin')
                      OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at > SYSUTCDATETIME())
                  );
                """, connection, transaction))
            {
                checkCmd.Parameters.Add("@sessionId", SqlDbType.BigInt).Value = sessionId;
                checkCmd.Parameters.Add("@playerId", SqlDbType.BigInt).Value = playerId;
                if (Convert.ToInt32(await checkCmd.ExecuteScalarAsync(cancellationToken)) > 0)
                {
                    return new RegisterSessionResult(false, "ALREADY_REGISTERED", "Bạn đã có vé hoặc đang giữ chỗ cho buổi chơi này.");
                }
            }

            // Bước B: Check Available Slots
            int occupiedCount;
            await using (var occCmd = new SqlCommand("""
                SELECT CASE WHEN MAX(CASE WHEN o.order_code LIKE 'SBO-COURT-%' THEN 1 ELSE 0 END)=1 THEN @capacity ELSE COUNT(*) END
                FROM dbo.tickets t WITH (UPDLOCK, HOLDLOCK)
                LEFT JOIN dbo.social_booking_orders o WITH (UPDLOCK, HOLDLOCK) ON o.id = t.order_id
                WHERE t.session_id = @sessionId
                  AND (
                      LOWER(t.status) IN ('valid', 'paid', 'confirmed', 'checkedin')
                      OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at > SYSUTCDATETIME())
                  );
                """, connection, transaction))
            {
                occCmd.Parameters.Add("@sessionId", SqlDbType.BigInt).Value = sessionId;
                occCmd.Parameters.Add("@capacity", SqlDbType.Int).Value = capacity;
                occupiedCount = Convert.ToInt32(await occCmd.ExecuteScalarAsync(cancellationToken));
            }

            if (wholeCourt)
            {
                if (priceVnd <= 0) return new(false, "PRICE_UNAVAILABLE", "Slot chưa có giá thuê hợp lệ.");
                if (!WholeCourtBooking.CanReserve(capacity, occupiedCount))
                {
                    return new(false, "WHOLE_COURT_UNAVAILABLE", "Chỉ bao sân khi buổi chơi chưa có người mua vé hoặc giữ chỗ.");
                }
                // Never accept a client-supplied quantity for an exclusive booking.
                quantity = capacity;
            }
            if (quantity > Math.Min(capacity, (short)8) - occupiedCount)
            {
                return new RegisterSessionResult(false, "SESSION_FULL", "Buổi chơi không còn đủ chỗ cho số vé đã chọn.");
            }

            // Bước C: Record Pending Registration (Timed place hold)
            var expiresAt = lateRevision.HasValue ? TKSC.Domain.Payments.LateEntryRules.HoldExpiry(now, endsAt) : (now.AddMinutes(15) < new DateTimeOffset(sessionStartVn, TimeSpan.FromHours(7)) ? now.AddMinutes(15) : new DateTimeOffset(sessionStartVn, TimeSpan.FromHours(7)));
            var orderCode = counterCode ?? previousOrder?.OrderCode ?? $"{(wholeCourt ? WholeCourtBooking.OrderPrefix + (needsReferee ? "REF-" : "SELF-") : "SBO-")}{VatBreakdown.Marker}{Guid.NewGuid():N}";
            var beforeVat = (long)priceVnd * quantity + (previousOrder?.BeforeVatVnd ?? 0);
            var gross = counter is null ? VatBreakdown.Gross(priceVnd) : priceVnd;
            if (gross * quantity + (previousOrder?.AmountVnd ?? 0) > int.MaxValue)
                return new(false, "INVALID_TOTAL", "Tổng tiền sau VAT vượt giới hạn cho phép.");
            priceVnd = (int)gross;
            var totalAmount = checked(priceVnd * quantity);
            if (previousOrder?.ExpiresAt is DateTimeOffset priorExpiry && priorExpiry < expiresAt) expiresAt = priorExpiry;
            totalAmount = checked(totalAmount + (previousOrder?.AmountVnd ?? 0));
            long orderId;
            const string insertOrderSql = """
                INSERT INTO dbo.social_booking_orders (order_code, payer_id, total_amount, status, expires_at)
                VALUES (@orderCode, @payerId, @totalAmount, 'Pending', @expiresAt);
                SELECT CONVERT(bigint, SCOPE_IDENTITY());
                """;
            if (previousOrder?.OrderId is long priorOrderId)
            {
                orderId = priorOrderId;
                await WorkflowSql.Execute(connection, transaction,
                    "UPDATE dbo.social_booking_orders SET total_amount=@amount, expires_at=@expiry WHERE id=@order", cancellationToken,
                    ("@amount", totalAmount), ("@expiry", expiresAt), ("@order", orderId));
            }
            else
            await using (var insertOrderCmd = new SqlCommand(insertOrderSql, connection, transaction))
            {
                insertOrderCmd.Parameters.Add("@orderCode", SqlDbType.VarChar, 100).Value = orderCode;
                insertOrderCmd.Parameters.Add("@payerId", SqlDbType.BigInt).Value = payerId;
                insertOrderCmd.Parameters.Add("@totalAmount", SqlDbType.Int).Value = totalAmount;
                insertOrderCmd.Parameters.Add("@expiresAt", SqlDbType.DateTimeOffset, 0).Value = expiresAt;
                orderId = (long)(await insertOrderCmd.ExecuteScalarAsync(cancellationToken))!;
            }

            var ticketCode = quantity > 1 ? GroupTicketCode.New(lateRevision.HasValue) : lateRevision.HasValue ? $"LATE-{Guid.NewGuid():N}" : $"TKT-{Guid.NewGuid():N}";
            long ticketId = 0;
            const string insertTicketSql = """
                INSERT INTO dbo.tickets (order_id, session_id, player_id, ticket_code, status, amount_vnd, price_version_id)
                VALUES (@orderId, @sessionId, @playerId, @ticketCode, 'Pending', @amountVnd, @priceVersion);
                SELECT CONVERT(bigint, SCOPE_IDENTITY());
                """;
            await using (var insertTicketCmd = new SqlCommand(insertTicketSql, connection, transaction))
            {
                insertTicketCmd.Parameters.Add("@priceVersion",SqlDbType.BigInt).Value=(object?)priceVersionId??DBNull.Value;
                insertTicketCmd.Parameters.Add("@orderId", SqlDbType.BigInt).Value = orderId;
                insertTicketCmd.Parameters.Add("@sessionId", SqlDbType.BigInt).Value = sessionId;
                insertTicketCmd.Parameters.Add("@playerId", SqlDbType.BigInt).Value = playerId;
                var codeParameter = insertTicketCmd.Parameters.Add("@ticketCode", SqlDbType.VarChar, 100);
                insertTicketCmd.Parameters.Add("@amountVnd", SqlDbType.Int).Value = priceVnd;
                for (var seat = 1; seat <= quantity; seat++)
                {
                    codeParameter.Value = seat == 1 ? ticketCode : GroupTicketCode.Guest(ticketCode, seat);
                    var insertedId = (long)(await insertTicketCmd.ExecuteScalarAsync(cancellationToken))!;
                    if (seat == 1)
                        ticketId = insertedId;
                }
            }

            if (lateRevision.HasValue)
            {
                await using var late = new SqlCommand("""
                    INSERT dbo.late_entry_tickets(ticket_id,session_id,offer_revision,starts_at,ends_at,purchased_at)
                    SELECT id,@session,@revision,@start,@end,@now FROM dbo.tickets WHERE order_id=@order;
                    """, connection, transaction);
                late.Parameters.AddWithValue("@order", orderId);
                late.Parameters.AddWithValue("@session", sessionId);
                late.Parameters.AddWithValue("@revision", lateRevision.Value);
                late.Parameters.AddWithValue("@start", TKSC.Domain.Payments.LateEntryRules.End(sessionDate, TimeOnly.FromTimeSpan(startTime)));
                late.Parameters.AddWithValue("@end", endsAt);
                late.Parameters.AddWithValue("@now", now);
                await late.ExecuteNonQueryAsync(cancellationToken);
            }

            if (requestAssessment)
                await WorkflowSql.Execute(connection, transaction, """
                    IF NOT EXISTS(SELECT 1 FROM dbo.player_sport_profiles WHERE player_id=@player AND sport_id=@sport)
                        INSERT dbo.player_sport_profiles(player_id,sport_id,rating_status) VALUES(@player,@sport,'Unrated');
                    INSERT dbo.audit_logs(actor_id,action,entity_type,entity_id)
                    VALUES(@actor,'assessment_requested','Ticket',@ticket);
                    """, cancellationToken, ("@actor", staffId ?? userId), ("@ticket", ticketId), ("@player", playerId), ("@sport", sportId));

            if (staffId is long cashier)
            {
                await SettleCounterSaleAsync(connection, transaction, cashier, payerId, orderId, orderCode, totalAmount, cancellationToken);
                if (requestAssessment)
                    await WorkflowSql.Execute(connection, transaction, WorkflowSql.QueueAssessmentRequests, cancellationToken, ("@order", orderId));
            }

            // Durable web/email events commit atomically with the held ticket.
            if (counter is null || !string.IsNullOrWhiteSpace(counter.PlayerEmail))
            await using (var notify = new SqlCommand("""
                INSERT INTO dbo.notifications (user_id, channel, title, reference_type, reference_id, status)
                VALUES (@userId, 'web', @title, @kind, @ticketId, 'unread'),
                       (@userId, 'email', @title, @kind, @ticketId, 'pending');
                """, connection, transaction))
            {
                notify.Parameters.Add("@userId", SqlDbType.BigInt).Value = userId;
                notify.Parameters.Add("@ticketId", SqlDbType.BigInt).Value = ticketId;
                var kind = counter is null ? "ticket_reserved" : "ticket_paid";
                notify.Parameters.AddWithValue("@kind", kind);
                notify.Parameters.Add("@title", SqlDbType.NVarChar, 255).Value = TKSC.Application.Services.Notifications.TicketNotifications.Title(kind, ticketId);
                await notify.ExecuteNonQueryAsync(cancellationToken);
            }


            if(invitationId.HasValue)
            {
                await WorkflowSql.Execute(connection,transaction,"""
                    UPDATE dbo.invitations SET status='accepted',responded_at=SYSDATETIMEOFFSET(),order_id=@order,ticket_id=@ticket WHERE id=@id;
                    INSERT dbo.notifications(user_id,channel,title,reference_type,reference_id,status)
                    SELECT p.user_id,'web',N'Lời mời đã được chấp nhận','session_invitation',i.id,'unread'
                    FROM dbo.invitations i JOIN dbo.players p ON p.id=i.inviter_id WHERE i.id=@id;
                    """,cancellationToken,("@id",invitationId.Value),("@order",orderId),("@ticket",ticketId));
            }
            if(zalo is not null)
            {
                await using var mapping = new SqlCommand("INSERT dbo.zalo_booking_orders(order_id,customer_id,confirmation_message_id,confirmed_quote_json) VALUES(@order,@customer,@message,@quote)",connection,transaction);
                mapping.Parameters.AddWithValue("@order",orderId);
                mapping.Parameters.AddWithValue("@customer",zalo.CustomerId);
                mapping.Parameters.AddWithValue("@message",zalo.MessageId);
                mapping.Parameters.AddWithValue("@quote",System.Text.Json.JsonSerializer.Serialize(zalo));
                await mapping.ExecuteNonQueryAsync(cancellationToken);
            }
            return new RegisterSessionResult(Success: true, ErrorCode: null, Message: counter is not null ? "Đã thu tiền và cấp vé." : wholeCourt ? "Đã giữ toàn bộ sân cho buổi này. Vui lòng thanh toán trước khi hết hạn." : "Giữ chỗ thành công. Vui lòng thanh toán trước khi hết hạn.", Reason: null, OrderId: orderId, OrderCode: orderCode, TicketId: ticketId, TicketCode: ticketCode, AmountVnd: totalAmount, ExpiresAt: counter is null ? expiresAt : null, Quantity: quantity + (previousOrder?.Quantity ?? 0), WholeCourt: wholeCourt) { BeforeVatVnd = (int)beforeVat };
    }

    private static SessionSummary ReadSessionSummary(SqlDataReader reader)
    {
        var startTime = reader.GetTimeSpan(8);
        var endTime = reader.GetTimeSpan(9);
        var date = DateOnly.FromDateTime(reader.GetDateTime(11));
        var venueId = reader.FieldCount > 18 && !reader.IsDBNull(18) ? reader.GetInt64(18) : 1L;
        var venueAddress = reader.FieldCount > 19 && !reader.IsDBNull(19) ? reader.GetString(19) : null;
        decimal? average = reader.IsDBNull(20) ? null : reader.GetDecimal(20);
        short? personalScore = reader.IsDBNull(21) ? null : reader.GetInt16(21);
        decimal? distance = average.HasValue && personalScore.HasValue ? Math.Abs(average.Value - personalScore.Value) : null;
        return new SessionSummary(Id: reader.GetInt64(0), SportId: reader.GetInt64(1), SportCode: reader.GetString(2), SportName: reader.GetString(3), CourtId: reader.GetInt64(4), CourtName: reader.GetString(5), VenueName: reader.GetString(6), TimeSlotId: reader.GetInt64(7), StartTime: startTime, EndTime: endTime, TimeLabel: reader.IsDBNull(10) ? $"{startTime:hh\\:mm} - {endTime:hh\\:mm}" : reader.GetString(10), SessionDate: date, Band: null, Capacity: reader.GetInt16(13), PriceVnd: reader.GetInt32(14), Status: reader.GetString(15), CreatedBy: reader.GetInt64(16), OccupiedPlaces: Convert.ToInt16(reader.GetInt32(17)), VenueId: venueId, VenueAddress: venueAddress, AverageSkillScore: average, SkillDistance: distance);
    }

    internal static string? NormalizeBand(string? band, short? score)
    {
        var trimmed = band?.Trim();
        if (!string.IsNullOrWhiteSpace(trimmed))
        {
            var upper = trimmed.ToUpperInvariant();
            if (upper is "B1" or "B2" or "B3" or "B4" or "B5")
            {
                return upper;
            }
        }

        if (score is null && trimmed?.ToUpperInvariant() is "P1" or "P2" or "P3" or "P4" or "P5")
            return "B" + trimmed[1];

        if (score.HasValue)
        {
            return score.Value switch
            {
                < 20 => "B1",
                < 40 => "B2",
                < 60 => "B3",
                < 80 => "B4",
                _ => "B5"
            };
        }

        return null;
    }

}
