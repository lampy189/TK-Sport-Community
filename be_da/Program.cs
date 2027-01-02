using be_da.Domain.Exceptions;
using TKSC.Application.DTOs;
using be_da.Application.Interfaces.External;
using be_da;
using TKSC.Infrastructure;
using TKSC.Application.Interfaces.Services;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.Interfaces.External;
using TKSC.Application.Services;
using TKSC.Presentation.Middlewares;
using System.Security.Claims;
using System.Text.Json;
using System.Threading.RateLimiting;
using Microsoft.AspNetCore.Authentication.Google;
using be_da.Presentation.Authorization;
using be_da.Application.Interfaces.Repositories;
using be_da.Application.Services.Accounts;
using be_da.Infrastructure.ExternalServices;
using be_da.Infrastructure.Persistence.Repositories;

var builder = WebApplication.CreateBuilder(args);
builder.Services.AddScoped<be_da.Application.Interfaces.Repositories.ITechnicalStore, be_da.Infrastructure.Persistence.Repositories.TechnicalStore>();
builder.Services.AddScoped<be_da.Application.Interfaces.Services.ITechnicalSettingsService, be_da.Application.Services.TechnicalSettingsService>();
builder.Configuration.AddJsonFile("appsettings.json", optional: false, reloadOnChange: true)
    .AddJsonFile($"appsettings.{builder.Environment.EnvironmentName}.json", optional: true, reloadOnChange: true);
if (builder.Environment.IsDevelopment()) builder.Configuration.AddUserSecrets<Program>(optional: true);
if (builder.Environment.IsDevelopment())
    builder.Configuration.AddJsonFile("appsettings.Local.json", optional: true, reloadOnChange: true);
builder.Configuration.AddEnvironmentVariables().AddCommandLine(args);
// Trust forwarded scheme/IP only from deployment-configured proxy addresses.
var trustedProxies = builder.Configuration.GetSection("ReverseProxy:KnownProxies").Get<string[]>() ?? [];
if (trustedProxies.Length > 0)
    builder.Services.Configure<Microsoft.AspNetCore.Builder.ForwardedHeadersOptions>(options =>
    {
        options.ForwardedHeaders = Microsoft.AspNetCore.HttpOverrides.ForwardedHeaders.XForwardedFor
            | Microsoft.AspNetCore.HttpOverrides.ForwardedHeaders.XForwardedProto;
        options.KnownNetworks.Clear();
        options.KnownProxies.Clear();
        foreach (var address in trustedProxies) options.KnownProxies.Add(System.Net.IPAddress.Parse(address));
    });
builder.Services.AddControllers();
builder.Services.AddOptions<be_da.Application.DTOs.ZaloOptions>().Bind(builder.Configuration.GetSection("Zalo"))
    .Validate(o => !o.Enabled || (!string.IsNullOrWhiteSpace(o.AppId) && !string.IsNullOrWhiteSpace(o.OaId)
        && !string.IsNullOrWhiteSpace(o.OaSecretKey) && (!string.IsNullOrWhiteSpace(o.AccessToken) || !string.IsNullOrWhiteSpace(o.RefreshToken))),
        "Zalo enabled requires AppId, OaId, OaSecretKey and an access/refresh token.")
    .Validate(o=>!o.Enabled || string.IsNullOrWhiteSpace(o.RefreshToken)
        || (!string.IsNullOrWhiteSpace(o.AppSecret) && Path.IsPathFullyQualified(o.TokenFile)
            && !Path.GetFullPath(o.TokenFile).StartsWith(Path.Combine(builder.Environment.ContentRootPath,"wwwroot"),StringComparison.OrdinalIgnoreCase)),
        "Zalo refresh requires AppSecret and an absolute private TokenFile path outside wwwroot.").ValidateOnStart();
builder.Services.AddDataProtection();
builder.Services.AddSingleton<be_da.Infrastructure.ExternalServices.ZaloTokenProvider>();
builder.Services.AddScoped<be_da.Infrastructure.ExternalServices.ZaloWebhookVerifier>();
builder.Services.AddScoped<be_da.Infrastructure.Persistence.Repositories.SqlZaloStore>();
builder.Services.AddScoped<be_da.Application.DTOs.IZaloBookingProcessor,be_da.Infrastructure.Services.ZaloBookingService>();
builder.Services.AddScoped<be_da.Application.DTOs.IZaloWebhookService,be_da.Infrastructure.Services.ZaloWebhookService>();
builder.Services.AddHttpClient<be_da.Application.DTOs.IZaloIntentInterpreter,be_da.Infrastructure.ExternalServices.OpenAiZaloIntentInterpreter>(c=>c.Timeout=TimeSpan.FromSeconds(45));
builder.Services.AddHttpClient<be_da.Infrastructure.ExternalServices.ZaloOaClient>(c=>c.Timeout=TimeSpan.FromSeconds(20))
    .RedactLoggedHeaders(new[]{"access_token","Authorization"});
