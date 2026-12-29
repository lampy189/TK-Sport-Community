using TKSC.Application.DTOs;
using be_da.Application.Interfaces.Services;
using System.Security.Claims;
using Microsoft.AspNetCore.Antiforgery;
using Microsoft.AspNetCore.Authorization;
using Microsoft.AspNetCore.Mvc;
using TKSC.Application.Services;

namespace TKSC.Presentation.Controllers;
[ApiController]
[Authorize(Roles = "referee,Referee,manager,Manager")]
[Route("api/v1/referee")]
public class RefereeSessionsController(ITicketCheckInService service, IAntiforgery antiforgery) : ControllerBase
{
    [HttpGet("sessions")]
    public async Task<IActionResult> GetAssignedSessions()
    {
        if (!long.TryParse(User.FindFirstValue(ClaimTypes.NameIdentifier), out var actorId))
            return Unauthorized();
        var sessions = await service.GetAssignedSessionsAsync(actorId);
        return Ok(sessions);
    }

    [HttpGet("sessions/{sessionId:long}/attendees")]
    public async Task<IActionResult> GetAttendees(long sessionId)
    {
        if (!long.TryParse(User.FindFirstValue(ClaimTypes.NameIdentifier), out var actorId))
            return Unauthorized();
        return Ok(await service.GetSessionRosterAsync(sessionId, actorId));
    }

    [Authorize(Roles = "referee,Referee")]
    [HttpPost("sessions/{sessionId:long}/attendees/{ticketId:long}/reminder")]
    public async Task<IActionResult> SendCheckInReminder(long sessionId, long ticketId, CancellationToken ct)
    {
        if (!long.TryParse(User.FindFirstValue(ClaimTypes.NameIdentifier), out var refereeId))
            return Unauthorized();
        try
        {
            await antiforgery.ValidateRequestAsync(HttpContext);
        }
        catch (AntiforgeryValidationException)
        {
            return BadRequest(new { code = "invalid_csrf_token", message = "Phiên bảo mật đã thay đổi. Vui lòng thử lại." });
        }

        await service.SendReminderAsync(sessionId, ticketId, refereeId, ct);
        return NoContent();
    }
}
