using TKSC.Application.Interfaces.Repositories;

namespace TKSC.Presentation.BackgroundServices;

public sealed class SessionReminderWorker(IServiceScopeFactory scopes, TimeProvider clock, ILogger<SessionReminderWorker> logger) : BackgroundService
{
    protected override async Task ExecuteAsync(CancellationToken ct)
    {
        using var timer = new PeriodicTimer(TimeSpan.FromMinutes(1), clock);
        do
        {
            try
            {
                using var scope = scopes.CreateScope();
                var repository = scope.ServiceProvider.GetRequiredService<IPaymentRepository>();
                await repository.QueueUpcomingSessionRemindersAsync(clock, ct);
            }
            catch (OperationCanceledException) when (ct.IsCancellationRequested)
            {
                return;
            }
            catch (Exception ex)
            {
                logger.LogWarning(ex, "Could not queue upcoming session reminders. Will retry.");
            }
        } while (await timer.WaitForNextTickAsync(ct));
    }
}
