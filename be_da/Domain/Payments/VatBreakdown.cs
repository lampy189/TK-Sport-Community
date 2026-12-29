namespace TKSC.Domain.Payments;

// V8 identifies new VAT-inclusive snapshots. Legacy orders retain their original prices.
public sealed record VatBreakdown(int RatePercent, int BeforeVatVnd, int VatVnd, int TotalVnd)
{
    public const int Rate = 8;
    public const string Marker = "V8-";
    public static long Gross(int price) => price + (price * (long)Rate + 50) / 100;
    public static int Unit(int price) => checked((int)Gross(price));
    public static bool Applies(string? code) => code?.Contains("-" + Marker, StringComparison.Ordinal) == true;
    public static int Net(int gross) => (int)((gross * 100L + 54) / (100 + Rate));

    public static VatBreakdown? From(string? code, int total, int? beforeVat = null)
    {
        if (!Applies(code)) return null;
        var net = beforeVat ?? Net(total);
        return new(Rate, net, total - net, total);
    }
}
