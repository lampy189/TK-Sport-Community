using be_da.Application.DTOs;
using be_da.Application.Services;
using Xunit;

namespace TKSC.Api.Tests;

public sealed class CourtRentalScheduleTests
{
    [Fact]
    public void BookedMinutesCountsOverlapsOnlyOnce()
    {
        RentalWindow[] bookings = [
            new(new(9, 0), new(11, 0), 8, 80000),
            new(new(8, 0), new(10, 0), 8, 80000),
            new(new(9, 30), new(10, 0), 8, 80000),
            new(new(12, 0), new(12, 30), 8, 80000)
        ];
        Assert.Equal(210, CourtRentalSchedule.BookedMinutes(bookings));
    }

    [Fact]
    public void MorningAndLunchUseAdjacentRatesAndRespectBusyTimes()
    {
        RentalWindow[] slots = [
            new(new(8, 0), new(10, 0), 8, 80000),
            new(new(10, 0), new(12, 0), 8, 120000),
            new(new(14, 0), new(16, 0), 8, 160000)
        ];
        var offered = CourtRentalSchedule.RentalHours(slots);
        var free = CourtRentalSchedule.FreeWindows(offered, [], TimeOnly.MinValue, 2);
        Assert.Equal(40000, CourtRentalSchedule.PricePerSeat(free, new(7, 0), new(8, 0)));
        Assert.Equal(120000, CourtRentalSchedule.PricePerSeat(free, new(12, 0), new(14, 0)));
        Assert.Equal(220000, CourtRentalSchedule.PricePerSeat(free, new(11, 0), new(14, 30)));
        var busy = CourtRentalSchedule.FreeWindows(offered, [slots[1]], new(11, 45), 2);
        Assert.Null(CourtRentalSchedule.PricePerSeat(busy, new(11, 45), new(13, 0)));
        Assert.Equal(60000, CourtRentalSchedule.PricePerSeat(busy, new(12, 0), new(13, 0)));
        Assert.Null(CourtRentalSchedule.PricePerSeat(free, new(6, 30), new(7, 30)));
    }

    [Fact]
    public void SplitWindowsKeepOriginalRateAndRejectGaps()
    {
        RentalWindow[] slots = [
            new(new(8, 0), new(10, 0), 8, 80000),
            new(new(10, 0), new(12, 0), 8, 120000)
        ];
        var free = CourtRentalSchedule.FreeWindows(slots,
            [new(new(8, 30), new(9, 15), 8, 0)], TimeOnly.MinValue, 4);
        Assert.Equal(60000, CourtRentalSchedule.PricePerSeat(free, new(9, 15), new(10, 30)));
        Assert.Null(CourtRentalSchedule.PricePerSeat(free, new(8, 15), new(10, 30)));
        Assert.Empty(CourtRentalSchedule.FreeWindows(slots, [], TimeOnly.MinValue, 9));
    }

    [Theory]
    [InlineData(29, false)]
    [InlineData(30, true)]
    [InlineData(240, true)]
    [InlineData(241, false)]
    public void EnforcesConfiguredDuration(int minutes, bool valid)
    {
        var start = new TimeOnly(8, 0);
        var query = new CourtRentalSearch(new(2030, 1, 2), start, start.AddMinutes(minutes));
        Assert.Equal(valid, CourtRentalSchedule.Validate(query, new(30, 240), new(2030, 1, 1)) == null);
    }
}
