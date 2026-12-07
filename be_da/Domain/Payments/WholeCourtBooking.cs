namespace TKSC.Domain.Payments;

// A whole-court purchase uses the existing order and one ticket per place.
// The order code preserves the booking intent without a schema change.
public static class WholeCourtBooking
{
    public const string OrderPrefix = "SBO-COURT-";
    public static bool IsOrder(string? orderCode) => orderCode?.StartsWith(OrderPrefix, StringComparison.Ordinal) == true;
    public static bool NeedsReferee(string? code) => code?.StartsWith(OrderPrefix + "REF-", StringComparison.Ordinal) == true;
    public static bool AreConsecutive(IReadOnlyList<WholeCourtSlot> slots)
    {
        if (slots.Count == 0 || slots.Select(s => s.Id).Distinct().Count() != slots.Count) return false;
        var ordered = slots.OrderBy(s => s.Start).ToArray();
        return ordered.All(s => s.CourtId == ordered[0].CourtId && s.SportId == ordered[0].SportId && s.Date == ordered[0].Date && s.End > s.Start)
            && ordered.Zip(ordered.Skip(1)).All(pair => pair.First.End == pair.Second.Start);
    }
    public static bool CanReserve(int capacity, int occupiedPlaces) => capacity is >= 1 and <= 8 && occupiedPlaces == 0;
}

public sealed record WholeCourtSlot(long Id, long CourtId, long SportId, DateOnly Date, TimeSpan Start, TimeSpan End);
