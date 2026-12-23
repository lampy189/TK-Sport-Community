using TKSC.Domain.Payments;
using Xunit;
namespace TKSC.Api.Tests;

public sealed class WholeCourtBookingTests
{
    [Theory]
    [InlineData(8,0,true)] [InlineData(1,0,true)] [InlineData(4,1,false)]
    [InlineData(8,8,false)] [InlineData(0,0,false)] [InlineData(9,0,false)] [InlineData(8,-1,false)]
    public void MustReserveAllPlacesOfOneEmptySession(int capacity,int occupied,bool expected) => Assert.Equal(expected,WholeCourtBooking.CanReserve(capacity,occupied));
    [Fact]
    public void SlotsMustJoinExactlyOnOneCourtAndDate()
    {
        var a = new WholeCourtSlot(1, 3, 1, new DateOnly(2026,12,7), TimeSpan.FromHours(8), TimeSpan.FromHours(10));
        var b = a with { Id = 2, Start = TimeSpan.FromHours(10), End = TimeSpan.FromHours(12) };
        Assert.True(WholeCourtBooking.AreConsecutive([b, a]));
        Assert.True(WholeCourtBooking.AreConsecutive([a]));
        Assert.False(WholeCourtBooking.AreConsecutive([a, a]));
        Assert.False(WholeCourtBooking.AreConsecutive([a, b with { Start = TimeSpan.FromHours(12), End = TimeSpan.FromHours(14) }]));
        Assert.False(WholeCourtBooking.AreConsecutive([a, b with { CourtId = 4 }]));
        Assert.False(WholeCourtBooking.AreConsecutive([a, b with { SportId = 2 }]));
        Assert.False(WholeCourtBooking.AreConsecutive([a, b with { Date = a.Date.AddDays(1) }]));
        Assert.False(WholeCourtBooking.AreConsecutive([a, b with { Start = TimeSpan.FromHours(9) }]));
    }
    [Fact]
    public void RefereeChoiceIsPersistedWithoutChangingOrderClassification()
    {
        Assert.True(WholeCourtBooking.NeedsReferee("SBO-COURT-REF-test"));
        Assert.False(WholeCourtBooking.NeedsReferee("SBO-COURT-SELF-test"));
        Assert.True(WholeCourtBooking.IsOrder("SBO-COURT-REF-test"));
    }
    [Fact]
    public void ExistingOrdersAreNotReclassifiedAsWholeCourt()
    {
        Assert.False(WholeCourtBooking.IsOrder("SBO-123"));
        Assert.False(WholeCourtBooking.IsOrder(null));
        Assert.False(WholeCourtBooking.IsOrder("EX-123"));
        Assert.True(WholeCourtBooking.IsOrder(WholeCourtBooking.OrderPrefix+Guid.NewGuid().ToString("N")));
    }
}
