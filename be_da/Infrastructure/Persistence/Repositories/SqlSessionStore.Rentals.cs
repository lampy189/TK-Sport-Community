using System.Data;
using be_da.Application.DTOs;
using Microsoft.Data.SqlClient;
using be_da.Application.Services;

namespace be_da.Infrastructure.Persistence.Repositories;

public sealed partial class SqlSessionStore
{
    private readonly RentalLimits limits = rentalLimits ?? new();

    internal const string OverlappingRental = """
        EXISTS (
            SELECT 1 FROM dbo.sessions r JOIN dbo.time_slots rt ON rt.id=r.time_slot_id
            JOIN dbo.tickets t ON t.session_id=r.id JOIN dbo.social_booking_orders o ON o.id=t.order_id
            WHERE r.status='Rental' AND r.court_id=s.court_id AND r.session_date=s.session_date
              AND rt.start_time<ts.end_time AND rt.end_time>ts.start_time
              AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin')
                OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSUTCDATETIME()))
        )
        """;

    private sealed record ScheduleEntry(long Court, long Sport, string CourtName, string SportName,
        string VenueName, DateOnly Date, RentalWindow Window, bool Busy, bool Published, bool Booked);

    private sealed record RentalDay(DateOnly Date, short Capacity, int PricePerSeat);
    private sealed record RentalPlan(RentalCourt Court, List<RentalDay> Days);

    public async Task<RentalAvailability> SearchRentalsAsync(CourtRentalSearch search, CancellationToken ct)
    {
        var now = DateTime.UtcNow.AddHours(7);
        var error = CourtRentalSchedule.Validate(search, limits, now);
        if (error != null) throw new ArgumentException(error);
        await using var connection = new SqlConnection(connectionString);
        await SportCenterConnection.OpenAsync(connection, ct, dataScope);
        var plans = await GetPlansAsync(connection, null, search, now, null, ct);
        return new(limits.MinMinutes, limits.MaxMinutes, plans.Select(p => p.Court).ToArray());
    }

    private async Task<List<RentalPlan>> GetPlansAsync(SqlConnection connection, SqlTransaction? tx,
        CourtRentalSearch search, DateTime now, long? courtId, CancellationToken ct)
    {
        const string sql = """
            SELECT s.court_id,s.sport_id,c.name,sp.name,v.name,s.session_date,ts.start_time,ts.end_time,
                s.capacity,dbo.OwnerEffectivePrice('session',s.id,s.price_vnd,SYSDATETIMEOFFSET()),
                CASE WHEN EXISTS (
                    SELECT 1 FROM dbo.tickets t JOIN dbo.social_booking_orders o ON o.id=t.order_id
                    WHERE t.session_id=s.id AND (LOWER(t.status) IN ('valid','paid','confirmed','checkedin')
                       OR (LOWER(t.status) IN ('pending','reserved') AND o.expires_at>SYSUTCDATETIME()))
                ) THEN 1 ELSE 0 END AS booked, s.status,
                CASE WHEN (@sport IS NULL OR sp.code=@sport OR sp.name=@sport)
                    AND (@sportId IS NULL OR s.sport_id=@sportId) THEN 1 ELSE 0 END
            FROM dbo.sessions s JOIN dbo.courts c ON c.id=s.court_id
            JOIN dbo.venues v ON v.id=c.venue_id JOIN dbo.sports sp ON sp.id=s.sport_id
            JOIN dbo.time_slots ts ON ts.id=s.time_slot_id
            WHERE c.is_active=1 AND v.is_active=1 AND (@accessVenue IS NULL OR c.venue_id=@accessVenue)
              AND (@court IS NULL OR s.court_id=@court)
              AND s.session_date BETWEEN @date AND @last AND (@calendar=1 OR DATEDIFF(day,@date,s.session_date)%7=0)
              AND s.status IN ('Open','Published','Rental','Ongoing','Closed')
            """;
        var entries = new List<ScheduleEntry>();
        await using var command = WorkflowSql.Command(connection, tx, sql,
            ("@date", search.Date.ToDateTime(TimeOnly.MinValue)),
            ("@last", search.Date.AddDays(search.CalendarDays == 7 ? 6 : 7 * (search.Weeks - 1)).ToDateTime(TimeOnly.MinValue)),
            ("@calendar", search.CalendarDays == 7),
            ("@court", courtId), ("@sport", search.Sport), ("@sportId", search.SportId));
        CenterAccess.Bind(command, dataScope, browsing: true);
        await using var reader = await command.ExecuteReaderAsync(ct);
        while (await reader.ReadAsync(ct))
        {
            var booked = reader.GetInt32(10) == 1;
            var status = reader.GetString(11);
            var rental = status == "Rental";
            if (rental && !booked) continue;
            var published = status is "Open" or "Published";
            var window = new RentalWindow(TimeOnly.FromTimeSpan(reader.GetTimeSpan(6)),
                TimeOnly.FromTimeSpan(reader.GetTimeSpan(7)), reader.GetInt16(8), reader.GetInt32(9));
            if (window.End <= window.Start) continue;
            entries.Add(new(reader.GetInt64(0), reader.GetInt32(12) == 1 ? reader.GetInt64(1) : 0,
                reader.IsDBNull(2) ? "Sân" : reader.GetString(2), reader.GetString(3),
                reader.IsDBNull(4) ? "Cơ sở" : reader.GetString(4), DateOnly.FromDateTime(reader.GetDateTime(5)),
                window, booked || !published, published, booked));
        }
        var plans = new List<RentalPlan>();
        if (search.CalendarDays > 0)
        {
            foreach (var day in entries.GroupBy(e => e.Date))
                plans.AddRange(BuildPlans(day, search with { Date = day.Key, Weeks = 1 }, now));
            return Rank(plans);
        }
        return Rank(BuildPlans(entries, search, now));
    }

