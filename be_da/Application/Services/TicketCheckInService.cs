using TKSC.Domain.Exceptions;
using be_da.Application.Interfaces.Services;
using TKSC.Application.DTOs;
using TKSC.Application.Interfaces.Services;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.Interfaces.External;
using TKSC.Domain.Entities;
using TKSC.Domain.Payments;

namespace TKSC.Application.Services;
public sealed class TicketCheckInService(IPaymentRepository repository, TimeProvider clock) : ITicketCheckInService
{
    public async Task<IReadOnlyList<AssignedSessionSummary>> GetAssignedSessionsAsync(long actorId)
    {
        var sessions = await repository.GetAssignedSessionsAsync(actorId);
        var localNow = clock.GetUtcNow().ToOffset(TimeSpan.FromHours(7));
        var today = DateOnly.FromDateTime(localNow.DateTime);
        var nowTime = TimeOnly.FromDateTime(localNow.DateTime);
        return sessions.Select(session =>
        {
            if (session.WholeCourt) return session with
            {
                ConditionCode = "private_court",
                ConditionMessage = session.NeedsReferee ? "Thuê riêng · Có yêu cầu trọng tài · Không cần điểm danh." : "Thuê riêng · Không cần trọng tài hoặc điểm danh."
            };
            var status = session.SessionStatus.ToLowerInvariant();
            var hasEnded = session.SessionDate < today || (session.SessionDate == today && nowTime >= session.EndTime);
            var hasStarted = session.SessionDate == today && nowTime >= session.StartTime;
            var (conditionCode, conditionMessage) = status switch
            {
                "cancelled" => ("not_ready", "Buổi đã bị hủy, không thể điểm danh."),
                "suspended" => ("not_ready", "Buổi đang tạm dừng, không thể điểm danh."),
                _ when hasEnded => ("completed", "Buổi đã kết thúc."),
                "completed" => ("not_ready", "Buổi hiện không thể điểm danh."),
                _ when hasStarted => ("ready", "Buổi đang diễn ra, có thể điểm danh người chơi."),
                _ => ("not_ready", "Buổi chưa đến giờ bắt đầu.")
            };
            return session with
            {
                ConditionCode = conditionCode,
                ConditionMessage = conditionMessage
            };
        }).ToList();
    }

    public async Task<IReadOnlyList<CheckInRosterEntry>> GetSessionRosterAsync(long sessionId, long actorId)
    {
        if (sessionId <= 0)
            throw new PaymentException(400, "Buổi chơi không hợp lệ.");
        return await repository.GetSessionRosterAsync(sessionId, actorId)
            ?? throw new PaymentException(404, "Không tìm thấy buổi được phân công.");
    }

    public Task SendReminderAsync(long sessionId, long ticketId, long refereeId, CancellationToken ct) =>
        repository.SendCheckInReminderAsync(sessionId, ticketId, refereeId, clock, ct);

