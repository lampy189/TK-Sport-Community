using be_da.Application.DTOs;
using TKSC.Application.DTOs;
using TKSC.Domain.Payments;
using Xunit;

namespace TKSC.Api.Tests;

public class VatTests
{
    [Theory]
    [InlineData(100000, 108000)]
    [InlineData(0, 0)]
    [InlineData(10007, 10808)]
    public void UnitPriceRoundTrips(int price, int gross)
    {
        Assert.Equal(gross, VatBreakdown.Unit(price));
        Assert.Equal(price, VatBreakdown.Net(gross));
    }

    [Fact]
    public void GoodsRoundPerUnitAndLegacyOrdersStayUntaxed()
    {
        var cart = new StoreCartOrderResult(1, "ORD-V8-test", 32424, "Cart", null, null,
            [new(1, "Test", 3, 10808, 32424)]);
        Assert.Equal(new VatBreakdown(8, 30021, 2403, 32424), cart.Vat);
        Assert.Null((cart with { OrderCode = "ORD-old" }).Vat);
    }

    [Fact]
    public void BookingKeepsGrossOnRetry()
    {
        var result = new RegisterSessionResult(true, null, null, OrderCode: "SBO-COURT-REF-V8-test", AmountVnd: 216000);
        Assert.Equal(new VatBreakdown(8, 200000, 16000, 216000), result.Vat);
        Assert.Null((result with { OrderCode = "SBO-old" }).Vat);
    }
}
