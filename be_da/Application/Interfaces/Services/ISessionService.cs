using be_da.Application.DTOs;
using be_da.Domain.Entities;

namespace be_da.Application.Interfaces.Services;
public interface ISessionService
{
    Task<RentalAvailability> SearchRentalsAsync(CourtRentalSearch search, CancellationToken ct) => throw new NotSupportedException();
    Task<RegisterSessionResult> BookRentalAsync(long userId, CourtRentalRequest request, CancellationToken ct) => throw new NotSupportedException();
    Task<RegisterSessionResult> RegisterCourtSlotsAsync(long userId, IReadOnlyList<long> sessionIds, bool needsReferee, CancellationToken ct) =>
        Task.FromResult(new RegisterSessionResult(false, "WHOLE_COURT_UNAVAILABLE", "Chưa hỗ trợ thuê sân tại đây."));
    Task<RegisterSessionResult> RegisterWholeCourtAsync(long userId, long sessionId, CancellationToken ct) => RegisterCourtSlotsAsync(userId, [sessionId], false, ct);
    bool IsDateRangeValid(DateOnly? fromDate, DateOnly? toDate);
    Task<IReadOnlyList<TimeSlotSummary>> GetTimeSlotsAsync(CancellationToken cancellationToken);
    Task<IReadOnlyList<VenueSummary>> GetVenuesAsync(CancellationToken cancellationToken);
    Task<IReadOnlyList<SessionSummary>> GetSessionsAsync(SessionFilter filter, long? currentUserId, CancellationToken cancellationToken);
    Task<SessionDetails?> GetSessionByIdAsync(long id, long? currentUserId, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, bool requestAssessment, CancellationToken ct)
        => RegisterSessionAsync(userId, sessionId, quantity, ct);
    Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, bool requestAssessment, CancellationToken ct)
        => RegisterLateEntryAsync(userId, sessionId, expectedRevision, quantity, ct);
    Task<CounterTicketReceipt?> GetCounterReceiptAsync(string orderCode, CancellationToken ct)
        => Task.FromResult<CounterTicketReceipt?>(null);

    Task<RegisterSessionResult> RegisterCounterAsync(long staffId, long sessionId, CounterSessionRequest request, CancellationToken ct)
        => throw new NotSupportedException();
}
