using System.Text.Json;
using Xunit.Abstractions;
using be_da.Application.DTOs;
using be_da.Application.Interfaces.Repositories;
using be_da.Application.Services;
using be_da.Domain.Operations;
using TKSC.Application.DTOs;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.Services;
using TKSC.Domain.Entities;
using TKSC.Domain.Exceptions;
using Xunit;

namespace TKSC.Api.Tests.DucUnit;

public sealed class DucUnitTests(ITestOutputHelper output)
{
    private object? actual;
    private void Record(object? observation) => actual = observation;
    private static readonly DateTimeOffset Now = new(2026, 11, 27, 5, 0, 0, TimeSpan.Zero);
    private static readonly DateOnly Today = new(2026, 11, 27);
    private static SubmitPolicyRequest ValidPolicy => new("PRICE_1", "Price", "Value", "Evidence", Now.AddDays(1), null, 1, "session", 10, 80000);
    private static AccessProposal ValidAccess => new(8, "Manager", 1, "grant", "Supported request");

    [Theory, MemberData(nameof(DucUnitCases.All), MemberType = typeof(DucUnitCases))]
    public async Task Run(string module, string caseId, string scenario)
    {
        var metadata = DucUnitCases.Describe(module, caseId);
        output.WriteLine($"Module: {module} | Case: {caseId}");
        output.WriteLine("Function: " + metadata.GetProperty("function").GetString());
        output.WriteLine("Input:\n" + metadata.GetProperty("input").GetString());
        output.WriteLine("Expected:\n" + metadata.GetProperty("expected").GetString());
        try
        {
            if (module == "TicketCheckIn") await CheckIn(scenario);
            else if (module == "OwnerPolicy") await Pricing(scenario);
            else await Access(scenario);
        }
        catch (Exception error)
        {
            actual = new { observation = actual, exception = error.GetType().Name, error.Message };
            throw;
        }
        finally { output.WriteLine("Actual:\n" + JsonSerializer.Serialize(actual, new JsonSerializerOptions { WriteIndented = true, Encoder = System.Text.Encodings.Web.JavaScriptEncoder.UnsafeRelaxedJsonEscaping })); }
    }

