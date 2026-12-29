using be_da.Application.DTOs;
using be_da.Domain.Entities;

namespace be_da.Application.Interfaces.Repositories;
public interface ISessionStore
{
    Task<RentalAvailability> SearchRentalsAsync(CourtRentalSearch search, CancellationToken ct) => throw new NotSupportedException();
    Task<RegisterSessionResult> BookRentalAsync(long userId, CourtRentalRequest request, CancellationToken ct) => throw new NotSupportedException();
    Task<RegisterSessionResult> RegisterCourtSlotsAsync(long userId, IReadOnlyList<long> sessionIds, bool needsReferee, CancellationToken ct) =>
        Task.FromResult(new RegisterSessionResult(false, "WHOLE_COURT_UNAVAILABLE", "Chưa hỗ trợ thuê sân tại đây."));
    Task<RegisterSessionResult> RegisterWholeCourtAsync(long userId, long sessionId, CancellationToken ct) =>
        Task.FromResult(new RegisterSessionResult(false, "WHOLE_COURT_UNAVAILABLE", "Chưa hỗ trợ bao sân tại đây."));
    Task<RegisterSessionResult> AcceptInvitationAsync(long userId, long invitationId, bool requestAssessment, CancellationToken ct) => AcceptInvitationAsync(userId, invitationId, ct);
    Task<RegisterSessionResult> AcceptInvitationAsync(long userId, long invitationId, CancellationToken ct) => throw new NotSupportedException();
    Task<IReadOnlyList<TimeSlotSummary>> GetTimeSlotsAsync(CancellationToken cancellationToken);
    Task<IReadOnlyList<VenueSummary>> GetVenuesAsync(CancellationToken cancellationToken) => Task.FromResult<IReadOnlyList<VenueSummary>>([]);
    Task<IReadOnlyList<SessionSummary>> GetSessionsAsync(SessionFilter filter, long? currentUserId, CancellationToken cancellationToken);
    Task<SessionDetails?> GetSessionByIdAsync(long id, long? currentUserId, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, CancellationToken cancellationToken);
    Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, CancellationToken cancellationToken) =>
        quantity == 1 ? RegisterSessionAsync(userId, sessionId, cancellationToken)
            : Task.FromResult(new RegisterSessionResult(false, "INVALID_QUANTITY", "Số lượng vé không hợp lệ."));
    Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, CancellationToken cancellationToken) => throw new NotSupportedException("Late-entry registration is not supported by this store.");
    Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, CancellationToken cancellationToken) =>
        quantity == 1 ? RegisterLateEntryAsync(userId, sessionId, expectedRevision, cancellationToken)
            : Task.FromResult(new RegisterSessionResult(false, "INVALID_QUANTITY", "Số lượng vé không hợp lệ."));
    Task<RegisterSessionResult> RegisterSessionAsync(long userId, long sessionId, int quantity, bool requestAssessment, CancellationToken ct)
        => RegisterSessionAsync(userId, sessionId, quantity, ct);
    Task<RegisterSessionResult> RegisterLateEntryAsync(long userId, long sessionId, long expectedRevision, int quantity, bool requestAssessment, CancellationToken ct)
        => RegisterLateEntryAsync(userId, sessionId, expectedRevision, quantity, ct);
    Task<CounterTicketReceipt?> GetCounterReceiptAsync(string orderCode, CancellationToken ct)
        => Task.FromResult<CounterTicketReceipt?>(null);

    Task<RegisterSessionResult> RegisterCounterAsync(long staffId, long sessionId, CounterSessionRequest request, CancellationToken ct)
        => throw new NotSupportedException();
}