    private static List<RentalPlan> Rank(IEnumerable<RentalPlan> plans) =>
        plans.OrderByDescending(p => p.Court.BookedMinutes).ThenBy(p => p.Court.CourtId)
            .ThenBy(p => p.Court.Date).ToList();

    private static List<RentalPlan> BuildPlans(IEnumerable<ScheduleEntry> entries, CourtRentalSearch search, DateTime now)
    {
        var plans = new List<RentalPlan>();
        foreach (var court in entries.GroupBy(e => e.Court))
        {
            foreach (var sport in court.Where(e => e.Sport != 0 && (e.Published || search.CalendarDays > 0)).GroupBy(e => e.Sport))
            {
                var first = sport.First();
                var days = new List<RentalDay>();
                IReadOnlyList<RentalWindow> windows = [];
                var freeMinutes = 0;
                var bookedMinutes = CourtRentalSchedule.BookedMinutes(court.Where(e => e.Booked).Select(e => e.Window));
                long total = 0;
                for (var week = 0; week < search.Weeks; week++)
                {
                    var date = search.Date.AddDays(week * 7);
                    var earliest = date == DateOnly.FromDateTime(now)
                        ? new TimeOnly(now.Hour, now.Minute).AddMinutes(1) : TimeOnly.MinValue;
                    if (date < DateOnly.FromDateTime(now) || (date == DateOnly.FromDateTime(now) && earliest == TimeOnly.MinValue)) break;
                    var published = sport.Where(e => e.Date == date && e.Published).Select(e => e.Window);
                    var free = CourtRentalSchedule.FreeWindows(
                        CourtRentalSchedule.RentalHours(published),
                        court.Where(e => e.Date == date && e.Busy).Select(e => e.Window), earliest, search.People);
                    if (week == 0) windows = free;
                    freeMinutes += free.Sum(w => (int)(w.End - w.Start).TotalMinutes);
                    if (search.Start is not TimeOnly start || search.End is not TimeOnly end) break;
                    var price = CourtRentalSchedule.PricePerSeat(free, start, end);
                    if (price is null) break;
                    var capacity = free.First(w => w.Start <= start && w.End > start).Capacity;
                    days.Add(new(date, capacity, price.Value));
                    total += (long)price.Value * capacity;
                }
                if ((windows.Count == 0 && search.CalendarDays == 0) || total > int.MaxValue ||
                    (search.Start != null && days.Count != search.Weeks)) continue;
                var result = new RentalCourt(court.Key, sport.Key, first.CourtName, first.SportName, first.VenueName,
                    windows, days.Count == 0 ? null : (int)total, freeMinutes)
                    { Date = search.Date, BookedMinutes = bookedMinutes };
                if (search.CalendarDays > 0)
                    result = result with { Busy = sport.Where(e => e.Busy)
                        .Select(e => new RentalBusyPeriod(e.Window.Start, e.Window.End)).ToArray() };
                plans.Add(new(result, days));
            }
        }
        return plans;
    }

