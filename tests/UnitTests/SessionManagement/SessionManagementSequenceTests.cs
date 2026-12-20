using System.Text.Json;
using be_da.Application.DTOs;
using be_da.Application.Interfaces.Repositories;
using be_da.Application.Services;
using Xunit;
using Xunit.Abstractions;

namespace TKSC.Api.Tests.UnitTests.SessionManagement;

public sealed class SessionManagementSequenceTests(ITestOutputHelper output)
{
    public static IEnumerable<object[]> Cases() =>
        Enumerable.Range(1, 28).Select(number => new object[] { $"UTC{number:000}", number });

    [Theory]
    [MemberData(nameof(Cases))]
    public async Task Sequence31(string caseId, int number)
    {
        var repository = new RecordingRepository();
        var service = new SessionManagementService(repository);
        var ct = new CancellationTokenSource().Token;
        var today = DateOnly.FromDateTime(DateTime.UtcNow.AddHours(7));
        var request = new SaveManagedSessionRequest(1, 2, 3, today.AddDays(1), "B2-B3", 6, 80000);
        long venue = 1, actor = 3;
        long? id = null;
        long[]? referees = [11];
        long[]? staff = [21];
        bool open = true;
        string method = "Save";
        string? expectedCode = null;
        var expectedOutcome = OperationOutcome.Success;
        bool delegates = true;

        switch (number)
        {
            case 2: id = 101; request = request with { Capacity = 8, PriceVnd = 90000, Band = "B3" }; break;
            case 3: request = request with { SportId = 2, CourtId = 1, TimeSlotId = 2, Capacity = 4, PriceVnd = 70000, Band = "B1-B2" }; break;
            case 4: request = request with { Band = "  B1-B2  " }; break;
            case 5: request = request with { Capacity = 1, Band = null }; break;
            case 6: request = request with { Capacity = 8, Band = null }; break;
            case 7: request = request with { SessionDate = today.AddDays(-1), Band = null }; expectedCode = "SESSION_IN_PAST"; break;
            case 8: venue = 0; expectedCode = "INVALID_SESSION"; break;
            case 9: request = request with { CourtId = 0 }; expectedCode = "INVALID_SESSION"; break;
            case 10: request = request with { Capacity = 0 }; expectedCode = "INVALID_SESSION"; break;
            case 11: request = request with { PriceVnd = -50000 }; expectedCode = "INVALID_SESSION"; break;
            case 12: referees = [11, 12]; break;
            case 14: staff = [22]; break;
            case 15: referees = [12, 13]; staff = [21, 22]; break;
            case 17: open = false; break;
            case 19: request = request with { Capacity = 9 }; expectedCode = "INVALID_SESSION"; break;
            case 20: referees = [11, 11]; expectedCode = "INVALID_ASSIGNMENTS"; break;
            case 21: staff = [0]; expectedCode = "INVALID_ASSIGNMENTS"; break;
            case 22: referees = null; staff = null; break;
            case 23: expectedCode = "COURT_CONFLICT"; break;
            case 24: id = 101; expectedCode = "SESSION_HAS_TICKETS"; break;
            case 25: expectedCode = "PERSONNEL_CONFLICT"; break;
            case 26: expectedCode = "REFEREE_REQUIRED"; break;
            case 27: expectedCode = "RESOURCE_CONFLICT"; break;
            case 28: id = 0; expectedCode = "INVALID_SESSION"; break;
        }

        SessionAssignmentsRequest? assignments = null;
        if (number is >= 12 and <= 15 or 20 or 21 or 22 or 25)
        {
            method = "SetAssignments";
            id = number == 15 ? 102 : 101;
            assignments = new(referees, staff);
        }
        else if (number is 16 or 17 or 26 or 27 or 28)
        {
            method = "SetStatus";
            id ??= 101;
        }

        if (expectedCode is not null)
        {
            delegates = number is >= 23 and <= 27;
            expectedOutcome = number is 23 or 24 or 25 or 27 ? OperationOutcome.Conflict : OperationOutcome.Invalid;
        }

        if (number == 18)
        {
            var options = await service.GetOptionsAsync(venue, ct);
            output.WriteLine($"{caseId} | Sequence 3.1-A | GetOptionsAsync\nInput: venueId={venue}\nExpected: same options; one repository call\nActual: {JsonSerializer.Serialize(new { repository.Calls, sameOptions = ReferenceEquals(options, repository.Options), repository.Venue })}");
            Assert.Same(repository.Options, options);
            Assert.Equal(1, repository.Calls);
            Assert.Equal(venue, repository.Venue);
            Assert.Equal(ct, repository.Token);
            return;
        }

        var status = method == "Save" ? "draft" : open ? "open" : "closed";
        repository.Result = expectedCode is not null
            ? new OperationResult(expectedOutcome, new { code = expectedCode })
            : OperationResult.Success(method == "SetAssignments" ? null : new { Id = id ?? (number == 3 ? 102 : 101), Status = status, request.SportId, request.Capacity, Band = (string?)null });

        var result = method switch
        {
            "Save" => await service.SaveAsync(venue, actor, id, request, ct),
            "SetAssignments" => await service.SetAssignmentsAsync(venue, actor, id!.Value, assignments!, ct),
            _ => await service.SetStatusAsync(venue, actor, id!.Value, open, ct)
        };
        var payload = JsonSerializer.SerializeToElement(result.Value);
        var actualCode = payload.ValueKind == JsonValueKind.Object && payload.TryGetProperty("code", out var code) ? code.GetString() : null;
        var input = method switch
        {
            "Save" => JsonSerializer.Serialize(request),
            "SetAssignments" => JsonSerializer.Serialize(assignments),
            _ => $"open={open}"
        };
        output.WriteLine($"{caseId} | Sequence 3.1 | {method}Async\nInput: venue={venue}; actor={actor}; session={id}; {input}\nExpected: {expectedOutcome} {expectedCode}; repository calls={(delegates ? 1 : 0)}\nActual: {result.Outcome} {payload}; repository calls={repository.Calls}");
        Assert.Equal(expectedOutcome, result.Outcome);
        Assert.Equal(expectedCode, actualCode);
        Assert.Equal(delegates ? 1 : 0, repository.Calls);
        if (!delegates) return;

        Assert.Same(repository.Result, result);
        Assert.Equal((venue, actor, id, ct), (repository.Venue, repository.Actor, repository.Id, repository.Token));
        if (method == "Save") Assert.Equal(request with { Band = null }, repository.Saved);
        if (method == "SetAssignments")
        {
            Assert.Equal(referees ?? [], repository.Assigned!.RefereeIds);
            Assert.Equal(staff ?? [], repository.Assigned.StaffIds);
        }
        if (method == "SetStatus") Assert.Equal(open, repository.Open);
    }

