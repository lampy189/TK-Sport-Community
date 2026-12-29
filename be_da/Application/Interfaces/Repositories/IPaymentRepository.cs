using TKSC.Domain.Exceptions;
using TKSC.Application.DTOs;
using TKSC.Domain.Entities;

namespace TKSC.Application.Interfaces.Repositories;
public interface IPaymentRepository
{
    Task<OrderSummary?> GetOrderAsync(long orderId, long payerId);
    Task<IReadOnlyList<TicketSummary>> GetTicketsAsync(long userId);
    Task<IReadOnlyList<ReviewSummary>> GetReviewsAsync();
    Task<long?> FindOrderForPaymentAsync(long paymentId);
    // Serializes order changes and deduplicates bank references inside the same transaction.
    Task<T> InTransactionAsync<T>(long? orderId, string? eventKey, Func<SocialBookingOrder?, Task<T>> action);
    Task<bool> EventExistsAsync(string externalId);
    void AddPayment(Payment payment);
    void AddEvent(BankTransaction bankEvent);
    void AddAudit(AuditLog audit);
    Task<TicketCancelContext?> GetTicketCancelContextAsync(long ticketId);
    void AddRefund(Refund refund);
    Task<long?> FindOrderForTicketCodeAsync(string code);
    Task<IReadOnlyList<AssignedSessionSummary>> GetAssignedSessionsAsync(long actorId);
    Task<IReadOnlyList<CheckInRosterEntry>?> GetSessionRosterAsync(long sessionId, long actorId);
    Task SendCheckInReminderAsync(long sessionId, long ticketId, long refereeId, TimeProvider clock, CancellationToken ct);
    Task QueueUpcomingSessionRemindersAsync(TimeProvider clock, CancellationToken ct);
    Task<CheckInContext?> GetCheckInContextAsync(string code, long actorId);
    Task<bool> HasPendingChangeAsync(long ticketId);
    Task<IReadOnlyList<TicketFundingSummary>> GetFundingAsync(long ticketId);
    Task QueueAssessmentRequestsAsync(long orderId) => Task.CompletedTask;
    Task SaveAsync();
}
