namespace be_da.Application.DTOs;

public sealed record CourtRentalSearch(DateOnly Date, TimeOnly? Start, TimeOnly? End,
    int People = 1, int Weeks = 1, string? Sport = null, int CalendarDays = 0, long? SportId = null);

public sealed record CourtRentalRequest(long CourtId, long SportId, DateOnly Date, TimeOnly Start,
    TimeOnly End, int People, int Weeks, int ExpectedAmountVnd, bool NeedsReferee = false);

public sealed record RentalWindow(TimeOnly Start, TimeOnly End, short Capacity, int PriceVnd)
{
    [System.Text.Json.Serialization.JsonIgnore]
    public long OriginalTicks { get; } = (End - Start).Ticks;
}

public sealed record RentalCourt(long CourtId, long SportId, string CourtName, string SportName,
    string VenueName, IReadOnlyList<RentalWindow> Windows, int? AmountVnd, int RemainingMinutes)
{
    public DateOnly Date { get; init; }
    public int BookedMinutes { get; init; }
    public IReadOnlyList<RentalBusyPeriod> Busy { get; init; } = [];
}

public sealed record RentalBusyPeriod(TimeOnly Start, TimeOnly End);

public sealed record RentalAvailability(int MinMinutes, int MaxMinutes, IReadOnlyList<RentalCourt> Courts);

public sealed record RentalLimits(int MinMinutes = 30, int MaxMinutes = 240);
