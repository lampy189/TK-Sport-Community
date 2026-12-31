using be_da.Application.DTOs;
using Microsoft.Data.SqlClient;

namespace be_da.Infrastructure.Persistence.Repositories;

public sealed partial class SqlSessionStore
{
    public Task<RegisterSessionResult> RegisterCounterAsync(long staffId, long sessionId, CounterSessionRequest request, CancellationToken ct)
    {
        if (dataScope?.Role.Equals("staff", StringComparison.OrdinalIgnoreCase) != true || dataScope.VenueId is not > 0)
            return Task.FromResult(new RegisterSessionResult(false, "CENTER_REQUIRED", "Nhân viên cần được phân công cơ sở."));

        var email = request.PlayerEmail?.Trim();
        var name = request.CustomerName?.Trim();
        if (request.RequestId == Guid.Empty || request.ReceivedAmount < 1 || email?.Length > 254
            || (string.IsNullOrWhiteSpace(email) && (string.IsNullOrWhiteSpace(name) || name.Length > 100 || request.RequestAssessment)))
            return Task.FromResult(new RegisterSessionResult(false, "INVALID_COUNTER_BOOKING", "Nhập tên khách hoặc email Player. Yêu cầu chấm trình cần tài khoản Player."));

        return RegisterCoreAsync(staffId, sessionId, null, ct, quantity: request.Quantity,
            requestAssessment: request.RequestAssessment, counter: request with { PlayerEmail = email, CustomerName = name });
    }

    public async Task<CounterTicketReceipt?> GetCounterReceiptAsync(string orderCode, CancellationToken ct)
    {
        var code = orderCode.Trim();
        const string prefix = "SBO-POS-";
        if (dataScope?.Role.Equals("staff", StringComparison.OrdinalIgnoreCase) != true || dataScope.VenueId is not > 0
            || code.Length > 100 || !code.StartsWith(prefix, StringComparison.OrdinalIgnoreCase))
            return null;

        await using var connection = new SqlConnection(connectionString);
        await SportCenterConnection.OpenAsync(connection, ct, dataScope);
        await using var command = WorkflowSql.Command(connection, null, """
            SELECT o.order_code, v.name, c.name, sp.name, s.session_date, ts.start_time, ts.end_time,
                   seats.quantity, p.amount_vnd, receipt.recognized_at,
                   CASE WHEN LOWER(o.status)='paid' AND LOWER(s.status) IN ('open','published','closed')
                          AND TODATETIMEOFFSET(DATEADD(second, DATEDIFF(second, CAST('00:00' AS time),
                              ts.end_time), CAST(s.session_date AS datetime2)), '+07:00') > SYSDATETIMEOFFSET()
                        THEN seats.available ELSE 0 END,
                   seats.checked_in, anchor.ticket_code
            FROM dbo.social_booking_orders o
            JOIN dbo.payments p ON p.order_id=o.id AND p.reference_code=o.order_code AND LOWER(p.method)='cash'
            CROSS APPLY (
                SELECT TOP (1) t.session_id, t.ticket_code
                FROM dbo.tickets t WHERE t.order_id=o.id ORDER BY t.id
            ) anchor
            JOIN dbo.sessions s ON s.id=anchor.session_id
            JOIN dbo.courts c ON c.id=s.court_id
            JOIN dbo.venues v ON v.id=c.venue_id
            JOIN dbo.sports sp ON sp.id=s.sport_id
            JOIN dbo.time_slots ts ON ts.id=s.time_slot_id
            CROSS APPLY (
                SELECT COUNT(*) AS quantity,
                    COUNT(CASE WHEN LOWER(t.status)='confirmed' AND t.checked_in_by IS NULL THEN 1 END) AS available,
                    COUNT(CASE WHEN LOWER(t.status)='checkedin' OR t.checked_in_by IS NOT NULL THEN 1 END) AS checked_in
                FROM dbo.tickets t WHERE t.order_id=o.id
            ) seats
            OUTER APPLY (
                SELECT MIN(r.recognized_at) AS recognized_at FROM dbo.revenue_entries r
                WHERE r.payment_id=p.id AND r.venue_id=c.venue_id AND r.entry_type='social_receipt'
            ) receipt
            WHERE o.order_code=@code AND c.venue_id=@venue
              AND (LOWER(p.status)='paid' OR receipt.recognized_at IS NOT NULL);
            """, ("@code", prefix + code[prefix.Length..].ToLowerInvariant()), ("@venue", dataScope.VenueId.Value));
        await using var reader = await command.ExecuteReaderAsync(ct);
        if (!await reader.ReadAsync(ct))
            return null;

        var available = reader.GetInt32(10);
        return new CounterTicketReceipt(
            reader.GetString(0), reader.GetString(1), reader.GetString(2), reader.GetString(3),
            DateOnly.FromDateTime(reader.GetDateTime(4)), TimeOnly.FromTimeSpan(reader.GetTimeSpan(5)),
            TimeOnly.FromTimeSpan(reader.GetTimeSpan(6)), reader.GetInt32(7), reader.GetInt32(8),
            reader.IsDBNull(9) ? null : reader.GetFieldValue<DateTimeOffset>(9), available, reader.GetInt32(11),
            available == 0 || reader.IsDBNull(12) ? null : reader.GetString(12));
    }

