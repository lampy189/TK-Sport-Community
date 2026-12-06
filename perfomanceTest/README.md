# Performance tests — revised RP3

Use the updated `Report3.docx`, Section IV.2.2, as the source of the eight
performance criteria. It supersedes the older NFR-P01/P02 descriptions and
arbitrary targets previously recorded for this folder.

| Requirement | Acceptance target |
| --- | --- |
| PER-01 | Main content for session lists/details, personal tickets and operational rosters within 2 seconds. |
| PER-02 | Routine profile, registration and attendance submissions return success, validation failure or pending within 2 seconds; provider time is excluded. |
| PER-03 | First-page session, ticket, goods-order and stock searches/filters within 2 seconds. |
| PER-04 | 100 concurrently active users, representative browsing/registration/operations mix; unexpected server errors below 1%. |
| PER-05 | At least 95% of valid, matched PayOS notifications persist payment and ticket/order state within 5 seconds; provider delivery delay is excluded. |
| PER-06 | Operational list requests return at most 100 records except authorized exports. |
| PER-07 | Contention tests produce zero capacity overbooking, duplicate stock allocation, duplicate tickets, payment postings or stock movements. |
| PER-08 | Assistant processing indicator within 1 second; response or explicit timeout/unavailable result within 30 seconds without blocking unrelated work. |

## Local API load run

The current run targets the Development HTTPS backend on `localhost:7207` and
the configured local `Sep490` database. It uses 100 virtual users for 30 minutes
with a 5-second think time and a mix of session browsing/filtering/details,
player ticket and goods-order lists, staff goods/stock lists, referee rosters,
manager overview, and a registration validation request against an existing
test player's session. Four Development test personas are reused by the virtual
users; this is not 100 distinct accounts or a production-network measurement.

Email, Firebase push, Zalo and the goods-hold expiry worker are disabled only
for the test process. The SessionReminderWorker remains enabled as explicitly
approved. No real payment/webhook or assistant provider requests are made.
The registration request is expected to return a validation response; this
does not verify successful registration, attendance writes, stock contention,
or payment integrity.

The API load run does not measure rendered browser-page content. Report API
latencies separately from full-page loading, and do not mark a PER requirement
as passed unless every applicable target and workload condition was verified.

## Results — updated RP3 run

The 100-VU run lasted 1,814 seconds and recorded 23,708 requests. Only 89.65%
of eligible responses completed within 2 seconds. There were 306 request
failures (1.291%): 300 network/timeouts and 6 HTTP 5xx responses. Backend logs
reported SQL connection-pool exhaustion.

| Route/scenario | p95 | Within 2 seconds |
| --- | ---: | ---: |
| Session list | 24,710 ms | 84.93% |
| Session filter | 24,601 ms | 86.66% |
| Session detail | 209 ms | 99.62% |
| Player tickets | 30,003 ms | 89.54% |
| Staff stock search | 29,664 ms | 88.21% |
| Referee roster | 25,031 ms | 84.82% |
| Registration validation | 363 ms | 99.74% of expected responses |

PER-01, PER-03 and PER-04 failed their measured targets. PER-02 is not marked
passed: only registration validation was exercised (1,140 expected HTTP 400
responses and one HTTP 500), not profile updates, successful registration or
attendance recording. PER-05, PER-07 and PER-08 were not run. Sampled PER-06
operational lists were within 100 records, but coverage was incomplete, so it
is also marked not run. The separate supplemental legacy NFR-P02 mock-browser
check passed 1/1; it is not evidence for PER-05.

No successful registration, checkout or stock mutation was attempted. The
player ticket count remained 2 after the run, and the reminder notification
count was 0. See the workbook for case-level observations and limitations.

## Supplemental browser checks

Run from `fe_da`:

```powershell
.\node_modules\.bin\playwright.cmd test --config tests\pagination\playwright.config.js
.\node_modules\.bin\playwright.cmd test --config tests\payments\playwright.config.js --grep "NFR-P02"
```

The pagination test covers client-side fixture paging only; it does not prove
API pagination. The NFR-P02 scenario uses a delayed mock API to verify pending
payment visibility after reload without another payment/order request. It is
supplemental and does not satisfy PER-05's PayOS webhook persistence target.

Record measured results, untested scope and environment limitations in
`Report-5.4_System Test_NFRs-RP3.xlsx`.
