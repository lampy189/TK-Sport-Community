using TKSC.Domain.Payments;
using TKSC.Domain.Exceptions;
using System.Data;
using Microsoft.Data.SqlClient;
using Microsoft.EntityFrameworkCore.Storage;
using TKSC.Application.Services.Notifications;
using Microsoft.EntityFrameworkCore;
using TKSC.Application.DTOs;
using TKSC.Application.Interfaces.Services;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.Interfaces.External;
using TKSC.Domain.Entities;
using TKSC.Infrastructure.Persistence.Contexts;
using TKSC.Application.Mappings;

namespace TKSC.Infrastructure.Persistence.Repositories;
public sealed partial class PaymentRepository(Sep490Context db) : IPaymentRepository
{
    public async Task<OrderSummary?> GetOrderAsync(long orderId, long payerId)
    {
        var order = await db.SocialBookingOrders.AsNoTracking().Include(o => o.Payments).Include(o => o.Tickets).SingleOrDefaultAsync(o => o.Id == orderId && o.PayerId == payerId);
        if (order is null)
            return null;
        var tickets = await db.Tickets.AsNoTracking().Where(t => t.OrderId == orderId).Select(PaymentMappings.TicketProjection).ToListAsync();
        return PaymentMappings.ToSummary(order)with
        {
            Tickets = await Decorate(tickets, payerId)
        };
    }

    public async Task<IReadOnlyList<TicketSummary>> GetTicketsAsync(long userId)
    {
        var tickets = await db.Tickets.AsNoTracking().Where(t => t.Player.UserId == userId || t.Order.PayerId == userId).Select(PaymentMappings.TicketProjection).ToListAsync();
        return await Decorate(tickets, userId);
    }

