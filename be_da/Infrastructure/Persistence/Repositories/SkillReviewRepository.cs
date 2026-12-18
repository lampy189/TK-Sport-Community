using TKSC.Application.DTOs;
using TKSC.Domain.Exceptions;
using System.Data;
using System.Text.Json;
using Microsoft.EntityFrameworkCore;
using Microsoft.Data.SqlClient;
using TKSC.Domain.Assessments;
using TKSC.Domain.Entities;
using TKSC.Infrastructure.Persistence.Contexts;
using TKSC.Application.Services;
using TKSC.Application.DTOs.Persistence;
using TKSC.Application.Interfaces.Repositories;

namespace TKSC.Infrastructure.Persistence.Repositories;
public sealed class SkillReviewRepository(Sep490Context db, TimeProvider clock) : ISkillReviewRepository
{
    private DateTimeOffset Now => clock.GetUtcNow();

    private static TKSC.Domain.Exceptions.AssessmentException Error(int status, string message) => new(status, message);
    public async Task<T> Write<T>(Func<Task<T>> action, CancellationToken ct)
    {
        try
        {
            await using var tx = await db.Database.BeginTransactionAsync(IsolationLevel.Serializable, ct);
            await db.Database.ExecuteSqlRawAsync("""
                DECLARE @result int;
                EXEC @result = sys.sp_getapplock @Resource=N'TKSC:skill-assessments', @LockMode='Exclusive',
                    @LockOwner='Transaction', @LockTimeout=10000;
                IF @result < 0 THROW 51000, 'Skill review is busy.', 1;
                """, ct);
            var result = await action();
            await db.SaveChangesAsync(ct);
            await tx.CommitAsync(ct);
            return result;
        }
        catch (SqlException e)when (e.Number is 1205 or 51000)
        {
            throw Error(409, "Dữ liệu đang được cập nhật. Vui lòng tải lại và thử lại.");
        }
    }

    private IQueryable<RatingAppeal> VisibleAppeals(long actor, string role) => db.RatingAppeals.Where(r => role == "manager" || (role == "player" && r.SubmittedBy == actor) || (role == "referee" && r.Assessment != null && r.Assessment.Session!.SessionReferees.Any(s => s.RefereeId == actor)));
    public Task NotifyAssignedRefereesAsync(long sessionId, long? assessorId, long referenceId, string referenceType, string title, CancellationToken ct) =>
        db.Database.ExecuteSqlInterpolatedAsync($"""
            INSERT dbo.notifications(user_id,channel,title,reference_type,reference_id,status)
            SELECT DISTINCT u.id,'web',{title},{referenceType},{referenceId},'unread'
            FROM dbo.session_referees sr
            JOIN dbo.sessions s ON s.id=sr.session_id
            JOIN dbo.courts c ON c.id=s.court_id
            JOIN dbo.users u ON u.id=sr.referee_id AND u.venue_id=c.venue_id
            JOIN dbo.roles r ON r.id=u.role_id
            WHERE sr.session_id={sessionId} AND (u.id={assessorId} OR {assessorId} IS NULL)
              AND r.code='Referee' AND u.deleted_at IS NULL AND LOWER(u.status)='active';
            """, ct);

    public void AddAuditLogs(AuditLog value) => db.AuditLogs.Add(value);
    public Task<List<string?>> EventsAuditLogsListAsync(string type, long id, bool internalNotes, CancellationToken ct) => db.AuditLogs.Where(l => l.EntityType == type && l.EntityId == id && (internalNotes || l.Action != "referee_review")).OrderBy(l => l.Id).Select(l => l.NewValue).ToListAsync(ct);





    public Task<int> SaveAsync(CancellationToken ct) => db.SaveChangesAsync(ct);