builder.Services.AddHttpClient("zalo-token",c=>c.Timeout=TimeSpan.FromSeconds(20)).RedactLoggedHeaders(new[]{"secret_key"});
builder.Services.AddHostedService<be_da.Presentation.BackgroundServices.ZaloBookingWorker>();
builder.Services.AddScoped<be_da.Application.Interfaces.Repositories.IOwnerPolicyRepository, be_da.Infrastructure.Persistence.Repositories.OwnerPolicyRepository>();
builder.Services.AddScoped<be_da.Application.Interfaces.Services.IOwnerPolicyService, be_da.Application.Services.OwnerPolicyService>();
builder.Services.AddScoped<be_da.Application.Interfaces.Services.IBusinessReportService, be_da.Application.Services.BusinessReportService>();
builder.Services.AddScoped<be_da.Application.Interfaces.Repositories.IBusinessReportRepository, be_da.Infrastructure.Persistence.Repositories.BusinessReportRepository>();
builder.Services.AddApplicationServices();
builder.Services.AddOptions<be_da.Application.DTOs.ChatbotOptions>()
    .Bind(builder.Configuration.GetSection("Chatbot"));
builder.Services.AddScoped<be_da.Application.Interfaces.Repositories.IPlayerChatData, be_da.Infrastructure.Persistence.Repositories.SqlPlayerChatData>();
builder.Services.AddScoped<be_da.Application.Services.Chatbot.PlayerChatbot>();
builder.Services.AddHttpClient<be_da.Application.Interfaces.External.IChatIntentInterpreter, be_da.Infrastructure.ExternalServices.OpenAiChatIntentInterpreter>(
    client => client.Timeout = TimeSpan.FromSeconds(20));
builder.Services.AddHttpClient<be_da.Application.Interfaces.External.IChatAnswerGenerator, be_da.Infrastructure.ExternalServices.OpenAiChatAnswerGenerator>(
    client => client.Timeout = TimeSpan.FromSeconds(40));
builder.Services.AddEndpointsApiExplorer();
builder.Services.AddSwaggerGen(options => options.OperationFilter<be_da.Presentation.Swagger.AuthDocumentationFilter>());
builder.Services.AddProblemDetails();
builder.Services.AddExceptionHandler<PaymentExceptionHandler>();
builder.Services.AddInfrastructure(builder.Configuration);
builder.Services.AddScoped<IPaymentService, PaymentService>();
builder.Services.AddScoped<TicketCheckInService>();
builder.Services.AddScoped<TicketAftercareService>();
builder.Services.AddScoped<TicketSupportService>();
builder.Services.AddScoped<SkillAssessmentService>();
builder.Services.AddScoped<SkillReviewService>();
builder.Services.AddScoped<GoodsPaymentService>();
builder.Services.AddScoped<IPaymentRecoveryService,PaymentRecoveryService>();
builder.Services.AddScoped<TKSC.Application.Interfaces.Repositories.IPaymentRecoveryRepository,TKSC.Infrastructure.Persistence.Repositories.PaymentRecoveryRepository>();
builder.Services.AddSingleton(TimeProvider.System);
builder.Services.AddHostedService<TKSC.Presentation.BackgroundServices.TicketEmailWorker>();
builder.Services.AddHostedService<TKSC.Presentation.BackgroundServices.GoodsHoldExpiryWorker>();
builder.Services.AddCors(options =>
{
    options.AddDefaultPolicy(policy =>
    {
        policy.WithOrigins("http://localhost:5173", "https://localhost:5173")
              .AllowAnyHeader()
              .AllowAnyMethod()
              .AllowCredentials();
    });
});
builder.Services.AddScoped<IAccountStore>(services => new SqlAccountStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<ISessionStore>(services => new SqlSessionStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."),
    services.GetRequiredService<IDataAccessContext>(),
    services.GetRequiredService<IConfiguration>().GetSection("CourtRental").Get<be_da.Application.DTOs.RentalLimits>()));