    private async Task<IReadOnlyList<TicketSummary>> Decorate(List<TicketSummary> tickets, long userId)
    {
        var ids = tickets.Select(t => t.Id).ToList();
        var sessions = tickets.Select(t => t.SessionId).Distinct().ToList();
        var owned = await db.SocialBookingOrders.Where(o => o.PayerId == userId).Select(o => o.Id).ToListAsync();
        var held = await db.Tickets.Where(t => ids.Contains(t.Id) && t.Player.UserId == userId).Select(t => t.Id).ToListAsync();
        var changes = await db.TicketChanges.AsNoTracking().Where(c => ids.Contains(c.TicketId) && c.Status == "requested").ToListAsync();
        var issues = await db.AuditLogs.AsNoTracking().Where(a => a.EntityType == "Session" && a.Action == "venue_condition_issue" && a.EntityId != null && sessions.Contains(a.EntityId.Value)).OrderByDescending(a => a.Id).ToListAsync();
        // Whole-order amounts and payment references belong to the payer only.
        var orderIds = tickets.Select(t => t.OrderId).Distinct().ToList();
        var payments = await db.Payments.AsNoTracking().Where(p => p.OrderId != null && owned.Contains(p.OrderId.Value) && orderIds.Contains(p.OrderId.Value))
            .Select(p => new { p.OrderId, Summary = new PaymentSummary(p.Id, p.ReferenceCode, p.Status, p.AmountVnd) }).ToListAsync();
        var visiblePayments = await db.Payments.AsNoTracking().Where(p => p.OrderId != null && orderIds.Contains(p.OrderId.Value)).Select(p=>new { p.Id, p.OrderId }).ToListAsync();
        var paymentIds = visiblePayments.Select(p=>p.Id).ToList();
        var refunds = await db.Refunds.AsNoTracking().Where(r => ids.Contains(r.TicketId)).Select(r => new { r.Id, r.TicketId, r.AmountVnd, r.Status, Recipient = r.Recipient.FullName }).ToListAsync();
        var refundIds = refunds.Select(r => r.Id).ToList();
        var events = await db.AuditLogs.AsNoTracking().Where(a => a.EntityId != null &&
            ((a.EntityType == "Ticket" && ids.Contains(a.EntityId.Value)) || (a.EntityType == "Refund" && refundIds.Contains(a.EntityId.Value)) || (a.EntityType == "Payment" && paymentIds.Contains(a.EntityId.Value))))
            .OrderBy(a => a.Id).Select(a => new { a.Id, a.EntityType, a.EntityId, a.Action }).ToListAsync();
        // Never expose raw audit payloads containing payout accounts or private notes.
        var labels = new Dictionary<string, string> {
            ["ticket_cancelled"] = "Đã hủy vé", ["ticket_checked_in"] = "Đã check-in", ["payos_payment_confirmed"] = "Đã xác nhận thanh toán đơn", ["refund_decision"] = "Đã duyệt khoản hoàn",
            ["refund_rejected"] = "Đã từ chối khoản hoàn", ["refund_payout"] = "Đã ghi chứng từ tiền ra, chờ xác minh",
            ["refund_completed"] = "Đã xác minh hoàn tiền", ["refund_failed"] = "Hoàn tiền thất bại"
        };
        var lateEnds = new Dictionary<long, DateTimeOffset>();
        if (tickets.Any(t => TKSC.Domain.Payments.LateEntryRules.IsLate(t.TicketCode)))
        {
            await db.Database.OpenConnectionAsync();
            try
            {
                await using var cmd = db.Database.GetDbConnection().CreateCommand();
                cmd.CommandText = "SELECT lt.ticket_id,lt.ends_at FROM dbo.late_entry_tickets lt JOIN dbo.tickets t ON t.id=lt.ticket_id JOIN dbo.players p ON p.id=t.player_id JOIN dbo.social_booking_orders o ON o.id=t.order_id WHERE p.user_id=@user OR o.payer_id=@user";
                var p = cmd.CreateParameter();
                p.ParameterName = "@user";
                p.Value = userId;
                cmd.Parameters.Add(p);
                await using var reader = await cmd.ExecuteReaderAsync();
                while (await reader.ReadAsync())
                    lateEnds[reader.GetInt64(0)] = reader.GetFieldValue<DateTimeOffset>(1);
            }
            finally
            {
                await db.Database.CloseConnectionAsync();
            }
        }

        return tickets.Select(t => t with { GroupCode = GroupTicketCode.GetGroup(t.TicketCode),
            HolderName = GroupTicketCode.IsGuest(t.TicketCode) ? $"Khách đi cùng · {t.HolderName}" : t.HolderName, Refunds = refunds.Where(r=>r.TicketId==t.Id).Select(r=>new PersonalRefundSummary(r.Id,r.AmountVnd,r.Status,r.Recipient,events.Any(a=>a.EntityType=="Refund" && a.EntityId==r.Id && a.Action=="refund_payout"))).ToList(), Payments = payments.Where(p => p.OrderId == t.OrderId).Select(p => p.Summary).ToList(),
            History = events.Where(a => (a.EntityType == "Ticket" ? a.EntityId == t.Id : a.EntityType == "Payment" ? visiblePayments.Any(p=>p.Id==a.EntityId && p.OrderId==t.OrderId) : refunds.Any(r => r.Id == a.EntityId && r.TicketId == t.Id)) && labels.ContainsKey(a.Action ?? ""))
                .Select(a => new TicketHistoryEntry(a.Id, labels[a.Action!])).ToList(), CanManage = owned.Contains(t.OrderId), CanResolveIssue = owned.Contains(t.OrderId) || held.Contains(t.Id), PendingChangeId = changes.FirstOrDefault(c => c.TicketId == t.Id)?.Id, VenueIssue = issues.FirstOrDefault(a => a.EntityId == t.SessionId)?.NewValue?.Split(" | ", 2).Last(), TicketKind = TKSC.Domain.Payments.LateEntryRules.IsLate(t.TicketCode) ? "remaining" : "social", ValidUntil = lateEnds.TryGetValue(t.Id, out var until) ? until : null, Valid = t.Valid && (!TKSC.Domain.Payments.LateEntryRules.IsLate(t.TicketCode) || (lateEnds.TryGetValue(t.Id, out var end) && end > DateTimeOffset.UtcNow)) }).ToList();
    }

    public async Task<IReadOnlyList<ReviewSummary>> GetReviewsAsync()
    {
        var payments = await db.Payments.AsNoTracking().Where(p => p.Status == "review_required" && p.OrderId != null && p.GoodsOrderId == null).OrderByDescending(p => p.Id).ToListAsync();
        var ids = payments.Select(p => p.Id).ToList();
        var audits = await db.AuditLogs.AsNoTracking().Where(a => a.EntityType == "Payment" && a.EntityId != null && ids.Contains(a.EntityId.Value)).ToListAsync();
        var result = payments.Select(p => new ReviewSummary(p.Id, p.OrderId, p.ReferenceCode, p.AmountVnd, p.Status, audits.Where(a => a.EntityId == p.Id).Select(a => new ReviewReason(a.Action, a.NewValue)).ToList())).ToList();
        var unmatched = await db.BankTransactions.AsNoTracking().Where(e => e.MatchedPaymentId == null && e.MatchStatus == "review_required").OrderByDescending(e => e.Id).ToListAsync();
        result.AddRange(unmatched.Select(e => new ReviewSummary(-e.Id, null, e.ReferenceCode ?? e.ExternalId, e.AmountVnd, "review_required", [new("unmatched_transfer", "Giao dịch đã xác thực nhưng không khớp đơn social.")])));
        return result;
    }