    private async Task CheckIn(string scenario)
    {
        var repo = new PaymentFake();
        var service = new TicketCheckInService(repo, new FixedClock());
        if (scenario.StartsWith("Roster") || scenario is "Ready" or "BeforeStart" or "AtStart" or "Cancelled")
        {
            if (scenario is "RosterValid" or "RosterZero" or "RosterMissing")
            {
                if (scenario == "RosterZero")
                {
                    var error = await Assert.ThrowsAsync<PaymentException>(() => service.GetSessionRosterAsync(0, 7));
                    Record(new { error.StatusCode, repo.RosterCalls }); Assert.Equal(400, error.StatusCode); Assert.Equal(0, repo.RosterCalls); return;
                }
                if (scenario == "RosterMissing")
                {
                    repo.Roster = null;
                    var missing = await Assert.ThrowsAsync<PaymentException>(() => service.GetSessionRosterAsync(10, 7)); Record(new { missing.StatusCode }); Assert.Equal(404, missing.StatusCode); return;
                }
                var rows = await service.GetSessionRosterAsync(10, 7);
                Record(new { count = rows.Count, repo.LastActor, repo.LastSession }); Assert.Single(rows); Assert.Equal(7, repo.LastActor); Assert.Equal(10, repo.LastSession); return;
            }
            var session = new AssignedSessionSummary(10, "Badminton", "Court", "Center", Today,
                new TimeOnly(11, 0), new TimeOnly(13, 0), "Open", "B3", 8, 1, true, "", "");
            var expected = "ready";
            switch (scenario)
            {
                case "BeforeStart": session = session with { StartTime = new TimeOnly(12, 0, 1) }; expected = "not_ready"; break;
                case "AtStart": session = session with { StartTime = new TimeOnly(12, 0) }; break;
                case "RosterAtEnd": session = session with { EndTime = new TimeOnly(12, 0) }; expected = "completed"; break;
                case "Cancelled": session = session with { SessionStatus = "cancelled" }; expected = "not_ready"; break;
                case "RosterYesterday": session = session with { SessionDate = Today.AddDays(-1) }; expected = "completed"; break;
                case "RosterSuspended": session = session with { SessionStatus = "suspended" }; expected = "not_ready"; break;
            }
            repo.Sessions = [session]; var result = Assert.Single(await service.GetAssignedSessionsAsync(7));
            Record(new { result.ConditionCode, result.ConditionMessage, repo.LastActor }); Assert.Equal(expected, result.ConditionCode); Assert.False(string.IsNullOrWhiteSpace(result.ConditionMessage));
            if (scenario == "RosterSuspended") Assert.Contains("tạm ngưng", result.ConditionMessage);
            Assert.Equal(7, repo.LastActor); return;
        }

        string? code = "QR-1"; bool confirm = scenario != "Inspect", manager = scenario == "Manager"; int? rejected = null;
        switch (scenario)
        {
            case "Blank": code = " "; rejected = 400; break;
            case "NullCode": code = null; rejected = 400; break;
            case "LongCode": code = new string('X', 101); rejected = 400; break;
            case "MaxCode": repo.Ticket.TicketCode = new string('X', 100); code = " " + repo.Ticket.TicketCode + " "; break;
            case "MissingOrder": repo.FoundOrder = null; rejected = 404; break;
            case "MissingContext": repo.Context = null; rejected = 404; break;
            case "WrongSession": rejected = 409; break;
            case "UnassignedReferee": repo.Context = repo.Context! with { Assigned = false }; rejected = 403; break;
            case "Manager": repo.Context = repo.Context! with { Assigned = false }; break;
            case "Unpaid": repo.Order.Status = "pending"; rejected = 409; break;
            case "CancelledTicket": repo.Ticket.Status = "cancelled"; rejected = 409; break;
            case "MissingTicket": repo.Order.Tickets.Clear(); rejected = 404; break;
            case "LateValid": case "LateExpired": case "LateIneligible": case "LateNoEnd":
                code = repo.Ticket.TicketCode = "LATE-1"; repo.Ticket.LateEntryEndsAt = Now.AddHours(1); repo.Ticket.LateEntryEligible = true;
                if (scenario == "LateExpired") { repo.Ticket.LateEntryEndsAt = Now; rejected = 409; }
                if (scenario == "LateIneligible") { repo.Ticket.LateEntryEligible = false; rejected = 409; }
                if (scenario == "LateNoEnd") { repo.Ticket.LateEntryEndsAt = null; rejected = 409; }
                break;
            case "Yesterday": repo.Context = repo.Context! with { SessionDate = Today.AddDays(-1) }; rejected = 409; break;
            case "AtEnd": repo.Context = repo.Context! with { EndTime = new TimeOnly(12, 0) }; rejected = 409; break;
            case "BeforeEnd": repo.Context = repo.Context! with { EndTime = new TimeOnly(12, 0, 1) }; break;
            case "Suspended": repo.Context = repo.Context! with { SessionStatus = "suspended" }; rejected = 409; break;
            case "AlreadyAfterEnd": repo.Ticket.Status = "checkedin"; repo.Ticket.CheckedInBy = 99; repo.Context = repo.Context! with { EndTime = new TimeOnly(11, 0) }; break;
        }
        if (rejected.HasValue)
        {
            var error = await Assert.ThrowsAsync<PaymentException>(() => service.ExecuteAsync(code, 7, manager, confirm, scenario == "WrongSession" ? 99 : 10));
            Record(new { error.StatusCode, error.Message, repo.Saves, audits = repo.Audits.Count, repo.Lookups }); Assert.Equal(rejected, error.StatusCode); Assert.Empty(repo.Audits); Assert.Equal(0, repo.Saves);
            if (scenario is "Blank" or "NullCode" or "LongCode") Assert.Equal(0, repo.Lookups);
            return;
        }
        var first = await service.ExecuteAsync(code, 7, manager, confirm, 10);
        Record(new { first, repo.Ticket.Status, repo.Ticket.CheckedInBy, repo.Saves, audits = repo.Audits.Count }); Assert.Equal(10, first.SessionId);
        if (scenario == "Inspect")
        {
            Assert.False(first.CheckedIn); Assert.Equal("confirmed", repo.Ticket.Status); Assert.Null(repo.Ticket.CheckedInBy); Assert.Equal(0, repo.Saves); Assert.Empty(repo.Audits); return;
        }
        if (scenario == "AlreadyAfterEnd")
        {
            Assert.True(first.CheckedIn); Assert.Equal(99, first.CheckedInBy); Assert.Equal(0, repo.Saves); Assert.Empty(repo.Audits); return;
        }
        if (scenario == "Repeat") { await service.ExecuteAsync(code, 99, false, true, 10); Record(new { first, repo.Ticket.CheckedInBy, repo.Saves, audits = repo.Audits.Count }); }
        Assert.True(first.CheckedIn); Assert.Equal(7, repo.Ticket.CheckedInBy); Assert.Equal("checkedin", repo.Ticket.Status);
        Assert.Equal(1, repo.Saves); var audit = Assert.Single(repo.Audits); Assert.Equal("ticket_checked_in", audit.Action); Assert.Equal(1, audit.EntityId); Assert.Equal(7, audit.ActorId);
        if (scenario == "MaxCode") Assert.Equal(repo.Ticket.TicketCode, repo.LastCode);
    }

