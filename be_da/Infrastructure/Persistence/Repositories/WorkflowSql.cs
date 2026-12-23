using TKSC.Domain.Assessments;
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
    private const string SessionBand = "UPPER(LTRIM(RTRIM(s.band)))";
    private const string TargetLevel = $"""
        CASE WHEN TRY_CONVERT(int,s.band) BETWEEN 1 AND 10 THEN (TRY_CONVERT(int,s.band)+1)/2
             WHEN {SessionBand} LIKE '[BP][1-5]' THEN TRY_CONVERT(int,RIGHT({SessionBand},1)) END
        """;
    private static readonly string SkillBlocked = $"""
        ({TargetLevel}) IS NOT NULL
        AND NOT EXISTS (SELECT 1 FROM dbo.player_sport_profiles sp
            WHERE sp.player_id=@player AND sp.sport_id=s.sport_id AND sp.current_score IS NOT NULL
              AND ABS((CASE WHEN sp.current_score>=80 THEN 5 WHEN sp.current_score<0 THEN 1 ELSE sp.current_score/20+1 END)
                      - ({TargetLevel}))<={SessionSkillRange.MaximumDifference})
        AND NOT EXISTS (SELECT 1 FROM dbo.session_exceptions se
            WHERE se.session_id=s.id AND se.player_id=@player AND se.approved_by IS NOT NULL)
        """;

    internal static async Task<bool> IsSkillBlocked(SqlConnection c, SqlTransaction tx, long session, long player, CancellationToken ct) =>
        await Scalar(c, tx, $"SELECT CASE WHEN {SkillBlocked} THEN 1 ELSE 0 END FROM dbo.sessions s WHERE s.id=@session;",
            ct, ("@session", session), ("@player", player)) == 1;

    // Shared by the session picker and the authoritative send/accept checks.
    internal static readonly string InvitationEligibility = $"""
            CASE
              WHEN u.id IS NULL OR u.deleted_at IS NOT NULL OR LOWER(COALESCE(u.status,''))<>'active' OR r.code<>'Player' THEN N'Tài khoản không hoạt động.'
              WHEN ISNULL(v.is_active,0)<>1 OR ISNULL(cr.is_active,0)<>1 OR LOWER(COALESCE(s.status,'')) NOT IN ('open','published') THEN N'Buổi chơi chưa mở đăng ký.'
              WHEN TODATETIMEOFFSET(DATEADD(second,DATEDIFF(second,CAST('00:00' AS time),ts.start_time),CAST(s.session_date AS datetime2)),'+07:00')<=SYSDATETIMEOFFSET() THEN N'Buổi chơi đã bắt đầu.'
              WHEN {SkillBlocked} THEN N'{SessionSkillRange.BookingMessage}'
              WHEN EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id
                WHERE t.player_id=@player AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%') AND t.session_id=s.id AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET()))) THEN N'Đã có vé hoặc đang giữ chỗ.'
              WHEN EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id
                JOIN dbo.sessions other ON other.id=t.session_id JOIN dbo.time_slots ot ON ot.id=other.time_slot_id
                WHERE t.player_id=@player AND (t.ticket_code IS NULL OR t.ticket_code NOT LIKE 'GUEST-%') AND other.session_date=s.session_date AND ot.start_time<ts.end_time AND ot.end_time>ts.start_time
                AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET()))) THEN N'Trùng lịch với vé đang có.'
              WHEN EXISTS(SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id
                WHERE t.session_id=s.id AND o.order_code LIKE 'SBO-COURT-%' AND
                (LOWER(t.status) IN ('valid','paid','confirmed','checkedin') OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSDATETIMEOFFSET()))) THEN N'Sân đã được bao trọn, không còn chỗ đăng ký.'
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