    public async Task<CheckInResult> ExecuteAsync(string? ticketCode, long actorId, bool manager, bool confirm, long? expectedSessionId = null, long? expectedTicketId = null)
    {
        var code = ticketCode?.Trim();
        if (string.IsNullOrWhiteSpace(code) || code.Length > 100)
            throw new PaymentException(400, "Mã QR hoặc mã vé không hợp lệ.");
        var orderId = await repository.FindOrderForTicketCodeAsync(code) ?? throw new PaymentException(404, "Không tìm thấy vé. Hãy quét QR vé vào sân, không phải QR thanh toán.");
        // The same order lock is used by payment and cancellation, so admission cannot race a cancellation.
        return await repository.InTransactionAsync(orderId, null, async order =>
        {
            if (WholeCourtBooking.IsOrder(order?.OrderCode))
                throw new PaymentException(409, "Đơn thuê sân riêng không cần điểm danh.");
            var context = await repository.GetCheckInContextAsync(code, actorId) ?? throw new PaymentException(404, "Không tìm thấy vé.");
            if (expectedSessionId.HasValue && context.SessionId != expectedSessionId.Value)
                throw new PaymentException(409, "Vé không thuộc buổi đang được chọn.");
            if (!manager && !context.Assigned)
                throw new PaymentException(403, "Bạn không được phân công điểm danh buổi chơi này.");
            var anchor = order?.Tickets.SingleOrDefault(t => t.Id == context.TicketId && t.TicketCode == code)
                ?? throw new PaymentException(404, "Không tìm thấy vé.");
            if (!string.Equals(order!.Status, "paid", StringComparison.OrdinalIgnoreCase))
                throw new PaymentException(409, "Vé chưa thanh toán, đã hủy hoặc không còn hiệu lực. Không thể vào sân.");

            var ticket = anchor;
            int? remainingAdmissions = null;
            IReadOnlyList<GroupAdmissionSeat>? groupSeats = null;
            string HolderName(Ticket seat) => GroupTicketCode.IsGuest(seat.TicketCode)
                ? $"Khách đi cùng {seat.TicketCode![^1]} · {context.HolderName}"
                : context.HolderName;
            var groupCode = GroupTicketCode.GetGroup(code);
            if (groupCode is not null)
            {
                var group = order.Tickets.Where(t => t.SessionId == anchor.SessionId && GroupTicketCode.GetGroup(t.TicketCode) == groupCode).ToList();
                var available = group.Where(t => IsConfirmed(t) && !IsCheckedIn(t)).OrderBy(t => t.Id).ToList();
                remainingAdmissions = available.Count;
                if (GroupTicketCode.IsGroup(code))
                {
                    if (confirm)
                    {
                        ticket = group.SingleOrDefault(t => t.Id == expectedTicketId)
                            ?? throw new PaymentException(409, "Quét lại mã nhóm để xác nhận lượt vào sân.");
                    }
                    else
                    {
                        ticket = available.FirstOrDefault()
                            ?? throw new PaymentException(409, "Mã nhóm đã hết lượt vào sân.");
                        groupSeats = available.Select(seat => new GroupAdmissionSeat(seat.Id, HolderName(seat))).ToList();
                    }
                }
            }

            var already = IsCheckedIn(ticket);
            if (!IsConfirmed(ticket) && !string.Equals(ticket.Status, "checkedin", StringComparison.OrdinalIgnoreCase))
                throw new PaymentException(409, "Vé đã hủy hoặc không còn hiệu lực. Không thể vào sân.");
            if (LateEntryRules.IsLate(ticket.TicketCode))
            {
                if (ticket.LateEntryEndsAt is null || ticket.LateEntryEndsAt <= clock.GetUtcNow())
                    throw new PaymentException(409, "Vé phần buổi còn lại đã hết hiệu lực.");
                if (!already && !ticket.LateEntryEligible)
                    throw new PaymentException(409, "Vé không còn đủ điều kiện giờ chơi hoặc sức chứa. Liên hệ Staff xử lý.");
            }

            if (!already)
            {
                var localNow = clock.GetUtcNow().ToOffset(TimeSpan.FromHours(7));
                if (context.SessionDate != DateOnly.FromDateTime(localNow.DateTime) || TimeOnly.FromDateTime(localNow.DateTime) >= context.EndTime || context.SessionStatus.ToLowerInvariant()is "cancelled" or "completed" or "suspended")
                    throw new PaymentException(409, "Vé chỉ được check-in trong ngày chơi và trước khi buổi chơi kết thúc.");
                if (confirm)
                {
                    repository.AddAudit(new AuditLog { ActorId = actorId, Action = "ticket_checked_in", EntityType = "Ticket", EntityId = ticket.Id, OldValue = ticket.Status, NewValue = $"checkedin; {clock.GetUtcNow():O}; session={ticket.SessionId}" });
                    ticket.Status = "checkedin";
                    ticket.CheckedInBy = actorId;
                    await repository.SaveAsync();
                    if (remainingAdmissions.HasValue)
                        remainingAdmissions--;
                }
            }

            return new CheckInResult(ticket.Id, code, HolderName(ticket), context.SportName, context.CourtName,
                context.SessionDate, context.StartTime, context.EndTime, already || confirm, ticket.CheckedInBy, context.SessionId, remainingAdmissions)
            {
                GroupSeats = groupSeats
            };
        });
    }
    private static bool IsConfirmed(Ticket ticket) => string.Equals(ticket.Status, "confirmed", StringComparison.OrdinalIgnoreCase);

    private static bool IsCheckedIn(Ticket ticket) =>
        ticket.CheckedInBy is not null || string.Equals(ticket.Status, "checkedin", StringComparison.OrdinalIgnoreCase);
}
