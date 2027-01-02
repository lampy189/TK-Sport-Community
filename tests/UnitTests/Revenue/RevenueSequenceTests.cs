using System.Text.Json;
using be_da.Application.DTOs;
using be_da.Application.Interfaces.Repositories;
using be_da.Application.Services;
using Xunit;
using Xunit.Abstractions;

namespace TKSC.Api.Tests.UnitTests.Revenue;

public sealed class RevenueSequenceTests(ITestOutputHelper output)
{
    public static IEnumerable<object[]> Cases() =>
        Enumerable.Range(1, 14).Select(n => new object[] { $"UTC{n:000}", n });

    [Theory]
    [MemberData(nameof(Cases))]
    public async Task Sequence52(string id, int n)
    {
        var from = new DateOnly(2026, 11, 16);
        var to = from.AddDays(6);
        var rangeCase = n is <= 6 or 13 or 14;
        long venue = n == 8 ? 2 : n == 9 ? 999 : 1;
        switch (n)
        {
            case 1: from = new(2026, 11, 1); to = new(2026, 11, 30); break;
            case 3:
            case 8: from = to = new(2026, 11, 23); break;
            case 4: from = new(2026, 1, 1); to = new(2026, 12, 31); break;
            case 5: from = new(2025, 1, 1); to = new(2026, 1, 3); break;
            case 6: from = new(2026, 11, 23); to = new(2026, 11, 20); break;
            case 10:
            case 11: to = from.AddDays(2); break;
            case 12: to = from.AddDays(-1); break;
            case 13: to = from.AddDays(365); break;
            case 14: to = from.AddDays(366); break;
        }

        var input = $"from={from:yyyy-MM-dd}; to={to:yyyy-MM-dd}; venueId={venue}";
        if (rangeCase)
        {
            var expected = n is not (5 or 6 or 14);
            var actual = RevenueService.ValidRange(from, to);
            Record(id, "5.2-A | ValidRange", input, expected.ToString(), actual.ToString());
            Assert.Equal(expected, actual);
            return;
        }

        var days = new Dictionary<DateOnly, RevenueDay>
        {
            [from] = new(from, 120000, 30000, 20000),
            [to] = new(to, 50000, 20000, 10000)
        };
        var repository = new RecordingRepository(n == 9 ? null : new RevenueSnapshot(days, 35000));
        var result = await new RevenueService(repository).DailyAsync(from, to, venue, CancellationToken.None);
        var json = JsonSerializer.SerializeToElement(result.Value);
        if (n is 9 or 12)
        {
            var outcome = n == 9 ? OperationOutcome.Missing : OperationOutcome.Invalid;
            var calls = n == 9 ? 1 : 0;
            var message = n == 9 ? "Không tìm thấy Sport Center." : "Chọn khoảng ngày hợp lệ, tối đa 366 ngày.";
            Record(id, "5.2-A | DailyAsync", input, $"{outcome}; calls={calls}; {message}", $"{result.Outcome}; calls={repository.Calls}; {json}");
            Assert.Equal(outcome, result.Outcome);
            Assert.Equal(calls, repository.Calls);
            Assert.Equal(message, json.GetProperty("message").GetString());
            return;
        }

        var entries = json.GetProperty("days");
        var expectedDays = to.DayNumber - from.DayNumber + 1;
        var summary = $"days={entries.GetArrayLength()}; timeZone={json.GetProperty("timeZone")}; venue={repository.Scope}";
        if (n == 10)
        {
            var totals = JsonSerializer.SerializeToElement(result.Value, new JsonSerializerOptions(JsonSerializerDefaults.Web)).GetProperty("totals");
            Record(id, "5.2-B | Aggregate revenue", input + "; social=[120000,50000]; goods=[30000,20000]; refunds=[20000,10000]",
                "social=170000; goods=50000; refunds=30000; net=190000; unposted=35000",
                $"{totals}; unposted={json.GetProperty("unpostedPayments")}");
            Assert.Equal(170000L, totals.GetProperty("social").GetInt64());
            Assert.Equal(50000L, totals.GetProperty("goods").GetInt64());
            Assert.Equal(30000L, totals.GetProperty("refunds").GetInt64());
            Assert.Equal(190000L, totals.GetProperty("net").GetInt64());
            Assert.Equal(35000L, json.GetProperty("unpostedPayments").GetInt64());
        }
        else if (n == 11)
        {
            var missing = entries[1];
            Record(id, "5.2-B | Fill a missing day", input + "; no row on 2026-11-17", "3 days; the middle day contains zeros", $"days={entries.GetArrayLength()}; middle={missing}");
            Assert.Equal("2026-11-17", missing.GetProperty("Date").GetString());
            foreach (var key in new[] { "Social", "Goods", "Refunds", "Net" })
                Assert.Equal(0L, missing.GetProperty(key).GetInt64());
        }
        else
            Record(id, "5.2-B | DailyAsync", input, $"days={expectedDays}; timeZone=Asia/Ho_Chi_Minh; venue={venue}", summary);

        Assert.Equal(OperationOutcome.Success, result.Outcome);
        Assert.Equal(expectedDays, entries.GetArrayLength());
        Assert.Equal("Asia/Ho_Chi_Minh", json.GetProperty("timeZone").GetString());
        Assert.Equal((from, to, (long?)venue), (repository.From, repository.To, repository.Scope));
        Assert.Equal(1, repository.Calls);
    }

    private void Record(string id, string step, string input, string expected, string actual) =>
        output.WriteLine($"{id} | Sequence {step}\nInput: {input}\nExpected: {expected}\nActual: {actual}");

    private sealed class RecordingRepository(RevenueSnapshot? snapshot) : IRevenueRepository
    {
        public int Calls { get; private set; }
        public DateOnly From { get; private set; }
        public DateOnly To { get; private set; }
        public long? Scope { get; private set; }

        public Task<RevenueSnapshot?> ReadAsync(DateOnly from, DateOnly to, long? venueId, CancellationToken ct)
        {
            Calls++;
            (From, To, Scope) = (from, to, venueId);
            return Task.FromResult(snapshot);
        }
    }
}