    private async Task Pricing(string scenario)
    {
        var repo = new PolicyFake(); var service = new OwnerPolicyService(repo, new FixedClock()); var request = ValidPolicy;
        if (scenario.StartsWith("Submit"))
        {
            if (scenario == "SubmitInvalid") request = request with { VenueId = 0 };
            if (scenario == "SubmitClock") request = request with { EffectiveFrom = Now.AddTicks(-1) };
            using var cancellation = new CancellationTokenSource(); var result = await service.SubmitAsync(request, 7, cancellation.Token);
            Record(new { outcome = result.Outcome.ToString(), repo.Calls, repo.Actor, sameRequest = ReferenceEquals(request, repo.Request), sameToken = cancellation.Token == repo.Token });
            if (scenario == "SubmitValid") { Assert.Same(repo.Result, result); Assert.Same(request, repo.Request); Assert.Equal(7, repo.Actor); Assert.Equal(cancellation.Token, repo.Token); Assert.Equal(1, repo.Calls); }
            else { Assert.Equal(OperationOutcome.Invalid, result.Outcome); Assert.Equal(0, repo.Calls); }
            return;
        }
        if (scenario.StartsWith("Decision"))
        {
            var reason = scenario == "DecisionBlank" ? " " : scenario == "DecisionMax" ? new string('x', 1000) : scenario == "DecisionOver" ? new string('x', 1001) : "Reviewed evidence";
            var decision = new DecidePolicyRequest(true, reason); using var cancellation = new CancellationTokenSource();
            var result = await service.DecideAsync(11, decision, 7, cancellation.Token);
            Record(new { outcome = result.Outcome.ToString(), repo.Calls, repo.Actor, repo.Id, sameDecision = ReferenceEquals(decision, repo.Decision), sameToken = cancellation.Token == repo.Token });
            if (scenario is "DecisionBlank" or "DecisionOver") { Assert.Equal(OperationOutcome.Invalid, result.Outcome); Assert.Equal(0, repo.Calls); }
            else { Assert.Same(repo.Result, result); Assert.Same(decision, repo.Decision); Assert.Equal(11, repo.Id); Assert.Equal(7, repo.Actor); Assert.Equal(cancellation.Token, repo.Token); Assert.Equal(1, repo.Calls); }
            return;
        }
        bool invalid = false;
        switch (scenario)
        {
            case "PriceZero": request = request with { PriceVnd = 0 }; break;
            case "PriceMax": request = request with { PriceVnd = 100000000 }; break;
            case "PriceAboveMax": request = request with { PriceVnd = 100000001 }; invalid = true; break;
            case "PriceNegative": request = request with { PriceVnd = -1 }; invalid = true; break;
            case "MissingTarget": request = request with { Kind = "product", TargetId = null }; invalid = true; break;
            case "InvalidKind": request = request with { Kind = "unsupported" }; invalid = true; break;
            case "TextValid": request = request with { Kind = "policy", TargetId = null, PriceVnd = null }; break;
            case "TextPrice": request = request with { Kind = "policy" }; invalid = true; break;
            case "CodeInvalid": request = request with { Code = "CODE WITH SPACES" }; invalid = true; break;
            case "CodeMax": request = request with { Code = new string('A', 100) }; break;
            case "CodeOver": request = request with { Code = new string('A', 101) }; invalid = true; break;
            case "EffectiveNow": request = request with { EffectiveFrom = Now }; break;
            case "EffectivePast": request = request with { EffectiveFrom = Now.AddTicks(-1) }; invalid = true; break;
            case "EmptyInterval": request = request with { EffectiveTo = request.EffectiveFrom }; invalid = true; break;
            case "ReasonMax": request = request with { Reason = new string('x', 1000) }; break;
            case "ReasonOver": request = request with { Reason = new string('x', 1001) }; invalid = true; break;
            case "VenueZero": request = request with { VenueId = 0 }; invalid = true; break;
        }
        var error = OwnerPolicyService.Validate(request, Now); Record(new { validationError = error }); if (invalid) Assert.False(string.IsNullOrWhiteSpace(error)); else Assert.Null(error);
    }

