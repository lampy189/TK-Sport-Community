using TKSC.Application.DTOs;
using TKSC.Domain.Exceptions;
using be_da.Application.Interfaces.Services;
using TKSC.Application.Interfaces.Repositories;
using TKSC.Application.DTOs.Persistence;
using System.Text.Json;
using TKSC.Domain.Assessments;
using TKSC.Domain.Entities;

namespace TKSC.Application.Services;
public sealed class SkillAssessmentService(ISkillAssessmentRepository repository, TimeProvider clock) : ISkillAssessmentService
{
    public async Task<object> SessionsAsync(long actorId, CancellationToken ct)
    {
        return await repository.SessionsSessionsListAsync(actorId, ct);
    }

    public async Task<object> PlayerContextAsync(long sessionId, long playerId, long actorId, CancellationToken ct)
    {
        var session = await AssignedSessionAsync(sessionId, actorId, ct);
        // Only expose context for an eligible attendee of the referee's assigned session.
        var attendee = (await GetAttendeesAsync(sessionId, actorId, ct)).SingleOrDefault(p => p.PlayerId == playerId) ?? throw Error(403, "Chỉ xem hồ sơ người chơi đã đăng ký chấm trình và đã điểm danh.");
        var venueId = await repository.PlayerContextCourtsAsync(ct, session);
        var profile = await repository.PlayerContextPlayerSportProfilesAsync(playerId, ct, session);
        var participation = await repository.PlayerContextTicketsListAsync(sessionId, playerId, ct, session, venueId);
        var ratings = await repository.PlayerContextPlayerRatingHistoriesListAsync(playerId, ct, session, venueId);
        return new
        {
            attendee.PlayerId,
            attendee.Name,
            Profile = profile,
            Participation = participation,
            Ratings = ratings
        };
    }

    public async Task<RubricView> GetRubricAsync(long sportId, CancellationToken ct) => Map(await ActiveRubricAsync(sportId, ct));
    private async Task<Rubric> ActiveRubricAsync(long sportId, CancellationToken ct)
    {
        var rubrics = await repository.ActiveRubricListAsync(sportId, ct);
        if (rubrics.Count == 0)
            throw Error(404, "Môn này chưa có bộ tiêu chí đang hoạt động.");
        if (rubrics.Count != 1)
            throw Error(409, "Môn này có nhiều rubric hoạt động. Cần Manager kiểm tra cấu hình.");
        return rubrics[0];
    }

    private async Task<Session> AssignedSessionAsync(long sessionId, long actorId, CancellationToken ct)
    {
        if (!await repository.AssignedSessionSessionRefereesExistsAsync(sessionId, actorId, ct))
            throw Error(403, "Bạn không được phân công chấm điểm buổi chơi này.");
        var session = await repository.AssignedSessionSessionsAsync(sessionId, ct) ?? throw Error(404, "Không tìm thấy buổi chơi.");
        if (string.Equals(session.Status, "cancelled", StringComparison.OrdinalIgnoreCase))
            throw Error(409, "Buổi chơi đã bị hủy.");
        return session;
    }

    public async Task<IReadOnlyList<AttendeeView>> GetAttendeesAsync(long sessionId, long actorId, CancellationToken ct)
    {
        var session = await AssignedSessionAsync(sessionId, actorId, ct);
        var players = await repository.GetAttendeesTicketsListAsync(sessionId, actorId, ct);
        var ids = players.Select(p => p.PlayerId).ToArray();
        var profiles = await repository.GetAttendeesPlayerSportProfilesListAsync(ct, session, ids);
        var forms = await repository.GetAttendeesAssessmentsListAsync(sessionId, actorId, ct);
        return players.Select(p =>
        {
            var profile = profiles.SingleOrDefault(x => x.PlayerId == p.PlayerId);
            return new AttendeeView(p.PlayerId, p.FullName, profile?.Id, profile?.CurrentBand, profile?.RatingStatus, forms.SingleOrDefault(a => a.PlayerSportProfileId == profile?.Id)?.Id, p.AvatarUrl);
        }).ToList();
    }

