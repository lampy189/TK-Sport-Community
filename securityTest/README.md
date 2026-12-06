# Security test — updated RP3

Source: the user-supplied updated `Report3.docx`, Section 2.3, SEC-01 through
SEC-13. This replaces the earlier narrow NFR-S01/S02-only image and HTTPS plan.
The detailed cases and evidence are in
[Security_Test_Report_20261206.xlsx](./Security_Test_Report_20261206.xlsx).

## Execution and result

On 2026-12-06, a targeted .NET 8 / xUnit security-related suite ran with
`WebApplicationFactory`, test accounts, fake repositories/providers and
EF InMemory. Result: **395 passed, 0 failed, 1 skipped**. The skipped case is a
SQL-backed read-only check. No backend was started, no test wrote to `Sep490`,
and no real payment, webhook or assistant provider was called.

The workbook records **12 passed scenarios, 1 failed criterion and 7 not-run
scenarios**. A passed row proves only the stated test case; it is not blanket
certification of every endpoint covered by its broader RP3 requirement.

## Finding requiring attention

**SEC-05 — Fail:** tracked
[appsettings.Development.json](../be_da/appsettings.Development.json) contains
populated credential-like provider settings and a connection-string setting.
Their values are intentionally excluded from this report, and their active
validity was not checked. Treat them as potentially exposed: verify ownership
and validity, rotate/revoke any live credentials, and use ignored local
secrets/environment configuration instead of committing them. No configuration
was changed during this test.

## Not-run limits

No staging/production HTTPS origin was available. Session-expiry timing and
application-log redaction were not checked. Upload validation and browser-based
stored/reflected XSS, exhaustive SQL-injection coverage, real PayOS signature
verification and database replay/concurrency, audit immutability, prompt
injection against private records, authentication rate-limit thresholds, and
the complete error-response/logging matrix remain unverified. These gaps are
marked `Not Run` in the workbook rather than inferred from unit tests or code
configuration.

All tests used isolated fixtures and synthetic data; do not treat these results
as a production penetration test.
