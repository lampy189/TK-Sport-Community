using System.Data;
using Microsoft.Data.SqlClient;
using TKSC.Domain.Exceptions;
namespace be_da.Infrastructure.Persistence.Repositories;

internal static class WorkflowSql
{
    internal static SqlCommand Command(SqlConnection connection, SqlTransaction? tx, string sql, params (string Key, object? Value)[] parameters)
    {
        var command = new SqlCommand(sql, connection, tx);
        foreach (var (key, value) in parameters) command.Parameters.AddWithValue(key, value ?? DBNull.Value);
        return command;
    }
    internal static async Task<List<Dictionary<string, object?>>> Rows(SqlConnection c, SqlTransaction? tx, string sql, CancellationToken ct, params (string, object?)[] p)
    {
        await using var cmd = Command(c, tx, sql, p);
        await using var reader = await cmd.ExecuteReaderAsync(ct);
        var rows = new List<Dictionary<string, object?>>();
        while (await reader.ReadAsync(ct))
        {
            var row = new Dictionary<string, object?>();
            for (var i = 0; i < reader.FieldCount; i++) row[reader.GetName(i)] = reader.IsDBNull(i) ? null : reader.GetValue(i);
            rows.Add(row);
        }
        return rows;
    }
    internal static async Task<int> Execute(SqlConnection c, SqlTransaction? tx, string sql, CancellationToken ct, params (string, object?)[] p)
    {
        await using var cmd = Command(c, tx, sql, p);
        return await cmd.ExecuteNonQueryAsync(ct);
    }
    internal static async Task<long> Scalar(SqlConnection c, SqlTransaction? tx, string sql, CancellationToken ct, params (string, object?)[] p)
    {
        await using var cmd = Command(c, tx, sql, p);
        var value = await cmd.ExecuteScalarAsync(ct);
        return value is null or DBNull ? 0 : Convert.ToInt64(value);
    }
    internal static async Task RequireInvitations(SqlConnection c, SqlTransaction? tx, CancellationToken ct)
    {
        if (await Scalar(c, tx, "SELECT CASE WHEN COL_LENGTH('dbo.invitations','payer_user_id') IS NOT NULL AND COL_LENGTH('dbo.invitations','expires_at') IS NOT NULL AND COL_LENGTH('dbo.invitations','responded_at') IS NOT NULL THEN 1 ELSE 0 END", ct) == 0)
            throw new PaymentException(503, "Lời mời chưa sẵn sàng. Vui lòng liên hệ quản trị để hoàn tất cập nhật dữ liệu.");
    }
    internal const string QueueAssessmentRequests = """
        INSERT dbo.notifications(user_id,channel,title,reference_type,reference_id,status)
        SELECT DISTINCT u.id,'web',N'Có người chơi đăng ký chấm trình trong buổi bạn phụ trách',
            'referee_assessment_requested',t.id,'unread'
        FROM dbo.tickets t
        JOIN dbo.sessions s ON s.id=t.session_id
        JOIN dbo.courts c ON c.id=s.court_id
        JOIN dbo.session_referees sr ON sr.session_id=s.id
        JOIN dbo.users u ON u.id=sr.referee_id AND u.venue_id=c.venue_id
        JOIN dbo.roles r ON r.id=u.role_id
        WHERE t.order_id=@order AND LOWER(t.status)='confirmed'
          AND r.code='Referee' AND u.deleted_at IS NULL AND LOWER(u.status)='active'
          AND EXISTS(SELECT 1 FROM dbo.audit_logs a WHERE a.entity_type='Ticket' AND a.entity_id=t.id AND a.action='assessment_requested')
          AND NOT EXISTS(SELECT 1 FROM dbo.notifications n WHERE n.user_id=u.id AND n.channel='web'
              AND n.reference_type='referee_assessment_requested' AND n.reference_id=t.id);
        """;

    internal const string AverageSessionSkill = """
            OUTER APPLY (
                SELECT AVG(CONVERT(decimal(5,2), member.current_score)) AS average_score
                FROM (
                    SELECT DISTINCT t.player_id, p.current_score
                    FROM dbo.tickets t
                    JOIN dbo.social_booking_orders o ON o.id=t.order_id
                    JOIN dbo.player_sport_profiles p ON p.player_id=t.player_id AND p.sport_id=s.sport_id
                    WHERE t.session_id=s.id AND LOWER(o.status)='paid'
                      AND LOWER(t.status) IN ('valid','paid','confirmed','checkedin')
                      AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%')
                      AND o.order_code NOT LIKE 'SBO-COURT-%' AND p.current_score BETWEEN 0 AND 100
                ) member
            ) skill
        """;

    // Shared by the session picker and the authoritative send/accept checks.
    internal const string InvitationEligibility = $"""
            CASE
              WHEN u.id IS NULL OR u.deleted_at IS NOT NULL OR LOWER(COALESCE(u.status,''))<>'active' OR r.code<>'Player' THEN N'Tài khoản không hoạt động.'
              WHEN ISNULL(v.is_active,0)<>1 OR ISNULL(cr.is_active,0)<>1 OR LOWER(COALESCE(s.status,'')) NOT IN ('open','published') THEN N'Buổi chơi chưa mở đăng ký.'
              WHEN TODATETIMEOFFSET(DATEADD(second,DATEDIFF(second,CAST('00:00' AS time),ts.start_time),CAST(s.session_date AS datetime2)),'+07:00')<=SYSDATETIMEOFFSET() THEN N'Buổi chơi đã bắt đầu.'
              WHEN EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id
                WHERE t.player_id=@player AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%') AND t.session_id=s.id AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET()))) THEN N'Đã có vé hoặc đang giữ chỗ.'
              WHEN EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id
                JOIN dbo.sessions other ON other.id=t.session_id JOIN dbo.time_slots ot ON ot.id=other.time_slot_id
                WHERE t.player_id=@player AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%') AND other.session_date=s.session_date AND ot.start_time<ts.end_time AND ot.end_time>ts.start_time
                AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET()))) THEN N'Trùng lịch với vé đang có.'
              WHEN {SqlSessionStore.OverlappingRental} THEN N'Sân đã được thuê trong khung giờ này.'
              WHEN EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id WHERE t.session_id=s.id AND o.order_code LIKE 'SBO-COURT-%' AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET()))) THEN N'Sân đã được bao trọn, không còn chỗ đăng ký.'
              WHEN (SELECT COUNT(*) FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id WHERE t.session_id=s.id AND
                (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET())))>=CASE WHEN s.capacity>8 THEN 8 ELSE s.capacity END THEN N'Buổi chơi đã đủ người.'
              END
            """;
    internal const string InvitationSessionJoins = """
            FROM dbo.sessions s JOIN dbo.time_slots ts ON ts.id=s.time_slot_id JOIN dbo.courts cr ON cr.id=s.court_id JOIN dbo.venues v ON v.id=cr.venue_id
            LEFT JOIN dbo.players p ON p.id=@player LEFT JOIN dbo.users u ON u.id=p.user_id LEFT JOIN dbo.roles r ON r.id=u.role_id
            """;

    internal static async Task<string?> Eligibility(SqlConnection c, SqlTransaction? tx, long session, long player, CancellationToken ct)
    {
        var sql = $"SELECT {InvitationEligibility} {InvitationSessionJoins} WHERE s.id=@session;";
        await using var cmd = Command(c, tx, sql, ("@session", session), ("@player", player));
        var result = await cmd.ExecuteScalarAsync(ct);
        return result is null ? "Không tìm thấy buổi chơi." : result is DBNull ? null : (string)result;
    }
}
