namespace be_da.Application.Interfaces.Services;
public sealed record MobileGoogleIdentity(string Subject, string Email, string Name, bool EmailVerified, string Nonce);
public interface IMobileGoogleVerifier
{
    Task<MobileGoogleIdentity> VerifyAsync(string token, string audience);
}
