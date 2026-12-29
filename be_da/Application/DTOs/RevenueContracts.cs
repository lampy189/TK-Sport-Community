namespace be_da.Application.DTOs;

public record RevenueFigures(long Social, long Goods, long Refunds, long Taxable, long Vat, long BookedSlots, long TotalSlots)
{
    public long Net => Social + Goods - Refunds;
    public decimal? OccupancyPercent => TotalSlots == 0 ? null : Math.Round(100m * BookedSlots / TotalSlots, 1, MidpointRounding.AwayFromZero);

    public static RevenueFigures Sum(IEnumerable<RevenueFigures> values) =>
        values.Aggregate(new RevenueFigures(0, 0, 0, 0, 0, 0, 0), (a, b) =>
            new RevenueFigures(a.Social + b.Social, a.Goods + b.Goods, a.Refunds + b.Refunds,
                a.Taxable + b.Taxable, a.Vat + b.Vat, a.BookedSlots + b.BookedSlots, a.TotalSlots + b.TotalSlots));
}

public sealed record RevenueDay(DateOnly Date, long Social, long Goods, long Refunds,
    long Taxable = 0, long Vat = 0, long BookedSlots = 0, long TotalSlots = 0)
    : RevenueFigures(Social, Goods, Refunds, Taxable, Vat, BookedSlots, TotalSlots);

public sealed record VenueRevenue(long VenueId, string Venue, RevenueFigures Totals);
public sealed record RevenueSnapshot(Dictionary<DateOnly, RevenueDay> Rows, long Unposted)
{
    public IReadOnlyList<VenueRevenue> Centers { get; init; } = [];
}