    private sealed class RecordingRepository : ISessionManagementRepository
    {
        public SessionManagementOptions Options { get; } = new([], [], [], []);
        public OperationResult Result { get; set; } = OperationResult.Success(null);
        public int Calls { get; private set; }
        public long Venue { get; private set; }
        public long Actor { get; private set; }
        public long? Id { get; private set; }
        public CancellationToken Token { get; private set; }
        public SaveManagedSessionRequest? Saved { get; private set; }
        public SessionAssignmentsRequest? Assigned { get; private set; }
        public bool Open { get; private set; }

        public Task<SessionManagementOptions> GetOptionsAsync(long venueId, CancellationToken ct)
        {
            Record(venueId, 0, null, ct);
            return Task.FromResult(Options);
        }

        public Task<IReadOnlyList<ManagedSession>> GetSessionsAsync(long venueId, CancellationToken ct) =>
            throw new NotSupportedException();

        public Task<OperationResult> SaveAsync(long venueId, long actorId, long? sessionId, SaveManagedSessionRequest request, CancellationToken ct)
        {
            Saved = request;
            return Record(venueId, actorId, sessionId, ct);
        }

        public Task<OperationResult> SetAssignmentsAsync(long venueId, long actorId, long sessionId, SessionAssignmentsRequest request, CancellationToken ct)
        {
            Assigned = request;
            return Record(venueId, actorId, sessionId, ct);
        }

        public Task<OperationResult> SetStatusAsync(long venueId, long actorId, long sessionId, bool open, CancellationToken ct)
        {
            Open = open;
            return Record(venueId, actorId, sessionId, ct);
        }

        private Task<OperationResult> Record(long venue, long actor, long? id, CancellationToken ct)
        {
            Calls++;
            (Venue, Actor, Id, Token) = (venue, actor, id, ct);
            return Task.FromResult(Result);
        }
    }
}
