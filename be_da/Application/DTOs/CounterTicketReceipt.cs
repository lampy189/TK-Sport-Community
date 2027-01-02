namespace be_da.Application.DTOs;

public sealed record CounterTicketReceipt(
    string OrderCode,
    string Venue,
    string Court,
    string Sport,
    DateOnly SessionDate,
    TimeOnly StartsAt,
    TimeOnly EndsAt,
    int Quantity,
    int AmountPaidVnd,
    DateTimeOffset? PaidAt,
    int AvailableAdmissions,
    int CheckedInAdmissions,
    string? TicketCode);