    private async Task Access(string scenario)
    {
        var repo = new OperationsFake(); var service = new OperationsService(repo);
        if (scenario.StartsWith("AccessDecision"))
        {
            var reason = scenario == "AccessDecisionEmpty" ? " " : scenario == "AccessDecisionMax" ? new string('x', 2000) : scenario == "AccessDecisionOver" ? new string('x', 2001) : "Reviewed evidence";
            var decision = new ApprovalDecision(true, reason); using var cancellation = new CancellationTokenSource(); var result = await service.DecideAsync(7, "Owner", 11, decision, cancellation.Token);
            Record(new { outcome = result.Outcome.ToString(), repo.Calls, repo.Actor, repo.Id, repo.Role, sameDecision = ReferenceEquals(decision, repo.Decision) });
            if (scenario is "AccessDecisionEmpty" or "AccessDecisionOver") { Assert.Equal(OperationOutcome.Invalid, result.Outcome); Assert.Equal(0, repo.Calls); }
            else { Assert.Same(repo.Result, result); Assert.Same(decision, repo.Decision); Assert.Equal(11, repo.Id); Assert.Equal(7, repo.Actor); Assert.Equal("Owner", repo.Role); Assert.Equal(cancellation.Token, repo.Token); Assert.Equal(1, repo.Calls); }
            return;
        }
        var request = ValidAccess; bool proposal = true, invalid = false;
        switch (scenario)
        {
            case "ProposeGrant": break;
            case "ProposeRevoke": request = request with { Role = "Staff", Action = "revoke" }; break;
            case "ProposeHandover": request = request with { Role = "SystemAdmin", VenueId = null, Action = "handover", OutgoingUserId = 9 }; break;
            case "TargetZero": request = request with { TargetUserId = 0 }; invalid = true; break;
            case "ReasonEmpty": request = request with { Reason = " " }; invalid = true; break;
            case "AccessReasonMax": request = request with { Reason = new string('x', 2000) }; break;
            case "AccessReasonOver": request = request with { Reason = new string('x', 2001) }; invalid = true; break;
            case "OwnerRole": request = request with { Role = "Owner" }; invalid = true; break;
            case "InvalidAction": request = request with { Action = "unsupported" }; invalid = true; break;
            case "NoOutgoing": request = request with { Role = "SystemAdmin", Action = "handover" }; invalid = true; break;
            case "SameOutgoing": request = request with { Role = "SystemAdmin", Action = "handover", OutgoingUserId = 8 }; invalid = true; break;
            case "BusinessHandover": request = request with { Action = "handover", OutgoingUserId = 9 }; invalid = true; break;
            default: proposal = false; break;
        }
        if (proposal)
        {
            using var cancellation = new CancellationTokenSource(); var result = await service.ProposeAsync(7, "SystemAdmin", request, cancellation.Token);
            Record(new { outcome = result.Outcome.ToString(), repo.Calls, repo.Actor, repo.Role, sameProposal = ReferenceEquals(request, repo.Proposal) });
            if (invalid) { Assert.Equal(OperationOutcome.Invalid, result.Outcome); Assert.Equal(0, repo.Calls); }
            else { Assert.Same(repo.Result, result); Assert.Same(request, repo.Proposal); Assert.Equal(7, repo.Actor); Assert.Equal("SystemAdmin", repo.Role); Assert.Equal(cancellation.Token, repo.Token); Assert.Equal(1, repo.Calls); }
            return;
        }
        (bool Actual, bool Expected) resultRule = scenario switch
        {
            "OwnerGlobal" => (AccessApprovalRules.CanApprove("Owner", "Manager", null, 2), true),
            "ManagerStaff" => (AccessApprovalRules.CanApprove("Manager", "Staff", 1, 1), true),
            "ManagerReferee" => (AccessApprovalRules.CanApprove("Manager", "Referee", 1, 1), true),
            "ManagerForeign" => (AccessApprovalRules.CanApprove("Manager", "Staff", 1, 2), false),
            "ManagerManager" => (AccessApprovalRules.CanApprove("Manager", "Manager", 1, 1), false),
            "AdminApprove" => (AccessApprovalRules.CanApprove("SystemAdmin", "Staff", 1, 1), false),
            "Independent" => (AccessApprovalRules.IsIndependentApprover(false, false), true),
            "SelfRequester" => (AccessApprovalRules.IsIndependentApprover(true, false), false),
            "SelfTarget" => (AccessApprovalRules.IsIndependentApprover(false, true), false),
            "DecidePending" => (AccessApprovalRules.CanDecide("pending", true), true),
            "WithdrawApproved" => (AccessApprovalRules.CanDecide("approved", false), true),
            "RepeatApprove" => (AccessApprovalRules.CanDecide("approved", true), false),
            "DecideExecuted" => (AccessApprovalRules.CanDecide("executed", false), false),
            "ExecuteApproved" => (AccessApprovalRules.CanExecute("approved", true, "grant"), true),
            "ExecuteVerified" => (AccessApprovalRules.CanExecute("verified", true, "handover"), true),
            "ExecuteProvisioned" => (AccessApprovalRules.CanExecute("provisioned", true, "handover"), false),
            "ExecutePending" => (AccessApprovalRules.CanExecute("pending", true, "grant"), false),
            "ExecuteNoApprover" => (AccessApprovalRules.CanExecute("approved", false, "grant"), false),
            "ExecuteUnverifiedGrant" => (AccessApprovalRules.CanExecute("verified", true, "grant"), false),
            "SnapshotSame" => (AccessApprovalRules.MatchesSnapshot(1, 2L, "Active", 1, 2, "Active"), true),
            "SnapshotRole" => (AccessApprovalRules.MatchesSnapshot(2, 2L, "Active", 1, 2, "Active"), false),
            "SnapshotVenue" => (AccessApprovalRules.MatchesSnapshot(1, 3L, "Active", 1, 2, "Active"), false),
            "SnapshotStatus" => (AccessApprovalRules.MatchesSnapshot(1, 2L, "Inactive", 1, 2, "Active"), false),
            "SnapshotGlobal" => (AccessApprovalRules.MatchesSnapshot(1, null, "Active", 1, null, "Active"), true),
            "VerifyRecipient" => (AccessApprovalRules.CanVerifyRecipient("handover", 8, 8), true),
            "VerifyOther" => (AccessApprovalRules.CanVerifyRecipient("handover", 8, 9), false),
            "VerifyGrant" => (AccessApprovalRules.CanVerifyRecipient("grant", 8, 8), false),
            "VerifyProvisioned" => (AccessApprovalRules.CanStartVerification("provisioned"), true),
            "VerifyBeforeProvision" => (AccessApprovalRules.CanStartVerification("approved"), false),
            "VerifyAlready" => (AccessApprovalRules.CanStartVerification("verified"), false),
            "LastAdmin" => (AccessApprovalRules.CanRevokeAdministrator(0), false),
            "OneOtherAdmin" => (AccessApprovalRules.CanRevokeAdministrator(1), true),
            "ManyAdmins" => (AccessApprovalRules.CanRevokeAdministrator(2), true),
            _ => throw new InvalidOperationException("Unknown scenario: " + scenario)
        };
        Record(new { allowed = resultRule.Actual }); Assert.Equal(resultRule.Expected, resultRule.Actual);
    }

