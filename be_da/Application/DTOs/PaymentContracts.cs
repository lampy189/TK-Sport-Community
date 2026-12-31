using TKSC.Domain.Payments;
using TKSC.Domain.Exceptions;

namespace TKSC.Application.DTOs;
public record PaymentSummary(long Id, string ReferenceCode, string Status, int AmountVnd);
public record TicketSummary(long Id, long OrderId, long PlayerId, long SessionId, int AmountVnd, string Status, string? TicketCode, bool Valid, DateOnly? SessionDate, TimeOnly? StartTime, TimeOnly? EndTime, string OrderStatus, DateTimeOffset? ExpiresAt, string? PaymentStatus, string? SportName, string? CourtName, string? VenueName, string? HolderName, bool CheckedIn, string? RefundStatus, int? RefundAmountVnd)
{
    public string? GroupCode { get; init; }
    public long PayerId { get; init; }
    public string? PayerName { get; init; }
    public string? OrderCode { get; init; }
    public bool WholeCourt => TKSC.Domain.Payments.WholeCourtBooking.IsOrder(OrderCode);
    public bool NeedsReferee => TKSC.Domain.Payments.WholeCourtBooking.NeedsReferee(OrderCode);
    public bool PaidForOther { get; init; }
    public IReadOnlyList<PaymentSummary> Payments { get; init; } = [];
    public IReadOnlyList<TicketHistoryEntry> History { get; init; } = [];
    public IReadOnlyList<PersonalRefundSummary> Refunds { get; init; } = [];
    public bool CanManage { get; init; } = true;
    public string? SessionStatus { get; init; }
    public string? VenueIssue { get; init; }
    public long? PendingChangeId { get; init; }
    public bool CanResolveIssue { get; init; }
    public string TicketKind { get; init; } = "social";
    public DateTimeOffset? ValidUntil { get; init; }
}

public record TicketCancelContext(long OrderId, DateOnly SessionDate, TimeOnly StartTime);
public record TicketHistoryEntry(long Sequence, string Label);
public record PersonalRefundSummary(long Id, int? AmountVnd, string? Status, string Recipient, bool PayoutRecorded);
public record TicketCancelResult(long TicketId, string Status, int RefundAmountVnd);
public record OrderSummary(long Id, string OrderCode, int TotalAmount, string Status, DateTimeOffset? ExpiresAt, IReadOnlyList<PaymentSummary> Payments, IReadOnlyList<TicketSummary> Tickets)
{
    public VatBreakdown? Vat => VatBreakdown.From(OrderCode, TotalAmount, Tickets.Sum(t => t.AmountVnd) == TotalAmount ? Tickets.Sum(t => VatBreakdown.Net(t.AmountVnd)) : null);
    public bool WholeCourt => TKSC.Domain.Payments.WholeCourtBooking.IsOrder(OrderCode);
    public bool NeedsReferee => TKSC.Domain.Payments.WholeCourtBooking.NeedsReferee(OrderCode);
}
public record ReviewSummary(long Id, long? OrderId, string ReferenceCode, int AmountVnd, string Status, IReadOnlyList<ReviewReason> Reasons);
public record ReviewReason(string? Action, string? NewValue);
public record CheckoutResult(long Id, string ReferenceCode, string Status, string PaymentUrl);
public record GatewayCheckout(long OrderCode, long Amount, string LinkId, string Url, string Status)
{
    public string? QrCode { get; init; }
}
public record GatewayStatus(long OrderCode, long AmountPaid, string Status, string LinkId, IReadOnlyList<VerifiedBankEvent>? Transactions = null);
public record VerifiedBankEvent(long OrderCode, long Amount, string Reference, string LinkId, string Currency, bool Success, string RawPayload);
public record CheckInContext(long TicketId, long OrderId, DateOnly SessionDate, TimeOnly EndTime, string SessionStatus, bool Assigned, string HolderName, string SportName, string CourtName, TimeOnly StartTime, long SessionId = 0);
public record CheckInResult(long TicketId, string TicketCode, string HolderName, string SportName, string CourtName, DateOnly SessionDate, TimeOnly StartTime, TimeOnly EndTime, bool CheckedIn, long? CheckedInBy, long SessionId = 0, int? RemainingAdmissions = null)
{
    public IReadOnlyList<GroupAdmissionSeat>? GroupSeats { get; init; }
}
public record GroupAdmissionSeat(long TicketId, string HolderName);
public record CheckInRosterEntry(long TicketId, long PlayerId, string FullName, string? CurrentBand, bool IsProvisional, bool CheckedIn, bool ReminderSent = false, bool GroupGuest = false);
public record TicketFundingSummary(long PaymentId, int AmountVnd);
public record AssignedSessionSummary(long SessionId, string SportName, string CourtName, string VenueName, DateOnly SessionDate, TimeOnly StartTime, TimeOnly EndTime, string SessionStatus, string? Band, short Capacity, short OccupiedPlaces, bool Assigned, string ConditionCode, string ConditionMessage)
{
    public bool WholeCourt { get; init; }
    public bool NeedsReferee { get; init; }
}
