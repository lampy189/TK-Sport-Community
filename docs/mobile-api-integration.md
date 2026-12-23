# Android API integration — 9 Dec 2026

Scope: mobile Player sign-in and existing home tabs, mapped to UC-01/02/49 (Google sign-in), UC-06/07 (sessions/registration), UC-03 (profile), and UC-31 (goods order flow). No schema or database migration.

Added GET /api/auth/mobile/challenge and POST /api/auth/mobile/google. Native Google ID tokens are validated by Google.Apis.Auth using the existing configured web client ID as audience. Validation includes signature, issuer and expiry; the controller additionally checks a short-lived, single-use nonce bound to a challenge cookie and validates existing CSRF before login. Reuses GoogleSignIn/AccountPrincipal/CenterSelection and the existing cookie authentication scheme. Player portal rules are applied server-side. Existing web OAuth routes are unchanged.

Challenges live in a bounded in-memory cache for 5 minutes, so a server restart invalidates pending attempts. Multiple server instances need shared challenge storage or sticky routing before scaling out.

Existing business APIs are consumed by TK-Sport-Mobile; see ../../TK-Sport-Mobile/docs/API-INTEGRATION.md for Android code, run instructions, endpoint mapping, signing fingerprint and remaining external configuration.

Validation:
- dotnet build be_da/be_da.csproj: passed, 0 warnings/errors.
- dotnet test tests/TKSC.Api.Tests: 910 passed, 35 skipped, 0 failed, including 6 mobile auth cases.
- Android debug assemble + lint passed (warnings remain).
- 5 Android instrumented tests passed on Small_Phone emulator, including loading real centers and CSRF rejection of an unknown development account. Cart/checkout tests use fixtures, not real orders.
- Read-only local checks: two centers; sessions endpoint returned records; Google web client configuration present.
- Google interactive login and authenticated real-data home checks await Android OAuth client confirmation and an existing Player test account. Old documented player.hn01@tksc.local is absent from the current DB. No account was created or database modified for these checks.
