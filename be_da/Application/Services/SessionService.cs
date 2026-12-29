using be_da.Application.DTOs;
using be_da.Domain.Entities;
using be_da.Application.Interfaces.Repositories;
using be_da.Application.Interfaces.Services;

namespace be_da.Application.Services;
public sealed class SessionService(ISessionStore repository) : ISessionService
{
    public Task<RentalAvailability> SearchRentalsAsync(CourtRentalSearch search, CancellationToken ct) => repository.SearchRentalsAsync(search, ct);
    public Task<RegisterSessionResult> BookRentalAsync(long userId, CourtRentalRequest request, CancellationToken ct) => repository.BookRentalAsync(userId, request, ct);
    public Task<RegisterSessionResult> RegisterCourtSlotsAsync(long userId, IReadOnlyList<long> sessionIds, bool needsReferee, CancellationToken ct) => repository.RegisterCourtSlotsAsync(userId, sessionIds, needsReferee, ct);
    public Task<RegisterSessionResult> RegisterWholeCourtAsync(long userId,long sessionId,CancellationToken ct) => repository.RegisterWholeCourtAsync(userId,sessionId,ct);
    public bool IsDateRangeValid(DateOnly? fromDate, DateOnly? toDate) => !fromDate.HasValue || !toDate.HasValue || fromDate.Value <= toDate.Value;
    public Task<IReadOnlyList<TimeSlotSummary>> GetTimeSlotsAsync(CancellationToken cancellationToken) => repository.GetTimeSlotsAsync(cancellationToken);
    public Task<IReadOnlyList<VenueSummary>> GetVenuesAsync(CancellationToken cancellationToken) => repository.GetVenuesAsync(cancellationToken);
    public Task<IReadOnlyList<SessionSummary>> GetSessionsAsync(SessionFilter filter, long? currentUserId, CancellationToken cancellationToken) => repository.GetSessionsAsync(filter, currentUserId, cancellationToken);
    public Task<SessionDetails?> GetSessionByIdAsync(long id, long? currentUserId, CancellationToken cancellationToken) => repository.GetSessionByIdAsync(id, currentUserId, cancellationToken);
    public Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, CancellationToken cancellationToken) => repository.RegisterSessionAsync(userId, sessionId, cancellationToken);
    public Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, CancellationToken cancellationToken) => repository.RegisterLateEntryAsync(userId, sessionId, expectedRevision, cancellationToken);
    public Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, CancellationToken cancellationToken) =>
        repository.RegisterSessionAsync(userId, sessionId, quantity, cancellationToken);
    public Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, CancellationToken cancellationToken) =>
        repository.RegisterLateEntryAsync(userId, sessionId, expectedRevision, quantity, cancellationToken);
    public Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, bool requestAssessment, CancellationToken ct)
        => repository.RegisterSessionAsync(userId, sessionId, quantity, requestAssessment, ct);
    public Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, bool requestAssessment, CancellationToken ct)
        => repository.RegisterLateEntryAsync(userId, sessionId, expectedRevision, quantity, requestAssessment, ct);
    public Task<CounterTicketReceipt?> GetCounterReceiptAsync(string orderCode, CancellationToken ct)
        => repository.GetCounterReceiptAsync(orderCode, ct);

    public Task<RegisterSessionResult> RegisterCounterAsync(long staffId, long sessionId, CounterSessionRequest request, CancellationToken ct)
        => repository.RegisterCounterAsync(staffId, sessionId, request, ct);
}
