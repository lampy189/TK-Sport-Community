using be_da.Application.Interfaces.Services;
using be_da.Application.Services.Accounts;
using be_da.Domain.Exceptions;
using be_da.Presentation.Authorization;
using Google.Apis.Auth;
using Microsoft.AspNetCore.Antiforgery;
using Microsoft.AspNetCore.Authentication;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using Microsoft.AspNetCore.RateLimiting;
namespace be_da.Presentation.Controllers;

// UC-01/02/49: native Google identity -> existing account rules -> existing session cookie.
[ApiController, Route("api/auth/mobile"), EnableRateLimiting("auth")]
public sealed class MobileAuthController(IConfiguration config, IWebHostEnvironment environment,
    IAntiforgery csrf, IMobileGoogleVerifier verifier, IGoogleSignIn google,
    CenterSelection centers, MobileLoginChallenges challenges) : ControllerBase
{
    private string CookieName => environment.IsDevelopment() ? "TKSC.MobileChallenge" : "__Host-TKSC.MobileChallenge";
    [AllowAnonymous, HttpGet("challenge")]
    public IActionResult ChallengeForMobile()
    {
        var audience = config["Authentication:Google:ClientId"];
        if (string.IsNullOrWhiteSpace(audience)) return StatusCode(503, new { code = "google_login_not_configured" });
        var nonce = challenges.Issue();
        Response.Cookies.Append(CookieName, nonce, new CookieOptions {
            HttpOnly = true, Secure = !environment.IsDevelopment(), SameSite = SameSiteMode.Strict,
            Path = "/", MaxAge = TimeSpan.FromMinutes(5), IsEssential = true });
        return Ok(new { clientId = audience, nonce });
    }
    public sealed record LoginRequest(string IdToken, long? VenueId);
    [AllowAnonymous, HttpPost("google"), RequestSizeLimit(16384)]
    public async Task<IActionResult> Login(LoginRequest request, CancellationToken ct)
    {
        try { await csrf.ValidateRequestAsync(HttpContext); }
        catch (AntiforgeryValidationException) { return BadRequest(new { code = "invalid_csrf_token" }); }
        if (User.Identity?.IsAuthenticated == true) return Conflict(new { code = "sign_out_before_switching_account" });
        var audience = config["Authentication:Google:ClientId"];
        if (string.IsNullOrWhiteSpace(audience)) return StatusCode(503, new { code = "google_login_not_configured" });
        if (string.IsNullOrWhiteSpace(request.IdToken) || request.IdToken.Length > 12000)
            return BadRequest(new { code = "invalid_google_identity" });
        try {
            var identity = await verifier.VerifyAsync(request.IdToken, audience);
            if (identity.Nonce.Length != 64 || Request.Cookies[CookieName] != identity.Nonce || !challenges.Consume(identity.Nonce))
                return Unauthorized(new { code = "invalid_login_challenge" });
            Response.Cookies.Delete(CookieName, new CookieOptions { Path = "/", Secure = !environment.IsDevelopment() });
            if (centers.Enabled && (request.VenueId is null or <= 0)) return BadRequest(new { code = "center_required" });
            if (centers.Enabled && !(await centers.Choices(null, ct)).Any(v => v.Id == request.VenueId))
                return BadRequest(new { code = "center_unavailable" });
            var account = await google.ExecuteAsync(identity.Subject, identity.Email, identity.Name, identity.EmailVerified, ct, "player");
            var selected = await centers.Resolve(account, request.VenueId, ct);
            await HttpContext.SignInAsync(AccountPrincipal.Scheme, AccountPrincipal.Create(account, selectedVenueId: selected));
            return Ok(new { id = account.Id, fullName = account.FullName, role = account.Role, selectedVenueId = selected });
        }
        catch (InvalidJwtException) { return Unauthorized(new { code = "invalid_google_identity" }); }
        catch (SignInRejectedException ex) { return StatusCode(403, new { code = ex.Code }); }
        catch (HttpRequestException) { return StatusCode(503, new { code = "google_unavailable" }); }
    }
}