    public Task<long?> FindOrderForPaymentAsync(long paymentId) => db.Payments.AsNoTracking().Where(p => p.Id == paymentId && p.Method == "payos").Select(p => p.OrderId).SingleOrDefaultAsync();
    public async Task<T> InTransactionAsync<T>(long? orderId, string? eventKey, Func<SocialBookingOrder?, Task<T>> action)
    {
        while (true)
        {
            // Avoid stale tracked entities between the two phases of a gateway request.
            db.ChangeTracker.Clear();
            // Discover the sessions without keeping ticket locks while waiting for a booking.
            var sessionIds = orderId.HasValue
                ? await db.Tickets.AsNoTracking().Where(t => t.OrderId == orderId.Value)
                    .Select(t => t.SessionId).Distinct().OrderBy(id => id).ToListAsync()
                : [];
            await using var transaction = await db.Database.BeginTransactionAsync(IsolationLevel.Serializable);
            if (eventKey is not null)
            {
                // Same bank reference must be processed once even if delivered against different orders.
                await db.Database.ExecuteSqlInterpolatedAsync($@"
                    DECLARE @result int;
                    EXEC @result = sp_getapplock @Resource={eventKey}, @LockMode='Exclusive',
                        @LockOwner='Transaction', @LockTimeout=10000;
                    IF @result < 0 THROW 51000, 'Cannot acquire payment event lock', 1;");
            }

            // Registration also locks the session before checking tickets and orders.
            // Tracking the sessions here lets EF populate Ticket.Session when tickets load.
            foreach (var sessionId in sessionIds)
                await db.Sessions.FromSqlInterpolated($"SELECT * FROM sessions WITH (UPDLOCK,HOLDLOCK) WHERE id={sessionId}").SingleAsync();

            SocialBookingOrder? order = null;
            if (orderId is not null)
            {
                order = await db.SocialBookingOrders.FromSqlInterpolated($"SELECT * FROM social_booking_orders WITH (UPDLOCK, HOLDLOCK) WHERE id = {orderId.Value}").SingleOrDefaultAsync();
                if (order is not null)
                {
                    await db.Entry(order).Collection(o => o.Payments).LoadAsync();
                    await db.Entry(order).Collection(o => o.Tickets).LoadAsync();
                    // A transfer may have moved a ticket since discovery. Release the locks
                    // and acquire the new set in order before invoking the payment action.
                    if (order.Tickets.Any(t => !sessionIds.Contains(t.SessionId)))
                        continue;

                    foreach (var ticket in order.Tickets.Where(t => TKSC.Domain.Payments.LateEntryRules.IsLate(t.TicketCode)))
                        await be_da.Infrastructure.Persistence.Repositories.LateEntrySql.ValidatePayment((SqlConnection)db.Database.GetDbConnection(), (SqlTransaction)transaction.GetDbTransaction(), ticket, DateTimeOffset.UtcNow);
                }
            }

            var previousOrder = order?.Status ?? "";
            var previousTickets = order?.Tickets.ToDictionary(t => t.Id, t => t.Status) ?? new Dictionary<long, string>();
            var result = await action(order);
            if (order is not null)
            {
                foreach (var ticket in order.Tickets)
                {
                    var kind = TicketNotifications.Event(previousTickets.GetValueOrDefault(ticket.Id, ""), ticket.Status, previousOrder, order.Status);
                    if (kind is null)
                        continue;
                    var holderId = await db.Players.Where(p => p.Id == ticket.PlayerId).Select(p => p.UserId).SingleAsync();
                    db.Notifications.AddRange(TicketNotifications.Create(kind, ticket.Id, order.PayerId, holderId));
                }

                await db.SaveChangesAsync();
            }

            await transaction.CommitAsync();
            return result;
        }
    }

    public Task<bool> EventExistsAsync(string externalId) => db.BankTransactions.AnyAsync(e => e.ExternalId == externalId);
    public void AddPayment(Payment payment) => db.Payments.Add(payment);
    public void AddEvent(BankTransaction bankEvent) => db.BankTransactions.Add(bankEvent);
    public void AddAudit(AuditLog audit) => db.AuditLogs.Add(audit);
    public Task<TicketCancelContext?> GetTicketCancelContextAsync(long ticketId) => db.Tickets.AsNoTracking().Where(t => t.Id == ticketId).Select(t => new TicketCancelContext(t.OrderId, t.Session.SessionDate, t.Session.TimeSlot.StartTime)).SingleOrDefaultAsync();
    public void AddRefund(Refund refund) => db.Refunds.Add(refund);
    public Task<long?> FindOrderForTicketCodeAsync(string code) => db.Tickets.AsNoTracking().Where(t => t.TicketCode == code).Select(t => (long? )t.OrderId).SingleOrDefaultAsync();
    public async Task<IReadOnlyList<AssignedSessionSummary>> GetAssignedSessionsAsync(long actorId)
    {
        // Preserve assigned-referee admission on databases awaiting the center upgrade.
        // Managers remain denied until their persisted venue assignment exists.
        var scoped = await HasVenueAssignmentAsync() ? db.Sessions.FromSqlInterpolated($"""
            SELECT s.* FROM dbo.sessions s JOIN dbo.courts c ON c.id=s.court_id
            WHERE EXISTS(SELECT 1 FROM dbo.session_referees sr WHERE sr.session_id=s.id AND sr.referee_id={actorId})
             OR EXISTS(SELECT 1 FROM dbo.users u JOIN dbo.roles r ON r.id=u.role_id WHERE u.id={actorId}
               AND LOWER(r.code)='manager' AND LOWER(u.status)='active' AND u.deleted_at IS NULL AND u.venue_id=c.venue_id)
            """) : db.Sessions.Where(s => s.SessionReferees.Any(sr => sr.RefereeId == actorId));
        var sessions = await scoped.AsNoTracking().OrderBy(sr => sr.SessionDate).ThenBy(sr => sr.TimeSlot.StartTime).Select(sr => new AssignedSessionSummary(sr.Id, sr.Sport.Name, sr.Court.Name ?? "Sân chưa đặt tên", sr.Court.Venue.Name ?? "TK Sport", sr.SessionDate, sr.TimeSlot.StartTime, sr.TimeSlot.EndTime, sr.Status, sr.Band, sr.Capacity, (short)sr.Tickets.Count(t => t.Status.ToLower() == "confirmed" || t.Status.ToLower() == "checkedin" || ((t.Status.ToLower() == "pending" || t.Status.ToLower() == "reserved") && t.Order.ExpiresAt > DateTimeOffset.UtcNow)), true, "not_ready", "Đang chờ kiểm tra điều kiện buổi chơi.") {
            WholeCourt = sr.Tickets.Any(t => t.Order.OrderCode.StartsWith(WholeCourtBooking.OrderPrefix) && (t.Status == "confirmed" || t.Status == "paid" || t.Status == "valid" || ((t.Status == "pending" || t.Status == "reserved") && t.Order.ExpiresAt > DateTimeOffset.UtcNow))),
            NeedsReferee = sr.Tickets.Any(t => t.Order.OrderCode.StartsWith("SBO-COURT-REF-") && (t.Status == "confirmed" || t.Status == "paid" || t.Status == "valid" || ((t.Status == "pending" || t.Status == "reserved") && t.Order.ExpiresAt > DateTimeOffset.UtcNow)))
        }).ToListAsync();
        return sessions;
    }

    public async Task<IReadOnlyList<CheckInRosterEntry>?> GetSessionRosterAsync(long sessionId, long actorId)
    {
        var hasVenueColumn = await HasVenueAssignmentAsync();
        var authorizedSessions = hasVenueColumn ? db.Sessions.FromSqlInterpolated($"""
            SELECT s.* FROM dbo.sessions s JOIN dbo.courts c ON c.id=s.court_id
            WHERE s.id={sessionId} AND (
                EXISTS(SELECT 1 FROM dbo.session_referees sr WHERE sr.session_id=s.id AND sr.referee_id={actorId})
                OR EXISTS(SELECT 1 FROM dbo.users u JOIN dbo.roles r ON r.id=u.role_id WHERE u.id={actorId}
                    AND LOWER(r.code)='manager' AND LOWER(u.status)='active' AND u.deleted_at IS NULL AND u.venue_id=c.venue_id))
            """) : db.Sessions.Where(s => s.Id == sessionId && s.SessionReferees.Any(sr => sr.RefereeId == actorId));
        if (!await authorizedSessions.AsNoTracking().AnyAsync()) return null;

        return await db.Tickets.AsNoTracking()
            .Where(t => t.SessionId == sessionId
                && !t.Order.OrderCode.StartsWith(WholeCourtBooking.OrderPrefix)
                && t.Order.Status.ToLower() == "paid"
                && (t.Status.ToLower() == "confirmed" || t.Status.ToLower() == "checkedin"))
            .OrderBy(t => t.Player.User.FullName).ThenBy(t => t.Id)
            .Select(t => new CheckInRosterEntry(t.Id, t.PlayerId,
                t.TicketCode != null && t.TicketCode.StartsWith(GroupTicketCode.GuestPrefix) ? "Khách đi cùng · " + t.Player.User.FullName : t.Player.User.FullName,
                t.TicketCode != null && t.TicketCode.StartsWith(GroupTicketCode.GuestPrefix) ? null : t.Player.PlayerSportProfiles.Where(p => p.SportId == t.Session.SportId).Select(p => p.CurrentBand).FirstOrDefault(),
                t.Player.PlayerSportProfiles.Where(p => p.SportId == t.Session.SportId).Select(p => p.RatingStatus).FirstOrDefault() == null
                    || t.Player.PlayerSportProfiles.Where(p => p.SportId == t.Session.SportId).Select(p => p.RatingStatus).FirstOrDefault()!.ToLower() != "rated",
                t.CheckedInBy != null || t.Status.ToLower() == "checkedin",
                db.Notifications.Any(n => n.ReferenceId == t.Id && n.UserId == t.Player.UserId
                    && n.Channel == "web" && n.ReferenceType == TicketNotifications.CheckInReminder),
                t.TicketCode != null && t.TicketCode.StartsWith(GroupTicketCode.GuestPrefix)))
            .ToListAsync();
    }

    private async Task<bool> HasVenueAssignmentAsync() => await db.Database.SqlQueryRaw<int>("SELECT CASE WHEN COL_LENGTH('dbo.users','venue_id') IS NOT NULL THEN 1 ELSE 0 END AS [Value]").SingleAsync() == 1;
    public async Task<CheckInContext?> GetCheckInContextAsync(string code, long actorId)
    {
        var scoped = await HasVenueAssignmentAsync() ? db.Tickets.FromSqlInterpolated($"""
        SELECT t.* FROM dbo.tickets t JOIN dbo.sessions s ON s.id=t.session_id JOIN dbo.courts c ON c.id=s.court_id
        WHERE EXISTS(SELECT 1 FROM dbo.session_referees sr WHERE sr.session_id=s.id AND sr.referee_id={actorId})
         OR EXISTS(SELECT 1 FROM dbo.users u JOIN dbo.roles r ON r.id=u.role_id WHERE u.id={actorId}
           AND LOWER(r.code)='manager' AND LOWER(u.status)='active' AND u.deleted_at IS NULL AND u.venue_id=c.venue_id)
        """) : db.Tickets.Where(t => t.Session.SessionReferees.Any(sr => sr.RefereeId == actorId));
        return await scoped.AsNoTracking().Where(t => t.TicketCode == code).Select(t => new CheckInContext(t.Id, t.OrderId, t.Session.SessionDate, t.Session.TimeSlot.EndTime, t.Session.Status, t.Session.SessionReferees.Any(r => r.RefereeId == actorId), t.Player.User.FullName, t.Session.Sport.Name, t.Session.Court.Name ?? "Sân chưa đặt tên", t.Session.TimeSlot.StartTime, t.SessionId)).SingleOrDefaultAsync();
    }

    public Task<bool> HasPendingChangeAsync(long ticketId) => db.TicketChanges.AnyAsync(c => c.TicketId == ticketId && c.Status == "requested");
    public async Task<IReadOnlyList<TicketFundingSummary>> GetFundingAsync(long ticketId) => await db.TicketFunding.Where(f => f.TicketId == ticketId && !f.Retired).Select(f => new TicketFundingSummary(f.PaymentId, f.AmountVnd)).ToListAsync();
    public Task QueueAssessmentRequestsAsync(long orderId) =>
        db.Database.ExecuteSqlRawAsync(
            be_da.Infrastructure.Persistence.Repositories.WorkflowSql.QueueAssessmentRequests,
            new SqlParameter("@order", orderId));

    public Task SaveAsync() => db.SaveChangesAsync();
}