builder.Services.AddScoped<ISkillProfileStore>(services => new SqlSkillProfileStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<IProfileStore>(services => new SqlProfileStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<IFriendshipStore>(services => new SqlFriendshipStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<IFirebaseNotificationService, FirebaseNotificationService>();
builder.Services.AddSingleton<FirebaseClient>();
builder.Services.AddSingleton<IFirebasePushTransport>(s => s.GetRequiredService<FirebaseClient>());
builder.Services.AddScoped<be_da.Application.Interfaces.Services.INotificationDeliveryService, NotificationDeliveryService>();
builder.Services.AddScoped<INotificationDeliveryRepository, TKSC.Infrastructure.Persistence.Repositories.NotificationDeliveryRepository>();
builder.Services.AddScoped<FirebaseNotificationService>();
builder.Services.AddHostedService<TKSC.Presentation.BackgroundServices.TicketPushWorker>();
builder.Services.AddHostedService<TKSC.Presentation.BackgroundServices.SessionReminderWorker>();
builder.Services.AddScoped<IStockStore>(services => new SqlStockStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<be_da.Application.Interfaces.Repositories.IStockCountStore>(services => new be_da.Infrastructure.Persistence.Repositories.SqlStockCountStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<ISessionSupplyStore>(services => new SqlSessionSupplyStore(
    services.GetRequiredService<IConfiguration>().GetConnectionString("Sep490")
    ?? throw new InvalidOperationException("Configure ConnectionStrings:Sep490 using local secrets or environment variables."), services.GetRequiredService<IDataAccessContext>()));
builder.Services.AddScoped<GoogleSignIn>();
builder.Services.AddScoped<be_da.Application.Interfaces.Services.IMobileGoogleVerifier, be_da.Infrastructure.ExternalServices.MobileGoogleVerifier>();
builder.Services.AddSingleton<MobileLoginChallenges>();
builder.Services.AddScoped<AccountCookieEvents>();
builder.Services.AddScoped<CenterSelection>();
var isDevelopment = builder.Environment.IsDevelopment();
builder.Services.AddAntiforgery(options =>
{
    options.HeaderName = "X-CSRF-TOKEN";
    options.Cookie.Name = isDevelopment ? "TKSC.Csrf" : "__Host-TKSC.Csrf";
    options.Cookie.SecurePolicy = isDevelopment ? CookieSecurePolicy.None : CookieSecurePolicy.Always;
    options.Cookie.SameSite = isDevelopment ? SameSiteMode.Lax : SameSiteMode.Strict;
});
builder.Services.AddAuthentication(AccountPrincipal.Scheme)
    .AddCookie(AccountPrincipal.Scheme, options =>
    {
        options.Cookie.Name = isDevelopment ? "TKSC.Session" : "__Host-TKSC.Session";
        options.Cookie.HttpOnly = true;
        options.Cookie.SecurePolicy = isDevelopment ? CookieSecurePolicy.None : CookieSecurePolicy.Always;
        options.Cookie.SameSite = SameSiteMode.Lax;
        options.ExpireTimeSpan = TimeSpan.FromHours(8);
        options.SlidingExpiration = false;
        options.EventsType = typeof(AccountCookieEvents);
    })
    .AddGoogle(GoogleDefaults.AuthenticationScheme, options =>
    {
        options.SignInScheme = AccountPrincipal.Scheme;
        options.UsePkce = true;
        options.SaveTokens = false;
        options.Events.OnRedirectToAuthorizationEndpoint = async context =>
        {
            // Always let the user choose their Google account; never pin a cached school identity.
            var authorizationUrl = Microsoft.AspNetCore.WebUtilities.QueryHelpers.AddQueryString(
                context.RedirectUri, "prompt", "select_account");
            if (context.HttpContext.RequestServices.GetRequiredService<IWebHostEnvironment>().IsDevelopment()
                && context.Request.Headers["X-TKSC-Swagger"] == "1")
                await context.Response.WriteAsJsonAsync(new { authorizationUrl });
            else
                context.Response.Redirect(authorizationUrl);
        };
        options.Events.OnCreatingTicket = async context =>
        {
            var verified = (context.User.TryGetProperty("verified_email", out var value)
                || context.User.TryGetProperty("email_verified", out value)) && value.ValueKind == JsonValueKind.True;
            if (context.Properties.Items.TryGetValue("login_portal", out var requestedPortal))
                context.HttpContext.Items["login_portal"] = requestedPortal;
            var service = context.HttpContext.RequestServices.GetRequiredService<be_da.Application.Interfaces.Services.IGoogleSignIn>();
            var account = await service.ExecuteAsync(context.Principal?.FindFirstValue(ClaimTypes.NameIdentifier),
                context.Principal?.FindFirstValue(ClaimTypes.Email), context.Principal?.FindFirstValue(ClaimTypes.Name),
                verified, context.HttpContext.RequestAborted, context.Properties.Items.TryGetValue("login_portal", out var selectedPortal) ? selectedPortal : null);
            var centers = context.HttpContext.RequestServices.GetRequiredService<CenterSelection>();
            long? requestedCenter = context.Properties.Items.TryGetValue("selected_center", out var centerText)
                && long.TryParse(centerText, out var centerId) ? centerId : null;
            var selectedCenter = await centers.Resolve(account, requestedCenter, context.HttpContext.RequestAborted);
            context.Principal = AccountPrincipal.Create(account, selectedVenueId: selectedCenter);
        };
        options.Events.OnRemoteFailure = async context =>
        {
            context.HandleResponse();
            if (context.HttpContext.Items["login_portal"] is string portal && LoginPortal.IsValid(portal))
            {
                var origin = context.HttpContext.RequestServices.GetRequiredService<IWebHostEnvironment>().IsDevelopment()
                    ? "http://localhost:5173" : "";
                context.Response.Redirect(origin + LoginPortal.Path(portal) + "?loginError=1");
                return;
            }
            context.Response.StatusCode = StatusCodes.Status400BadRequest;
            await context.Response.WriteAsJsonAsync(new { code = "google_sign_in_failed", message = "Sign-in could not be completed. Retry or contact support." });
        };
    });
builder.Services.AddOptions<GoogleOptions>(GoogleDefaults.AuthenticationScheme)
    .Configure<IConfiguration>((options, config) =>
    {
        // Keep the API available for setup; the login endpoint refuses missing credentials.
        var clientId = config["Authentication:Google:ClientId"];
        var clientSecret = config["Authentication:Google:ClientSecret"];
        options.ClientId = string.IsNullOrWhiteSpace(clientId) ? "unconfigured" : clientId;
        options.ClientSecret = string.IsNullOrWhiteSpace(clientSecret) ? "unconfigured" : clientSecret;
    });
builder.Services.AddHttpContextAccessor();
builder.Services.AddScoped<IDataAccessContext, HttpDataAccessContext>();
builder.Services.AddAuthorization();
builder.Services.AddRateLimiter(options =>
{
    options.RejectionStatusCode = StatusCodes.Status429TooManyRequests;
    options.AddPolicy("player-chatbot", context => RateLimitPartition.GetFixedWindowLimiter(
        context.User.FindFirstValue(ClaimTypes.NameIdentifier) ?? context.Connection.RemoteIpAddress?.ToString() ?? "unknown",
        _ => new FixedWindowRateLimiterOptions { PermitLimit = 10, Window = TimeSpan.FromMinutes(1), QueueLimit = 0 }));
    options.AddPolicy("auth", context => RateLimitPartition.GetFixedWindowLimiter(
        context.Connection.RemoteIpAddress?.ToString() ?? "unknown", _ => new FixedWindowRateLimiterOptions
        { PermitLimit = 30, Window = TimeSpan.FromMinutes(1), QueueLimit = 0 }));
});

var app = builder.Build();
if (trustedProxies.Length > 0) app.UseForwardedHeaders();
app.UseExceptionHandler();
if (app.Environment.IsDevelopment())
{
    app.UseSwagger();
    app.UseSwaggerUI(options =>
    {
        options.InjectJavascript("/swagger/tksc-auth.js");
        options.UseRequestInterceptor("function(request) { return window.tkscSwaggerRequest(request); }");
        options.UseResponseInterceptor("function(response) { return window.tkscSwaggerResponse(response); }");
    });
    app.MapGet("/swagger/tksc-auth.js", () => Results.Stream(
        typeof(Program).Assembly.GetManifestResourceStream("be_da.Presentation.Swagger.tksc-auth.js")!,
        "text/javascript; charset=utf-8")).ExcludeFromDescription();
}
app.UseHttpsRedirection();
// The deployment image bundles the React build; local Vite development remains supported.
app.UseDefaultFiles();
app.UseStaticFiles();
app.Use(async (context, next) =>
{
    if (context.Request.Path.StartsWithSegments("/api/auth") || context.Request.Path == "/signin-google")
        context.Response.Headers.CacheControl = "no-store";
    await next(context);
});
app.UseRouting();
app.UseCors();
app.UseAuthentication();
app.UseRateLimiter();
app.UseMiddleware<SportCenterMiddleware>();
app.UseAuthorization();
app.MapControllers();
app.MapFallback(async context =>
{
    var path = context.Request.Path;
    var index = Path.Combine(app.Environment.WebRootPath ?? Path.Combine(app.Environment.ContentRootPath, "wwwroot"), "index.html");
    if (!HttpMethods.IsGet(context.Request.Method) || path.StartsWithSegments("/api")
        || path.StartsWithSegments("/signin-google") || Path.HasExtension(path.Value) || !File.Exists(index))
    {
        context.Response.StatusCode = StatusCodes.Status404NotFound;
        return;
    }
    context.Response.ContentType = "text/html; charset=utf-8";
    context.Response.Headers.CacheControl = "no-cache";
    await context.Response.SendFileAsync(index, context.RequestAborted);
});
app.Run();

public partial class Program { }