    public Task<AssessmentView> OpenAsync(long sessionId, long playerId, long actorId, CancellationToken ct) => repository.MutateAsync(async () =>
    {
        var session = await AssignedSessionAsync(sessionId, actorId, ct);
        var profile = await repository.OpenPlayerSportProfilesAsync(playerId, ct, session) ?? throw Error(409, "Người chơi chưa có hồ sơ cho môn của buổi chơi.");
        await CheckAttendanceAsync(sessionId, profile, actorId, ct);
        var existing = await repository.OpenAsync(sessionId, actorId, ct, profile);
        if (existing != null)
            return await ViewAsync(existing, ct);
        EnsureAssessable(session);
        var rubric = await ActiveRubricAsync(session.SportId, ct);
        var assessment = new Assessment
        {
            SessionId = sessionId,
            PlayerSportProfile = profile,
            Rubric = rubric,
            AssessorId = actorId,
            AssessmentType = "on_court",
            Status = "draft"
        };
        repository.AddAssessments(assessment);
        await repository.SaveAsync(ct);
        Audit(assessment, "assessment_opened", new { at = clock.GetUtcNow(), rubric.Version });
        await repository.SaveAsync(ct);
        return await ViewAsync(assessment, ct);
    }, ct);
    private async Task CheckAttendanceAsync(long sessionId, PlayerSportProfile profile, long actorId, CancellationToken ct)
    {
        if (profile.Player.UserId == actorId)
            throw Error(403, "Không được tự chấm điểm hồ sơ của mình.");
        if (!await repository.CheckAttendanceTicketsExistsAsync(sessionId, profile, ct))
            throw Error(409, "Chỉ chấm trình cho người đã đăng ký chấm, thanh toán và điểm danh.");
    }

    private async Task<Assessment> LoadAsync(long id, long actorId, CancellationToken ct)
    {
        var a = await repository.LoadAsync(id, ct) ?? throw Error(404, "Không tìm thấy phiếu chấm điểm.");
        if (a.AssessorId != actorId || a.SessionId is null || a.AssessmentType != "on_court")
            throw Error(403, "Bạn không có quyền truy cập phiếu này.");
        var session = await AssignedSessionAsync(a.SessionId.Value, actorId, ct);
        if (session.SportId != a.Rubric.SportId || session.SportId != a.PlayerSportProfile.SportId)
            throw Error(409, "Môn của phiếu, rubric và buổi chơi không khớp.");
        return a;
    }

    public async Task<AssessmentView> ReadAsync(long id, long actorId, CancellationToken ct) => await ViewAsync(await LoadAsync(id, actorId, ct), ct);
    public Task<AssessmentView> SaveAsync(long id, long actorId, SaveAssessmentRequest request, CancellationToken ct) => repository.MutateAsync(async () =>
    {
        var a = await LoadAsync(id, actorId, ct);
        await EditableAsync(a, request.Revision, ct);
        await CheckAttendanceAsync(a.SessionId!.Value, a.PlayerSportProfile, actorId, ct);
        if (request.OverallScore is not short score || !OverallSkillScore.IsValid(score))
            throw Error(400, "Điểm tổng phải là số nguyên từ 1 đến 10.");
        var comment = request.Comment?.Trim();
        if (comment?.Length > 1000)
            throw Error(400, "Nhận xét tối đa 1000 ký tự.");
        if (string.IsNullOrEmpty(comment))
            comment = null;

        var total = OverallSkillScore.ToStoredScore(score);
        a.TotalScore = total;
        a.BandResult = SportAssessmentScoring.Band(total);
        Audit(a, "assessment_saved", new { at = clock.GetUtcNow(), overallScore = score, comment });
        await repository.SaveAsync(ct);
        return await ViewAsync(a, ct);
    }, ct);
    public Task<AssessmentView> PublishAsync(long id, long actorId, PublishAssessmentRequest request, CancellationToken ct) => repository.MutateAsync(async () =>
    {
        var a = await LoadAsync(id, actorId, ct);
        // Retry after a lost response must never append rating history twice.
        if (a.Status == "published")
            return await ViewAsync(a, ct);
        await EditableAsync(a, request.Revision, ct);
        await CheckAttendanceAsync(a.SessionId!.Value, a.PlayerSportProfile, actorId, ct);
        var total = a.TotalScore ?? throw Error(409, "Cần lưu điểm tổng trước khi công bố.");
        var profile = a.PlayerSportProfile;
        if (profile.CurrentScore != request.ExpectedScore || profile.CurrentBand != request.ExpectedBand)
            throw Error(409, "Hồ sơ đã thay đổi. Tải lại trước khi công bố.");
        var observedSession = await repository.PublishSessionsAsync(ct, a);
        var observedDate = observedSession.SessionDate;
        var observedTime = observedSession.TimeSlot.StartTime;
        if (await repository.PublishAssessmentsExistsAsync(ct, profile, observedDate, observedTime))
            throw Error(409, "Đã có kết quả từ buổi chơi mới hơn. Phiếu cũ cần review thay vì ghi đè hồ sơ.");
        var band = SportAssessmentScoring.Band(total);
        var oldScore = profile.CurrentScore;
        var oldBand = profile.CurrentBand;
        repository.AddPlayerRatingHistories(new PlayerRatingHistory { PlayerSportProfileId = profile.Id, OldScore = oldScore, NewScore = total, OldBand = oldBand, NewBand = band, ChangedBy = actorId, AssessmentId = a.Id });
        profile.CurrentScore = total;
        profile.CurrentBand = band;
        profile.RatingStatus = "Rated";
        var comment = await ReadCommentAsync(a, ct);
        a.Status = "published";
        a.BandResult = band;
        Audit(a, "assessment_published", new { at = clock.GetUtcNow(), oldScore, oldBand, score = total, band, comment });
        await repository.SaveAsync(ct);
        return await ViewAsync(a, ct);
    }, ct);
    private void EnsureAssessable(Session session)
    {
        if (!AssessmentSessionRules.CanAssess(session, clock.GetUtcNow()))
            throw Error(409, "Chỉ chấm điểm từ khi buổi chơi bắt đầu đến hết 72 giờ sau khi kết thúc. Buổi bị hủy hoặc tạm dừng không thể chấm.");
    }

