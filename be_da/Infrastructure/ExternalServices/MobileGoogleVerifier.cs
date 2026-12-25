using be_da.Application.Interfaces.Services;
using Google.Apis.Auth;
using System.Text.Json;
using Microsoft.AspNetCore.WebUtilities;
namespace be_da.Infrastructure.ExternalServices;
public sealed class MobileGoogleVerifier : IMobileGoogleVerifier
{
    public async Task<MobileGoogleIdentity> VerifyAsync(string token, string audience)
    {
        // Google library verifies signature, issuer, audience and expiry before claims are read.
        var payload = await GoogleJsonWebSignature.ValidateAsync(token,
            new GoogleJsonWebSignature.ValidationSettings { Audience = new[] { audience } });
        using var json = JsonDocument.Parse(WebEncoders.Base64UrlDecode(token.Split('.')[1]));
        var nonce = json.RootElement.TryGetProperty("nonce", out var value) ? value.GetString() ?? "" : "";
        return new(payload.Subject, payload.Email, payload.Name, payload.EmailVerified, nonce);
    }
}