    public async Task<RegisterSessionResult> BookRentalAsync(long userId, CourtRentalRequest request, CancellationToken ct)
    {
        var now = DateTime.UtcNow.AddHours(7);
        var search = new CourtRentalSearch(request.Date, request.Start, request.End, request.People, request.Weeks);
        var error = CourtRentalSchedule.Validate(search, limits, now);
        if (error != null) return new(false, "INVALID_RENTAL", error);
        await using var connection = new SqlConnection(connectionString);
        await SportCenterConnection.OpenAsync(connection, ct, dataScope);
        await using var tx = (SqlTransaction)await connection.BeginTransactionAsync(IsolationLevel.Serializable, ct);
        try
        {
            // Lock the physical court before rechecking every occurrence, including social tickets.
            var locked = await WorkflowSql.Scalar(connection, tx,
                "SELECT id FROM dbo.courts WITH(UPDLOCK,HOLDLOCK) WHERE id=@court", ct, ("@court", request.CourtId));
            if (locked == 0) return new(false, "COURT_NOT_FOUND", "Không tìm thấy sân.");
            var plans = await GetPlansAsync(connection, tx, search, now, request.CourtId, ct);
            var plan = plans.SingleOrDefault(p => p.Court.SportId == request.SportId);
            if (plan == null) return new(false, "COURT_BUSY", "Sân không còn trống đủ các ngày đã chọn. Vui lòng tìm lại.");
            if (plan.Court.AmountVnd != request.ExpectedAmountVnd)
                return new(false, "PRICE_CHANGED", "Giá thuê đã thay đổi. Vui lòng tìm lại và xác nhận giá mới.");

            RegisterSessionResult? result = null;
            foreach (var day in plan.Days)
            {
                var id = await SaveRentalSessionAsync(connection, tx, request, day, userId, ct);
                result = await RegisterInTransactionAsync(connection, tx, userId, id, null, ct,
                    wholeCourt: true, needsReferee: request.NeedsReferee, previousOrder: result, flexibleRental: true);
                if (!result.Success) return result;
            }
            if (result?.AmountVnd != request.ExpectedAmountVnd)
                return new(false, "PRICE_CHANGED", "Giá thuê đã thay đổi. Vui lòng tìm lại.");
            await tx.CommitAsync(ct);
            return result;
        }
        catch (SqlException ex) when (ex.Number is 1205 or 2601 or 2627)
        {
            return new(false, "CONCURRENCY_CONFLICT", "Lịch sân vừa thay đổi. Vui lòng tìm lại.");
        }
    }

    // Use the existing order, ticket, payment and cancellation lifecycle. Private time slots
    // are separate from the published timetable and can be reused after a hold expires.
    private static Task<long> SaveRentalSessionAsync(SqlConnection connection, SqlTransaction tx,
        CourtRentalRequest request, RentalDay day, long userId, CancellationToken ct)
    {
        const string sql = """
            DECLARE @slot bigint, @session bigint;
            SELECT @slot=id FROM dbo.time_slots WITH(UPDLOCK,HOLDLOCK)
            WHERE start_time=@start AND end_time=@end AND label LIKE 'RENTAL:%';
            IF @slot IS NULL
            BEGIN
                INSERT dbo.time_slots(start_time,end_time,label) VALUES(@start,@end,@label);
                SET @slot=SCOPE_IDENTITY();
            END;
            SELECT @session=id FROM dbo.sessions WHERE court_id=@court AND session_date=@date AND time_slot_id=@slot;
            IF @session IS NULL
            BEGIN
                INSERT dbo.sessions(court_id,sport_id,session_date,time_slot_id,capacity,price_vnd,status,created_by)
                VALUES(@court,@sport,@date,@slot,@capacity,@price,'Rental',@user);
                SET @session=SCOPE_IDENTITY();
            END
            ELSE
                UPDATE dbo.sessions SET capacity=@capacity,price_vnd=@price
                WHERE id=@session AND status='Rental' AND sport_id=@sport;
            SELECT @session;
            """;
        return WorkflowSql.Scalar(connection, tx, sql, ct, ("@court", request.CourtId), ("@sport", request.SportId),
            ("@date", day.Date.ToDateTime(TimeOnly.MinValue)), ("@start", request.Start.ToTimeSpan()),
            ("@end", request.End.ToTimeSpan()), ("@label", $"RENTAL:{request.Start:HH:mm}-{request.End:HH:mm}"),
            ("@capacity", day.Capacity), ("@price", day.PricePerSeat), ("@user", userId));
    }
}