    public Task<Assessment?> RequestAppealAssessmentsAsync(long assessmentId, long actor, CancellationToken ct) => db.Assessments.SingleOrDefaultAsync(a => a.Id == assessmentId && a.PlayerSportProfile.Player.UserId == actor && a.Status == "published" && a.SessionId != null, ct);
    public Task<RatingAppeal?> RequestAppealRatingAppealsAsync(long assessmentId, CancellationToken ct) => db.RatingAppeals.FirstOrDefaultAsync(r => r.AssessmentId == assessmentId && (r.Status == "Pending" || r.Status == "UnderReview"), ct);
    public void AddRatingAppeals(RatingAppeal value) => db.RatingAppeals.Add(value);
    public Task<PlayerRatingHistory?> RequestAppealPlayerRatingHistoriesAsync(CancellationToken ct, Assessment a) => db.PlayerRatingHistories.Where(h => h.AssessmentId == a.Id).OrderByDescending(h => h.Id).FirstOrDefaultAsync(ct);
    public Task<List<SkillAppealSummary>> AppealsListAsync(long actor, string role, CancellationToken ct) => VisibleAppeals(actor, role).AsNoTracking().OrderByDescending(r => r.Id).Select(r => new SkillAppealSummary { Id = r.Id, AssessmentId = r.AssessmentId, Status = r.Status, Player = r.PlayerSportProfile.Player.User.FullName, Sport = r.PlayerSportProfile.Sport.Name, CurrentScore = r.PlayerSportProfile.CurrentScore, CurrentBand = r.PlayerSportProfile.CurrentBand, DisputedScore = r.Assessment!.TotalScore, DisputedBand = r.Assessment.BandResult, ExpectedHistoryId = r.PlayerSportProfile.PlayerRatingHistories.OrderByDescending(h => h.Id).Select(h => h.Id).FirstOrDefault() }).ToListAsync(ct);
    public Task<List<SkillAppealHistoryEntry>> AppealsPlayerRatingHistoriesListAsync(CancellationToken ct, SkillAppealSummary row) => db.PlayerRatingHistories.Where(h => h.AssessmentId == row.AssessmentId).OrderBy(h => h.Id).Select(h => new SkillAppealHistoryEntry { Id = h.Id, OldScore = h.OldScore, NewScore = h.NewScore, OldBand = h.OldBand, NewBand = h.NewBand }).ToListAsync(ct);
    public Task<string?> AppealsAuditLogsAsync(CancellationToken ct, SkillAppealSummary row) => db.AuditLogs.Where(l => l.EntityType == "Assessment" && l.EntityId == row.AssessmentId && l.Action == "assessment_saved").OrderByDescending(l => l.Id).Select(l => l.NewValue).FirstOrDefaultAsync(ct);
    public Task<RatingAppeal?> ReviewAppealAsync(long id, long actor, CancellationToken ct) => VisibleAppeals(actor, "referee").Include(r => r.PlayerSportProfile).ThenInclude(p => p.Player).SingleOrDefaultAsync(r => r.Id == id, ct);
    public Task<RatingAppeal?> DecideAppealRatingAppealsAsync(long id, CancellationToken ct) => db.RatingAppeals.Include(r => r.PlayerSportProfile).ThenInclude(p => p.Player).Include(r => r.Assessment).ThenInclude(a => a!.Rubric).ThenInclude(r => r.Sport).Include(r => r.Assessment).ThenInclude(a => a!.Rubric).ThenInclude(r => r.RubricDimensions).SingleOrDefaultAsync(r => r.Id == id, ct);
    public Task<bool> DecideAppealAuditLogsExistsAsync(long id, CancellationToken ct) => db.AuditLogs.AnyAsync(l => l.EntityType == "RatingAppeal" && l.EntityId == id && l.Action == "referee_review", ct);
    public Task<PlayerRatingHistory?> DecideAppealPlayerRatingHistoriesAsync(CancellationToken ct, PlayerSportProfile profile) => db.PlayerRatingHistories.Where(h => h.PlayerSportProfileId == profile.Id).OrderByDescending(h => h.Id).FirstOrDefaultAsync(ct);
    public void AddPlayerRatingHistories(PlayerRatingHistory value) => db.PlayerRatingHistories.Add(value);
}
