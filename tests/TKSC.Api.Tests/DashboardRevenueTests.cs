using be_da.Application.DTOs;
using Xunit;

namespace TKSC.Api.Tests;

public class DashboardRevenueTests
{
    [Fact]
    public void ChainUsesWeightedSlotsAndKeepsRefundsSeparate()
    {
        var total = RevenueFigures.Sum([
            new(108000, 0, 5000, 100000, 8000, 1, 1),
            new(0, 54000, 0, 50000, 4000, 2, 8)
        ]);
        Assert.Equal(33.3m, total.OccupancyPercent);
        Assert.Equal(157000, total.Net);
        Assert.Equal(150000, total.Taxable);
        Assert.Equal(12000, total.Vat);
        Assert.Equal(108000, total.Social);
        Assert.Equal(54000, total.Goods);
    }

    [Fact]
    public void NoScheduleDiffersFromUnsoldSlots()
    {
        Assert.Null(RevenueFigures.Sum([]).OccupancyPercent);
        Assert.Equal(0m, new RevenueFigures(0,0,0,0,0,0,5).OccupancyPercent);
    }
}
