using System.Net;
using System.Net.Http.Json;
using System.Text.Json;
using be_da.Application.Interfaces.Services;
using be_da.Infrastructure.ExternalServices;
using Microsoft.AspNetCore.TestHost;
using Microsoft.Extensions.DependencyInjection;
using Microsoft.Extensions.DependencyInjection.Extensions;
using Xunit;

namespace TKSC.Api.Tests;
public sealed class MobileAuthTests
{
    private sealed class VerifiedIdentity : IMobileGoogleVerifier
    {
        public string Nonce = "";
        public bool EmailVerified = true;
        public string? Audience;
        public Task<MobileGoogleIdentity> VerifyAsync(string token, string audience)
        {
            Audience = audience;
            return Task.FromResult(new MobileGoogleIdentity("mobile-subject", "mobile@example.test", "Mobile Player", EmailVerified, Nonce));
        }
    }
    private static async Task<HttpResponseMessage> Post(HttpClient client, string path, object body)
    {
        var csrf = await client.GetFromJsonAsync<JsonElement>("/api/auth/csrf");
        using var message = new HttpRequestMessage(HttpMethod.Post, path) { Content = JsonContent.Create(body) };
        message.Headers.Add("X-CSRF-TOKEN", csrf.GetProperty("token").GetString());
        return await client.SendAsync(message);
    }
    [Fact]
    public async Task NativeIdentityCreatesPlayerCookieAndLogoutInvalidatesIt()
    {
        await using var original = new LoginApp();
        var verified = new VerifiedIdentity();
        await using var app = original.WithWebHostBuilder(b => b.ConfigureTestServices(s => { s.RemoveAll<IMobileGoogleVerifier>(); s.AddSingleton<IMobileGoogleVerifier>(verified); }));
        using var client = app.CreateClient(new() { BaseAddress = new Uri("https://localhost"), AllowAutoRedirect = false });
        var challenge = await client.GetFromJsonAsync<JsonElement>("/api/auth/mobile/challenge");
        verified.Nonce = challenge.GetProperty("nonce").GetString()!;
        Assert.Equal(HttpStatusCode.OK, (await Post(client, "/api/auth/mobile/google", new { idToken = "verified-by-test-double" })).StatusCode);
        Assert.Equal("test-client", verified.Audience);
        var me = await client.GetFromJsonAsync<JsonElement>("/api/auth/me");
        Assert.Equal("Player", me.GetProperty("role").GetString());
        Assert.Equal(1, original.Store.Created);
        Assert.Equal(HttpStatusCode.NoContent, (await Post(client, "/api/auth/logout", new { })).StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, (await client.GetAsync("/api/auth/me")).StatusCode);
        Assert.Equal(HttpStatusCode.Unauthorized, (await Post(client, "/api/auth/mobile/google", new { idToken = "replayed" })).StatusCode);
    }
    [Theory]
    [InlineData(false, true)]
    [InlineData(true, false)]
    public async Task RejectsMissingCsrfAndWrongNonce(bool csrf, bool correctNonce)
    {
        await using var original = new LoginApp();
        var verified = new VerifiedIdentity();
        await using var app = original.WithWebHostBuilder(b => b.ConfigureTestServices(s => { s.RemoveAll<IMobileGoogleVerifier>(); s.AddSingleton<IMobileGoogleVerifier>(verified); }));
        using var client = app.CreateClient(new() { BaseAddress = new Uri("https://localhost"), AllowAutoRedirect = false });
        var challenge = await client.GetFromJsonAsync<JsonElement>("/api/auth/mobile/challenge");
        verified.Nonce = correctNonce ? challenge.GetProperty("nonce").GetString()! : new string('A',64);
        var response = csrf ? await Post(client,"/api/auth/mobile/google",new { idToken="test" }) : await client.PostAsJsonAsync("/api/auth/mobile/google",new { idToken="test" });
        Assert.Equal(csrf ? HttpStatusCode.Unauthorized : HttpStatusCode.BadRequest,response.StatusCode);
        Assert.Equal(0,original.Store.Created);
    }
    [Fact]
    public async Task RejectsUnverifiedEmailWithoutCreatingAccount()
    {
        await using var original = new LoginApp();
        var verified = new VerifiedIdentity { EmailVerified = false };
        await using var app = original.WithWebHostBuilder(b => b.ConfigureTestServices(s => { s.RemoveAll<IMobileGoogleVerifier>(); s.AddSingleton<IMobileGoogleVerifier>(verified); }));
        using var client = app.CreateClient(new() { BaseAddress = new Uri("https://localhost"), AllowAutoRedirect = false });
        var challenge = await client.GetFromJsonAsync<JsonElement>("/api/auth/mobile/challenge");
        verified.Nonce = challenge.GetProperty("nonce").GetString()!;
        Assert.Equal(HttpStatusCode.Forbidden,(await Post(client,"/api/auth/mobile/google",new { idToken="test" })).StatusCode);
        Assert.Equal(0,original.Store.Created);
    }
    [Fact]
    public async Task MissingGoogleConfigReturns503()
    {
        await using var app = new LoginApp { Configured = false };
        using var client = app.Client();
        Assert.Equal(HttpStatusCode.ServiceUnavailable,(await client.GetAsync("/api/auth/mobile/challenge")).StatusCode);
    }
    [Fact]
    public async Task RealVerifierRejectsForgedToken()
    {
        await Assert.ThrowsAnyAsync<Exception>(() => new MobileGoogleVerifier().VerifyAsync("forged.not-a-signed-token.value","expected-client"));
    }
}
