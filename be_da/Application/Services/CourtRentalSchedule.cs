using be_da.Application.DTOs;

namespace be_da.Application.Services;

public static class CourtRentalSchedule
{
    public static string? Validate(CourtRentalSearch search, RentalLimits limits, DateTime now)
    {
        if (search.CalendarDays is not (0 or 1 or 7) ||
            (search.CalendarDays > 0 && (search.Start != null || search.End != null)) ||
            (search.CalendarDays == 7 && search.Weeks != 1))
            return "Chọn lịch theo ngày hoặc theo tuần.";
        if (search.Weeks is < 1 or > 12 || search.People is < 1 or > 8)
            return "Chọn từ 1 đến 8 người và tối đa 12 tuần.";
        if ((search.CalendarDays == 0 && search.Date < DateOnly.FromDateTime(now)) || search.Date > DateOnly.MaxValue.AddDays(-77))
            return "Ngày thuê sân không hợp lệ.";
        if (search.Start is null && search.End is null && (search.Weeks == 1 || search.CalendarDays == 1)) return null;
        if (search.Start is not TimeOnly start || search.End is not TimeOnly end ||
            start.Ticks % TimeSpan.TicksPerMinute != 0 || end.Ticks % TimeSpan.TicksPerMinute != 0 ||
            search.Date.ToDateTime(start) <= now || end <= start)
            return "Chọn giờ bắt đầu trong tương lai và giờ kết thúc sau giờ bắt đầu.";
        var minutes = (end - start).TotalMinutes;
        return minutes < limits.MinMinutes || minutes > limits.MaxMinutes
            ? $"Thời lượng thuê từ {limits.MinMinutes} đến {limits.MaxMinutes} phút." : null;
    }

    // Extend rental hours without changing the source session's rate or capacity.
    public static IReadOnlyList<RentalWindow> RentalHours(IEnumerable<RentalWindow> sessions)
    {
        var slots = sessions.OrderBy(s => s.Start).ToArray();
        if (slots.Length == 0) return slots;
        if (slots[0].Start == new TimeOnly(8, 0))
            slots[0] = slots[0] with { Start = new TimeOnly(7, 0) };
        for (var i = 1; i < slots.Length; i++)
        {
            if (slots[i - 1].End == new TimeOnly(12, 0) && slots[i].Start == new TimeOnly(14, 0))
                slots[i - 1] = slots[i - 1] with { End = slots[i].Start };
        }
        return slots;
    }

    // Count time on the physical court once, even when several bookings overlap.
    public static int BookedMinutes(IEnumerable<RentalWindow> bookings)
    {
        var minutes = 0;
        var end = TimeOnly.MinValue;
        foreach (var booking in bookings.OrderBy(b => b.Start))
        {
            if (booking.End <= end) continue;
            var start = booking.Start > end ? booking.Start : end;
            minutes += (int)(booking.End - start).TotalMinutes;
            end = booking.End;
        }
        return minutes;
    }

    public static IReadOnlyList<RentalWindow> FreeWindows(IEnumerable<RentalWindow> offered,
        IEnumerable<RentalWindow> blocked, TimeOnly earliest, int people)
    {
        var free = new List<RentalWindow>();
        var busy = blocked.OrderBy(b => b.Start).ToArray();
        foreach (var slot in offered.OrderBy(s => s.Start))
        {
            if (slot.Capacity < people || slot.PriceVnd <= 0) continue;
            var cursor = slot.Start > earliest ? slot.Start : earliest;
            foreach (var conflict in busy)
            {
                if (conflict.End <= cursor || conflict.Start >= slot.End) continue;
                if (cursor < conflict.Start) free.Add(slot with { Start = cursor, End = conflict.Start });
                cursor = conflict.End;
            }
            if (cursor < slot.End) free.Add(slot with { Start = cursor });
        }
        return free;
    }

    public static int? PricePerSeat(IReadOnlyList<RentalWindow> free, TimeOnly start, TimeOnly end)
    {
        decimal amount = 0;
        var cursor = start;
        short? capacity = null;
        foreach (var slot in free)
        {
            if (slot.End <= cursor) continue;
            capacity ??= slot.Capacity;
            if (slot.Start > cursor || slot.Capacity != capacity) return null;
            var until = end < slot.End ? end : slot.End;
            amount += (decimal)slot.PriceVnd * (until - cursor).Ticks / slot.OriginalTicks;
            cursor = until;
            if (cursor == end)
                return amount > int.MaxValue ? null : Math.Max(1, (int)Math.Round(amount, MidpointRounding.AwayFromZero));
        }
        return null;
    }
}
