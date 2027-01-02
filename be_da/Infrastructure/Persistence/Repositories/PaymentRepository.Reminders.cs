using Microsoft.EntityFrameworkCore;
using TKSC.Application.Services.Notifications;
using TKSC.Domain.Exceptions;
using TKSC.Domain.Payments;

namespace TKSC.Infrastructure.Persistence.Repositories;

public sealed partial class PaymentRepository
{
    private static readonly TimeSpan VenueOffset = TimeSpan.FromHours(7);

    public async Task SendCheckInReminderAsync(long sessionId, long ticketId, long refereeId, TimeProvider clock, CancellationToken ct)
    {
        var orderId = await db.Tickets.AsNoTracking()
            .Where(t => t.Id == ticketId && t.SessionId == sessionId
                && t.Session.SessionReferees.Any(r => r.RefereeId == refereeId))
            .Select(t => (long?)t.OrderId)
            .SingleOrDefaultAsync(ct) ?? throw new PaymentException(404, "Không tìm thấy vé trong buổi được phân công.");

        await InTransactionAsync(orderId, null, async order =>
        {
            var ticket = order?.Tickets.SingleOrDefault(t => t.Id == ticketId && t.SessionId == sessionId);
            var session = await db.Sessions.AsNoTracking()
                .Where(s => s.Id == sessionId && s.SessionReferees.Any(r => r.RefereeId == refereeId))
                .Select(s => new { s.SessionDate, s.Status, s.TimeSlot.EndTime })
                .SingleOrDefaultAsync(ct);
            if (ticket is null || session is null)
                throw new PaymentException(404, "Không tìm thấy vé trong buổi được phân công.");

            var now = clock.GetUtcNow().ToOffset(VenueOffset);
            if (session.SessionDate != DateOnly.FromDateTime(now.DateTime)
                || TimeOnly.FromDateTime(now.DateTime) >= session.EndTime
                || session.Status.ToLowerInvariant() is not ("open" or "published" or "closed" or "ongoing"))
                throw new PaymentException(409, "Chỉ có thể nhắc điểm danh trong ngày chơi và trước khi buổi chơi kết thúc.");

            if (!string.Equals(order!.Status, "paid", StringComparison.OrdinalIgnoreCase)
                || !string.Equals(ticket.Status, "confirmed", StringComparison.OrdinalIgnoreCase) || ticket.CheckedInBy != null
                || (LateEntryRules.IsLate(ticket.TicketCode) && (ticket.LateEntryEndsAt is not { } expiresAt || expiresAt <= now || !ticket.LateEntryEligible)))
                throw new PaymentException(409, "Vé đã điểm danh hoặc không còn hiệu lực. Vui lòng tải lại danh sách.");

            var holderId = await db.Players.Where(p => p.Id == ticket.PlayerId).Select(p => p.UserId).SingleAsync(ct);
            if (!await db.Notifications.AnyAsync(n => n.UserId == holderId && n.ReferenceId == ticketId
                && n.Channel == "web" && n.ReferenceType == TicketNotifications.CheckInReminder, ct))
            {
                db.Notifications.AddRange(TicketNotifications.CreateReminder(TicketNotifications.CheckInReminder, ticketId, holderId,
                    "Bạn đã đến buổi chơi và chưa điểm danh. Vui lòng mở mã QR trong Vé của tôi và đưa cho trọng tài."));
            }

            return 0;
        });
    }

    public async Task QueueUpcomingSessionRemindersAsync(TimeProvider clock, CancellationToken ct)
    {
        // Serialize this sweep across app instances. The web notification records that the ticket was handled.
        await InTransactionAsync(null, "ticket-upcoming-session-reminders", async _ =>
        {
            var now = clock.GetUtcNow().ToOffset(VenueOffset);
            var cutoff = now.AddHours(1);
            var today = DateOnly.FromDateTime(now.DateTime);
            var currentTime = TimeOnly.FromDateTime(now.DateTime);
            var cutoffDate = DateOnly.FromDateTime(cutoff.DateTime);
            var cutoffTime = TimeOnly.FromDateTime(cutoff.DateTime);
            var tickets = await db.Tickets.AsNoTracking()
                .Where(t => t.Order.Status.ToLower() == "paid" && t.Status.ToLower() == "confirmed" && t.CheckedInBy == null
                    && (t.Session.Status.ToLower() == "open" || t.Session.Status.ToLower() == "published" || t.Session.Status.ToLower() == "closed")
                    && (t.Session.SessionDate > today || (t.Session.SessionDate == today && t.Session.TimeSlot.StartTime > currentTime))
                    && (t.Session.SessionDate < cutoffDate || (t.Session.SessionDate == cutoffDate && t.Session.TimeSlot.StartTime <= cutoffTime))
                    && !db.Notifications.Any(n => n.UserId == t.Player.UserId && n.ReferenceId == t.Id
                        && n.Channel == "web" && n.ReferenceType == TicketNotifications.UpcomingSessionReminder))
                .Select(t => new { t.Id, HolderId = t.Player.UserId, Sport = t.Session.Sport.Name,
                    t.Session.SessionDate, t.Session.TimeSlot.StartTime })
                .ToListAsync(ct);

            foreach (var ticket in tickets)
            {
                var sport = ticket.Sport == "Badminton" ? "Cầu lông" : ticket.Sport;
                var title = FormattableString.Invariant($"Bạn sắp có buổi chơi {sport} lúc {ticket.StartTime:HH:mm} ngày {ticket.SessionDate:dd/MM/yyyy}. Mở Vé của tôi để xem thông tin và mã QR.");
                db.Notifications.AddRange(TicketNotifications.CreateReminder(TicketNotifications.UpcomingSessionReminder, ticket.Id, ticket.HolderId, title));
            }

            await db.SaveChangesAsync(ct);
            return 0;
        });
    }
}