    private sealed class FixedClock : TimeProvider { public override DateTimeOffset GetUtcNow() => Now; }

    private sealed class PaymentFake : IPaymentRepository
    {
        public Ticket Ticket = new() { Id = 1, OrderId = 2, SessionId = 10, TicketCode = "QR-1", Status = "confirmed" };
        public SocialBookingOrder Order = new() { Id = 2, Status = "paid" };
        public CheckInContext? Context = new(1, 2, Today, new TimeOnly(13, 0), "Open", true, "Player", "Badminton", "Court", new TimeOnly(11, 0), 10);
        public long? FoundOrder = 2;
        public List<AuditLog> Audits = [];
        public int Saves, Lookups, RosterCalls;
        public long LastActor, LastSession;
        public string? LastCode;
        public IReadOnlyList<AssignedSessionSummary> Sessions = [];
        public IReadOnlyList<CheckInRosterEntry>? Roster = [new(1, 8, "Player", "B3", false, false)];
        public PaymentFake() { Order.Tickets.Add(Ticket); }
        public Task<long?> FindOrderForTicketCodeAsync(string code) { Lookups++; LastCode = code; return Task.FromResult(FoundOrder); }
        public Task<T> InTransactionAsync<T>(long? id, string? key, Func<SocialBookingOrder?, Task<T>> action) => action(Order);
        public Task<CheckInContext?> GetCheckInContextAsync(string code, long actor) => Task.FromResult(Context);
        public Task<IReadOnlyList<AssignedSessionSummary>> GetAssignedSessionsAsync(long actor) { LastActor = actor; return Task.FromResult(Sessions); }
        public Task<IReadOnlyList<CheckInRosterEntry>?> GetSessionRosterAsync(long session, long actor) { RosterCalls++; LastActor = actor; LastSession = session; return Task.FromResult(Roster); }
        public void AddAudit(AuditLog audit) => Audits.Add(audit);
        public Task SaveAsync() { Saves++; return Task.CompletedTask; }
        public Task<OrderSummary?> GetOrderAsync(long id, long payer) => throw new NotSupportedException();
        public Task<IReadOnlyList<TicketSummary>> GetTicketsAsync(long user) => throw new NotSupportedException();
        public Task<IReadOnlyList<ReviewSummary>> GetReviewsAsync() => throw new NotSupportedException();
        public Task<long?> FindOrderForPaymentAsync(long id) => throw new NotSupportedException();
        public Task<bool> EventExistsAsync(string id) => throw new NotSupportedException();
        public void AddPayment(Payment payment) => throw new NotSupportedException();
        public void AddEvent(BankTransaction bankEvent) => throw new NotSupportedException();
        public Task<TicketCancelContext?> GetTicketCancelContextAsync(long id) => throw new NotSupportedException();
        public void AddRefund(Refund refund) => throw new NotSupportedException();
        public Task<bool> HasPendingChangeAsync(long id) => throw new NotSupportedException();
        public Task<IReadOnlyList<TicketFundingSummary>> GetFundingAsync(long id) => throw new NotSupportedException();
    }
    private sealed class PolicyFake : IOwnerPolicyRepository
    {
        public OperationResult Result = OperationResult.Completed();
        public int Calls; public long Actor, Id; public CancellationToken Token;
        public SubmitPolicyRequest? Request; public DecidePolicyRequest? Decision;
        public Task<OperationResult> SubmitAsync(SubmitPolicyRequest request, long actor, CancellationToken ct) { Calls++; Request = request; Actor = actor; Token = ct; return Task.FromResult(Result); }
        public Task<OperationResult> DecideAsync(long id, DecidePolicyRequest request, long actor, CancellationToken ct) { Calls++; Id = id; Decision = request; Actor = actor; Token = ct; return Task.FromResult(Result); }
        public Task<object> OptionsAsync(CancellationToken ct) => throw new NotSupportedException();
        public Task<IReadOnlyList<PolicyVersion>> HistoryAsync(string? code, long? venue, CancellationToken ct) => throw new NotSupportedException();
    }
    private sealed class OperationsFake : IOperationsRepository
    {
        public OperationResult Result = OperationResult.Completed();
        public int Calls; public long Actor, Id; public string? Role; public CancellationToken Token;
        public AccessProposal? Proposal; public ApprovalDecision? Decision;
        public Task<OperationResult> ProposeAsync(long actor, string role, AccessProposal request, CancellationToken ct) { Calls++; Actor = actor; Role = role; Proposal = request; Token = ct; return Task.FromResult(Result); }
        public Task<OperationResult> DecideAsync(long actor, string role, long id, ApprovalDecision request, CancellationToken ct) { Calls++; Actor = actor; Role = role; Id = id; Decision = request; Token = ct; return Task.FromResult(Result); }
        public Task<object> SetupAsync(CancellationToken ct) => throw new NotSupportedException();
        public Task<OperationResult> SaveVenueAsync(long actor, long? id, VenueEdit request, CancellationToken ct) => throw new NotSupportedException();
        public Task<OperationResult> SaveCourtAsync(long actor, long? id, CourtEdit request, CancellationToken ct) => throw new NotSupportedException();
        public Task<OperationResult> PersonnelAsync(long actor, long id, PersonnelEdit request, CancellationToken ct) => throw new NotSupportedException();
        public Task<object> AccessAsync(long actor, string role, CancellationToken ct) => throw new NotSupportedException();
        public Task<OperationResult> ExecuteAsync(long actor, long id, CancellationToken ct) => throw new NotSupportedException();
        public Task<OperationResult> VerifyAsync(long actor, long id, CancellationToken ct) => throw new NotSupportedException();
        public Task<object> OverviewAsync(long actor, CancellationToken ct) => throw new NotSupportedException();
        public Task<OperationResult> FeedbackAsync(long actor, TrialFeedback request, CancellationToken ct) => throw new NotSupportedException();
    }
}