    private async Task EditableAsync(Assessment a, long revision, CancellationToken ct)
    {
        if (a.Status != "draft")
            throw Error(409, "Không được sửa phiếu đã công bố.");
        EnsureAssessable(await AssignedSessionAsync(a.SessionId!.Value, a.AssessorId, ct));
        if (await RevisionAsync(a.Id, ct) != revision)
            throw Error(409, "Phiếu đã thay đổi. Tải lại để tránh ghi đè.");
    }

    private async Task<long> RevisionAsync(long id, CancellationToken ct) => await repository.RevisionAuditLogsMaxAsync(id, ct) ?? 0;
    private async Task<AssessmentView> ViewAsync(Assessment a, CancellationToken ct) =>
        new(a.Id, a.SessionId!.Value, a.PlayerSportProfile.PlayerId, a.Status!, await RevisionAsync(a.Id, ct),
            a.TotalScore, a.BandResult, a.PlayerSportProfile.CurrentScore, a.PlayerSportProfile.CurrentBand, await ReadCommentAsync(a, ct));

    private async Task<string?> ReadCommentAsync(Assessment assessment, CancellationToken ct)
    {
        var action = assessment.Status == "published" ? "assessment_published" : "assessment_saved";
        var payload = await repository.LatestAssessmentAuditPayloadAsync(assessment.Id, action, ct);
        if (string.IsNullOrWhiteSpace(payload))
            return null;

        try
        {
            using var document = JsonDocument.Parse(payload);
            return document.RootElement.ValueKind == JsonValueKind.Object
                && document.RootElement.TryGetProperty("comment", out var comment)
                && comment.ValueKind == JsonValueKind.String ? comment.GetString() : null;
        }
        catch (JsonException)
        {
            return null;
        }
    }

    private static RubricView Map(Rubric r) => new(r.Id, r.SportId, r.Version, r.Name, SportAssessmentScoring.Supports(r), r.RubricDimensions.OrderBy(d => d.Code).Select(d => new CriterionView(d.Id, d.Code, d.Name, d.WeightPercent)).ToList());
    private void Audit(Assessment a, string action, object value) => repository.AddAuditLogs(new AuditLog { ActorId = a.AssessorId, Action = action, EntityType = "Assessment", EntityId = a.Id, NewValue = JsonSerializer.Serialize(value) });
    private static AssessmentException Error(int status, string message) => new(status, message);
}