    private static async Task<RegisterSessionResult?> FindCounterSaleAsync(SqlConnection connection, SqlTransaction transaction,
        long sessionId, string orderCode, CancellationToken ct)
    {
        await using var command = WorkflowSql.Command(connection, transaction, """
            SELECT TOP(1) o.id, t.id, t.session_id, t.ticket_code, o.total_amount
            FROM dbo.social_booking_orders o JOIN dbo.tickets t ON t.order_id=o.id
            WHERE o.order_code=@code ORDER BY t.id;
            """, ("@code", orderCode));
        await using var reader = await command.ExecuteReaderAsync(ct);
        if (!await reader.ReadAsync(ct))
            return null;
        if (reader.GetInt64(2) != sessionId)
            return new(false, "COUNTER_REQUEST_REUSED", "Mã giao dịch đã được sử dụng cho buổi chơi khác.");
        return new(true, null, "Giao dịch đã được ghi nhận.", OrderId: reader.GetInt64(0), OrderCode: orderCode,
            TicketId: reader.GetInt64(1), TicketCode: reader.GetString(3), AmountVnd: reader.GetInt32(4));
    }

    private static Task<long> ResolveCounterPlayerAsync(SqlConnection connection, SqlTransaction transaction,
        CounterSessionRequest request, CancellationToken ct)
    {
        if (!string.IsNullOrWhiteSpace(request.PlayerEmail))
            return WorkflowSql.Scalar(connection, transaction, """
                SELECT u.id FROM dbo.users u JOIN dbo.roles r ON r.id=u.role_id JOIN dbo.players p ON p.user_id=u.id
                WHERE u.email=@email AND r.code='Player' AND LOWER(u.status)='active' AND u.deleted_at IS NULL
                  AND u.email NOT LIKE '%@counter.invalid';
                """, ct, ("@email", request.PlayerEmail));

        // The existing ticket and payer foreign keys require a player record. A walk-in
        // identity has no login credentials, contact address, or public profile link.
        return WorkflowSql.Scalar(connection, transaction, """
            INSERT dbo.users(role_id,email,full_name,status)
            SELECT id,@email,@name,'Active' FROM dbo.roles WHERE code='Player';
            DECLARE @user bigint=CONVERT(bigint,SCOPE_IDENTITY());
            IF @user IS NOT NULL INSERT dbo.players(user_id) VALUES(@user);
            SELECT @user;
            """, ct, ("@email", $"{Guid.NewGuid():N}@counter.invalid"), ("@name", request.CustomerName));
    }

    private static Task<int> SettleCounterSaleAsync(SqlConnection connection, SqlTransaction transaction,
        long cashier, long payer, long orderId, string orderCode, int amount, CancellationToken ct) =>
        WorkflowSql.Execute(connection, transaction, """
            UPDATE dbo.social_booking_orders SET status='paid',expires_at=NULL WHERE id=@order;
            UPDATE dbo.tickets SET status='confirmed' WHERE order_id=@order;
            INSERT dbo.payments(order_id,payer_id,amount_vnd,method,status,reference_code,confirmed_by)
            VALUES(@order,@payer,@amount,'cash','paid',@code,@cashier);
            DECLARE @payment bigint=CONVERT(bigint,SCOPE_IDENTITY());
            INSERT dbo.ticket_funding(ticket_id,payment_id,amount_vnd)
            SELECT id,@payment,amount_vnd FROM dbo.tickets WHERE order_id=@order;
            INSERT dbo.audit_logs(actor_id,action,entity_type,entity_id)
            VALUES(@cashier,'counter_ticket_sold','SocialBookingOrder',@order);
            """, ct, ("@order", orderId), ("@payer", payer), ("@amount", amount), ("@code", orderCode), ("@cashier", cashier));
}

