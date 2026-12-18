import { formatSkillScore, skillScore, skillBandFromScore, skillLevels, skillTitle } from "../config/skillScale";
import PaginatedList from './ui/PaginatedList';
import OverallSkillScoreField from './ui/OverallSkillScoreField';
import { useEffect, useMemo, useRef, useState } from "react";
import SkillReviews from "../pages/skill/SkillReviews";
import {
  Award,
  CheckCircle2,
  ClipboardCheck,
  TrendingUp,
  History,
  Sparkles,
  ShieldCheck,
  ArrowRight,
  RefreshCw,
  Calendar,
  UserCheck,
  AlertCircle,
  Lock,
} from "lucide-react";
import { api } from "../api";
import "../styles/skill-profile.css";

function isOnCourtType(type, role) {
  const normType = String(type || "")
    .toLowerCase()
    .replace(/_/g, "");
  const normRole = String(role || "").toLowerCase();
  return normType === "oncourt" || normRole.includes("referee");
}

function ScoreChange({ current, previous, unit = "điểm" }) {
  if (current == null || previous == null) return null;
  const delta = Math.round((Number(current) - Number(previous)) * 10) / 10;
  if (!Number.isFinite(delta)) return null;
  return (
    <span className={`sp-score-change ${delta > 0 ? "is-up" : delta < 0 ? "is-down" : "is-same"}`}>
      {delta > 0 ? "↑ Tăng" : delta < 0 ? "↓ Giảm" : "→ Không đổi"}
      {delta !== 0 && ` ${formatCriterionPoints(Math.abs(delta))} ${unit}`}
    </span>
  );
}

function getSportNameVi(sportId, sportName) {
  if (sportId === 2 || sportName === "Pickleball") return "Pickleball";
  return "Cầu lông";
}

function getProfileLockState(prof, officialList = []) {
  if (!prof) {
    return {
      isRefereeRated: false,
      isAlreadySurveyed: false,
      canTakeSurvey: true,
      badgeLabel: "Người mới · Chưa khảo sát",
      badgeTone: "unrated",
    };
  }
  const hasOnCourt =
    isOnCourtType(
      prof.latestAssessment?.assessmentType,
      prof.latestAssessment?.assessorRole,
    ) ||
    (prof.ratingHistory || []).some((h) =>
      isOnCourtType(h.assessmentType, h.changedByRole),
    ) ||
    (Array.isArray(officialList) && officialList.length > 0);
  const isRefereeRated =
    prof.ratingStatus === "Rated" ||
    prof.ratingStatus === "Confirmed" ||
    prof.ratingStatus === "Official" ||
    hasOnCourt;

  const isAlreadySurveyed =
    !isRefereeRated &&
    prof.currentBand != null &&
    prof.ratingStatus === "Provisional";

  const canTakeSurvey = !isRefereeRated && !isAlreadySurveyed;

  if (isRefereeRated) {
    return {
      isRefereeRated: true,
      isAlreadySurveyed: false,
      canTakeSurvey: false,
      badgeLabel: "Chính thức · Trọng tài đã chấm",
      badgeTone: "official",
    };
  }
  if (isAlreadySurveyed) {
    return {
      isRefereeRated: false,
      isAlreadySurveyed: true,
      canTakeSurvey: false,
      badgeLabel: "Điểm tạm thời · Chờ Trọng tài chấm",
      badgeTone: "provisional",
    };
  }
  return {
    isRefereeRated: false,
    isAlreadySurveyed: false,
    canTakeSurvey: true,
    badgeLabel: "Người mới · Chưa khảo sát",
    badgeTone: "unrated",
  };
}

function formatSessionInfo(item) {
  if (!item) return null;
  const parts = [];
  if (item.venueName) parts.push(item.venueName);
  if (item.courtName) parts.push(item.courtName);
  if (item.sessionDate) parts.push(`Ngày ${item.sessionDate}`);
  if (item.timeLabel) parts.push(`Ca ${item.timeLabel}`);
  return parts.length > 0 ? parts.join(" · ") : null;
}

export default function SkillProfileView({ onBrowseSport, initialSurveySportId }) {
  const [overview, setOverview] = useState(null);
  const [officialResults, setOfficialResults] = useState({ 1: [], 2: [] });
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  // Selected sport tab: 1 = Badminton, 2 = Pickleball
  const [selectedSportId, setSelectedSportId] = useState(initialSurveySportId ?? 1);

  // Active sub-mode: false = Result & History, true = Self-assessment form
  const [showSurveyForm, setShowSurveyForm] = useState(initialSurveySportId != null);
  const surveySectionRef = useRef(null);

  useEffect(() => {
    if (initialSurveySportId != null && !loading) surveySectionRef.current?.focus();
  }, [initialSurveySportId, loading]);

  // Survey state: map of dimension.id -> score (0..4)
  const [overallScore, setOverallScore] = useState("");
  const [surveyError, setSurveyError] = useState("");
  const [submitting, setSubmitting] = useState(false);
  const [submitBanner, setSubmitBanner] = useState(null);
  const [selectedAssessmentId, setSelectedAssessmentId] = useState(null);

  useEffect(() => {
    loadData();
  }, []);

  useEffect(() => {
    if (showSurveyForm) return;
    let active = true;
    let pending = false;
    async function refreshPublishedResults() {
      if (document.hidden || pending) return;
      pending = true;
      try {
        const [data, offBm, offPk] = await Promise.all([
          api.getMySkillProfiles(),
          api.getMyOfficialSkillResults(1),
          api.getMyOfficialSkillResults(2),
        ]);
        if (active) {
          setOverview(data);
          setOfficialResults({
            1: Array.isArray(offBm) ? offBm : [],
            2: Array.isArray(offPk) ? offPk : [],
          });
        }
      } catch { /* Keep the last result; the next refresh retries. */ }
      finally { pending = false; }
    }
    const timer = window.setInterval(refreshPublishedResults, 10000);
    window.addEventListener("focus", refreshPublishedResults);
    return () => { active = false; window.clearInterval(timer); window.removeEventListener("focus", refreshPublishedResults); };
  }, [showSurveyForm]);

  async function loadData() {
    setLoading(true);
    setError(null);
    try {
      const [myData, offBm, offPk] = await Promise.all([
        api.getMySkillProfiles(),
        api.getMyOfficialSkillResults(1),
        api.getMyOfficialSkillResults(2),
      ]);
      setOverview(myData);
      setOfficialResults({
        1: Array.isArray(offBm) ? offBm : [],
        2: Array.isArray(offPk) ? offPk : [],
      });
    } catch (err) {
      setError(err.message || "Không thể tải hồ sơ kỹ năng.");
    } finally {
      setLoading(false);
    }
  }

  const activeProfile = useMemo(() => {
    return overview?.profiles?.find((p) => p.sportId === selectedSportId) ?? null;
  }, [overview, selectedSportId]);

  useEffect(() => {
    setSelectedAssessmentId(null);
    setOverallScore("");
    setSurveyError("");
  }, [selectedSportId]);

  async function handleSurveySubmit(e) {
    e.preventDefault();
    setSubmitting(true);
    setSubmitBanner(null);
    setSurveyError("");
    try {
      const res = await api.submitSkillSurvey({
        sportId: selectedSportId,
        overallScore: Number(overallScore),
      });

      const updatedProfile = res?.profile || res?.updatedProfile || res;

      if (updatedProfile && updatedProfile.sportId) {
        setOverview((prev) => {
          if (!prev) return prev;
          return {
            ...prev,
            profiles: prev.profiles.map((p) =>
              p.sportId === selectedSportId ? updatedProfile : p,
            ),
          };
        });
      } else {
        await loadData();
      }

      const sportNameVi = getSportNameVi(
        selectedSportId,
        updatedProfile?.sportName,
      );
      setSubmitBanner({
        sportId: selectedSportId,
        sportNameVi,
        band: updatedProfile?.currentBand,
        score: updatedProfile?.currentScore,
      });
      setShowSurveyForm(false);
    } catch (err) {
      setSurveyError(err.message || "Không thể lưu kết quả tự đánh giá.");
    } finally {
      setSubmitting(false);
    }
  }

  if (loading) {
    return (
      <div className="skill-profile-page">
        <div className="sp-loading-card">
          <RefreshCw className="sp-spin" size={26} />
          <h3>Đang tải Hồ sơ Kỹ năng…</h3>
          <p>Đồng bộ thông tin trình độ và lịch sử đánh giá của bạn.</p>
        </div>
      </div>
    );
  }

  if (error) {
    return (
      <div className="skill-profile-page">
        <div className="sp-error-card">
          <AlertCircle size={28} />
          <h3>Chưa thể tải hồ sơ kỹ năng</h3>
          <p>{error}</p>
          <button className="button button-primary" onClick={loadData}>
            Thử lại
          </button>
        </div>
      </div>
    );
  }

  const profiles = overview?.profiles || [];

  const latestAssessment = activeProfile?.latestAssessment || null;
  const ratingHistory = activeProfile?.ratingHistory || [];

  // Build selectable assessments from latestAssessment + ratingHistory.assessmentDetails
  const availableAssessments = (() => {
    const map = new Map();
    if (latestAssessment?.id) {
      map.set(Number(latestAssessment.id), latestAssessment);
    }
    for (const h of ratingHistory) {
      const det = h.assessmentDetails;
      if (det?.id && !map.has(Number(det.id))) {
        map.set(Number(det.id), det);
      }
    }
    return Array.from(map.values());
  })();

  const displayedAssessment = (() => {
    if (selectedAssessmentId != null) {
      const found = availableAssessments.find(
        (a) => Number(a.id) === Number(selectedAssessmentId),
      );
      if (found) return found;
    }
    return latestAssessment || availableAssessments[0] || null;
  })();

  // History is returned newest first. Compare with the preceding publication,
  // not with the latest assessment when the player selects an older result.
  const orderedHistory = [...ratingHistory].sort((a, b) => Number(b.id) - Number(a.id));
  const historyIndex = orderedHistory.findIndex(
    (h) => Number(h.assessmentId) === Number(displayedAssessment?.id),
  );
  const displayedHistory = historyIndex >= 0 ? orderedHistory[historyIndex] : null;
  const previousHistory = historyIndex >= 0
    ? orderedHistory.slice(historyIndex + 1).find(
        (h) => h.assessmentId != null && Number(h.assessmentId) !== Number(displayedAssessment?.id),
      )
    : null;
  const previousAssessment = previousHistory?.assessmentDetails || null;
  const previousTotal = displayedHistory?.oldScore ?? displayedAssessment?.oldScore
    ?? previousHistory?.newScore ?? null;
  const previousBand = displayedHistory?.oldBand ?? displayedAssessment?.oldBand
    ?? previousHistory?.newBand ?? null;

  const isPickleball = selectedSportId === 2;
  const activeSportNameVi = getSportNameVi(
    selectedSportId,
    activeProfile?.sportName,
  );
  const activeLock = getProfileLockState(
    activeProfile,
    officialResults[selectedSportId],
  );

  return (
    <div className="skill-profile-page">
      {/* Page Header */}
      <header className="sp-hero">
        <div className="sp-hero-copy">
          <span className="eyebrow">HỒ SƠ KỸ NĂNG &amp; LỊCH SỬ TRÌNH ĐỘ</span>
          <h1>
            Hồ sơ Kỹ năng theo Bộ môn<span>.</span>
          </h1>
          <p>
            Người chơi mới thực hiện khảo sát tự đánh giá 1 lần để nhận mức điểm
            tạm thời đi đặt sân. Sau khi ra sân và được Trọng tài chấm điểm,
            chức năng tự đánh giá sẽ khóa lại để đảm bảo tính khách quan.
          </p>
        </div>
      </header>

      {/* Submission Success Banner */}
      {submitBanner && (
        <div className="sp-success-banner" role="status">
          <div className="sp-success-main">
            <CheckCircle2 size={24} />
            <div>
              <strong>
                Đã lưu điểm tạm thời môn {submitBanner.sportNameVi}!
              </strong>
              <p>
                Trình độ tạm thời của bạn được ghi nhận ở mức{" "}
                <b>
                  {skillTitle(submitBanner.band)} ({formatSkillScore(submitBanner.score)})
                </b>
                . Tự đánh giá hiện đã được khóa — điểm chính thức của bạn sẽ do
                Trọng tài chấm khi tham gia buổi chơi trên sân.
              </p>
            </div>
          </div>
          <div className="sp-success-actions">
            <button
              className="button button-primary"
              onClick={() =>
                onBrowseSport?.(
                  submitBanner.sportId === 2 ? "Pickleball" : "Badminton",
                )
              }
            >
              Tìm buổi chơi {submitBanner.sportNameVi} ngay{" "}
              <ArrowRight size={16} />
            </button>
          </div>
        </div>
      )}

      {/* 1. Dual Sport Overview Cards */}
      <section
        className="sp-dual-cards"
        aria-label="Tổng quan trình độ 2 môn thể thao"
      >
        {profiles.map((prof) => {
          const isPk = prof.sportId === 2;
          const isSelected = prof.sportId === selectedSportId;
          const sportVi = getSportNameVi(prof.sportId, prof.sportName);
          const lockState = getProfileLockState(
            prof,
            officialResults[prof.sportId],
          );
          const scoreVal =
            (skillScore(prof.currentScore) ?? 0) * 10;
          const latestType = prof.latestAssessment?.assessmentType;

          return (
            <article
              key={prof.sportId}
              className={`sp-sport-card ${
                isPk ? "is-pickleball" : "is-badminton"
              } ${isSelected ? "is-selected" : ""}`}
              onClick={() => {
                setSelectedSportId(prof.sportId);
              }}
            >
              <div className="sp-card-top">
                <div className="sp-sport-identity">
                  <span className="sp-sport-dot" />
                  <div>
                    <span className="sp-sport-eyebrow">
                      {isPk ? "BỘ MÔN PICKLEBALL" : "BỘ MÔN CẦU LÔNG"}
                    </span>
                    <h2>{sportVi}</h2>
                  </div>
                </div>
                <span
                  className={`sp-status-badge is-${lockState.badgeTone}`}
                >
                  {lockState.badgeLabel}
                </span>
              </div>

              <div className="sp-card-metrics">
                <div className="sp-band-box">
                  <span className="sp-metric-label">Trình độ hiện tại</span>
                  <div className="sp-band-value">
                    <strong>{skillTitle(prof.currentBand)}</strong>
                  </div>
                </div>
                <div className="sp-score-box">
                  <span className="sp-metric-label">Điểm kỹ năng</span>
                  <div className="sp-score-value">
                    <strong>
                      {skillScore(prof.currentScore) ?? "—"}
                    </strong>
                    <span>/ 10 điểm</span>
                  </div>
                </div>
              </div>

              {/* Thang trình độ */}
              <div className="sp-scale-bar-wrap">
                <div className="sp-scale-bar">
                  <div
                    className="sp-scale-fill"
                    style={{
                      width: `${Math.min(100, Math.max(4, scoreVal))}%`,
                    }}
                  />
                </div>
                <div className="sp-scale-ticks">
                  {skillLevels.map((b) => (
                    <span
                      key={b.code}
                      className={
                        prof.currentBand === b.code ? "is-current-band" : ""
                      }
                    >
                      {b.range}
                    </span>
                  ))}
                </div>
              </div>

              <div className="sp-card-meta">
                <span>
                  <Calendar size={15} /> Nguồn gần nhất:{" "}
                  {isOnCourtType(
                    latestType,
                    prof.latestAssessment?.assessorRole,
                  )
                    ? `Trọng tài chấm (${prof.latestAssessment?.assessorName || "Trọng tài"})`
                    : latestType === "SelfSurvey"
                      ? "Tự khảo sát ban đầu (Điểm tạm thời)"
                      : "Chưa có bản đánh giá"}
                </span>
                <span>
                  <History size={15} /> {prof.ratingHistory?.length || 0} lần
                  cập nhật
                </span>
              </div>

              <div
                className="sp-card-actions"
                onClick={(e) => e.stopPropagation()}
              >
                {lockState.canTakeSurvey ? (
                  <button
                    type="button"
                    className="button button-primary sp-btn-sm"
                    onClick={() => {
                      setSelectedSportId(prof.sportId);
                      setShowSurveyForm(true);
                    }}
                  >
                    <ClipboardCheck size={15} />
                    Khảo sát tự đánh giá ban đầu
                  </button>
                ) : (
                  <span
                    className="sp-locked-pill"
                    title="Chức năng tự đánh giá đã khóa để tránh tự ý thêm bớt điểm"
                  >
                    <Lock size={14} />
                    {lockState.isRefereeRated
                      ? "Đã khóa tự đánh giá · Trọng tài đã chấm"
                      : "Đã chốt điểm tạm thời · Chờ Trọng tài chấm"}
                  </span>
                )}
                <button
                  type="button"
                  className="button button-secondary sp-btn-sm"
                  onClick={() =>
                    onBrowseSport?.(
                      prof.sportId === 2 ? "Pickleball" : "Badminton",
                    )
                  }
                >
                  Tìm sân {sportVi} <ArrowRight size={15} />
                </button>
              </div>
            </article>
          );
        })}
      </section>

      {/* 2. Sport Workspace Switcher */}
      <div className="sp-workspace-bar">
        <div className="sp-sport-tabs" role="tablist">
          {profiles.map((prof) => {
            const sportVi = getSportNameVi(prof.sportId, prof.sportName);
            return (
              <button
                key={prof.sportId}
                type="button"
                role="tab"
                aria-selected={selectedSportId === prof.sportId}
                className={`sp-sport-tab ${
                  prof.sportId === 2 ? "is-pickleball" : "is-badminton"
                } ${selectedSportId === prof.sportId ? "is-active" : ""}`}
                onClick={() => setSelectedSportId(prof.sportId)}
              >
                <span>{sportVi}</span>
                <small>
                  {prof.currentBand
                    ? `${skillTitle(prof.currentBand)} · ${formatSkillScore(prof.currentScore)}`
                    : "Chưa xếp hạng"}
                </small>
              </button>
            );
          })}
        </div>

        <div className="sp-mode-actions">
          <button
            type="button"
            className={`sp-mode-btn ${!showSurveyForm ? "is-active" : ""}`}
            onClick={() => setShowSurveyForm(false)}
          >
            <Award size={16} /> Kết quả đánh giá &amp; Lịch sử
          </button>
          {activeLock.canTakeSurvey ? (
            <button
              type="button"
              className={`sp-mode-btn is-survey-cta ${
                showSurveyForm ? "is-active" : ""
              }`}
              onClick={() => setShowSurveyForm(true)}
            >
              <ClipboardCheck size={16} /> Khảo sát tự đánh giá ban đầu
            </button>
          ) : (
            <button
              type="button"
              className={`sp-mode-btn is-locked ${
                showSurveyForm ? "is-active" : ""
              }`}
              onClick={() => setShowSurveyForm(true)}
            >
              <Lock size={15} /> Tự đánh giá đã khóa
            </button>
          )}
        </div>
      </div>

      {/* 3A. Self-Assessment Survey Section (Active for New Player OR Locked Notice once Rated/Surveyed) */}
      {showSurveyForm && (
        <section
          className={`sp-survey-section ${isPickleball ? "is-pickleball" : ""}`}
          aria-label="Khảo sát tự đánh giá trình độ ban đầu"
          ref={surveySectionRef}
          tabIndex={-1}
        >
          {!activeLock.canTakeSurvey ? (
            <div className="sp-locked-card">
              <div className="sp-locked-icon">
                <Lock size={28} />
              </div>
              <h3>
                {activeLock.isRefereeRated
                  ? `Tự đánh giá môn ${activeSportNameVi} đã bị khóa (Đã có điểm Trọng tài)`
                  : `Bạn đã hoàn thành khảo sát ban đầu môn ${activeSportNameVi}`}
              </h3>
              <p>
                {activeLock.isRefereeRated ? (
                  <>
                    Hồ sơ môn <strong>{activeSportNameVi}</strong> của bạn đã
                    được Trọng tài chấm điểm trực tiếp trên sân (
                    <strong>
                      {skillTitle(activeProfile?.currentBand)} ·{" "}
                      {formatSkillScore(activeProfile?.currentScore)}
                      điểm
                    </strong>
                    ). Để tránh việc người chơi tự ý thêm bớt điểm, chức năng tự
                    đánh giá đã được khóa — điểm trình độ chỉ thay đổi khi Trọng
                    tài chấm ở các buổi chơi tiếp theo.
                  </>
                ) : (
                  <>
                    Bạn đã nhận mức điểm tạm thời{" "}
                    <strong>
                      {skillTitle(activeProfile?.currentBand)} (
                      {formatSkillScore(activeProfile?.currentScore)}
                      điểm)
                    </strong>{" "}
                    từ bài khảo sát ban đầu để đủ điều kiện đặt sân. Chức năng tự
                    đánh giá hiện được khóa lại để chờ Trọng tài đánh giá chính
                    thức khi bạn ra sân.
                  </>
                )}
              </p>
              <div className="sp-locked-actions">
                <button
                  type="button"
                  className="button button-secondary"
                  onClick={() => setShowSurveyForm(false)}
                >
                  Xem bảng điểm &amp; Lịch sử
                </button>
                <button
                  type="button"
                  className="button button-primary"
                  onClick={() =>
                    onBrowseSport?.(
                      selectedSportId === 2 ? "Pickleball" : "Badminton",
                    )
                  }
                >
                  Tìm buổi chơi {activeSportNameVi} <ArrowRight size={16} />
                </button>
              </div>
            </div>
          ) : (
            <>
              <div className="sp-section-header">
                <div>
                  <h2>Khảo sát Tự đánh giá Trình độ {activeSportNameVi}</h2>
                </div>
                <button
                  type="button"
                  className="button button-secondary sp-btn-sm"
                  onClick={() => setShowSurveyForm(false)}
                >
                  Đóng khảo sát
                </button>
              </div>

              <form onSubmit={handleSurveySubmit} className="sp-survey-form">
                <OverallSkillScoreField label="Điểm tự đánh giá (1–10)" value={overallScore}
                  onChange={setOverallScore} disabled={submitting} />
                {surveyError && <p role="alert">{surveyError}</p>}

                {/* Clean Submit Footer */}
                <div className="sp-survey-footer">
                  <div className="sp-preview-details">
                    <strong>
                      Xác nhận tạo điểm tạm thời môn {activeSportNameVi}
                    </strong>
                    <p>
                      Khảo sát tự đánh giá ban đầu chỉ thực hiện 1 lần để tạo
                      điểm tạm thời đi đặt sân. Sau khi lưu, tự đánh giá sẽ khóa
                      lại để chờ Trọng tài chấm chính thức trên sân.
                    </p>
                  </div>
                  <div className="sp-survey-submit-group">
                    <button
                      type="button"
                      className="button button-secondary"
                      onClick={() => setShowSurveyForm(false)}
                    >
                      Hủy
                    </button>
                    <button
                      type="submit"
                      className="button button-primary"
                      disabled={submitting || !overallScore}
                    >
                      <Sparkles size={16} />
                      {submitting
                        ? "Đang lưu hồ sơ…"
                        : "Lưu khảo sát & Nhận điểm tạm thời"}
                    </button>
                  </div>
                </div>
              </form>
            </>
          )}
        </section>
      )}

      <div className="sp-main-grid">
        <section
          className={`sp-panel sp-result-panel ${
            isPickleball ? "is-pickleball" : ""
          }`}
          aria-label="Kết quả đánh giá trình độ"
        >
          <div className="sp-panel-head">
            <div>
              <span className="sp-eyebrow-sm">
                KẾT QUẢ &amp; TIẾN BỘ KỸ NĂNG
              </span>
              <h2>Điểm trình độ · {activeSportNameVi}</h2>
              <p className="sp-subtext">
                Xem điểm tổng và thay đổi so với lần đánh giá trước.
              </p>
            </div>
          </div>

          {availableAssessments.length > 1 && (
            <div className="sp-assessment-switcher" role="tablist">
              {<PaginatedList items={availableAssessments}>{(ass) => {
                const isRef = isOnCourtType(
                  ass.assessmentType,
                  ass.assessorRole,
                );
                const isCurrent =
                  Number(displayedAssessment?.id) === Number(ass.id);
                return (
                  <button
                    key={ass.id}
                    type="button"
                    className={`sp-ass-switch-btn ${
                      isCurrent ? "is-active" : ""
                    } ${isRef ? "is-referee" : "is-survey"}`}
                    onClick={() => setSelectedAssessmentId(ass.id)}
                  >
                    {isRef ? (
                      <ShieldCheck size={15} />
                    ) : (
                      <ClipboardCheck size={15} />
                    )}
                    <span>
                      {isRef ? "Trọng tài chấm" : "Tự khảo sát"} ·{" "}
                      {skillTitle(ass.bandResult || ass.resultBand)} ({formatSkillScore(ass.totalScore)})
                      {ass.sessionDate ? ` · ${ass.sessionDate}` : ""}
                    </span>
                  </button>
                );
              }}</PaginatedList>}
            </div>
          )}

          {!displayedAssessment ? (
            <div className="sp-empty-box">
              <ClipboardCheck size={32} />
              <h3>
                Bạn chưa có điểm trình độ môn {activeSportNameVi}
              </h3>
              <p>
                Người chơi mới vui lòng làm bài khảo sát tự đánh giá ban đầu để
                nhận mức điểm tạm thời và đặt các buổi chơi phù hợp.
              </p>
              <button
                type="button"
                className="button button-primary"
                onClick={() => setShowSurveyForm(true)}
              >
                Làm khảo sát tự đánh giá ban đầu <ArrowRight size={16} />
              </button>
            </div>
          ) : (
            <>
              {/* Displayed Assessment Summary Banner */}
              {(() => {
                const isRef = isOnCourtType(
                  displayedAssessment.assessmentType,
                  displayedAssessment.assessorRole,
                );
                const bandCode =
                  displayedAssessment.bandResult ||
                  displayedAssessment.resultBand ||
                  skillBandFromScore(displayedAssessment.totalScore);
                const totalScoreNum = Number(
                  displayedAssessment.totalScore || 0,
                );
                const sessInfo = formatSessionInfo(displayedAssessment);
                const evaluatedTime = displayedAssessment.evaluatedAt
                  ? new Date(displayedAssessment.evaluatedAt).toLocaleString(
                      "vi-VN",
                      {
                        day: "2-digit",
                        month: "2-digit",
                        year: "numeric",
                        hour: "2-digit",
                        minute: "2-digit",
                      },
                    )
                  : null;

                return (
                  <div className="sp-assessment-meta-card">
                    <div className="sp-assessor-info">
                      <div className="sp-assessor-badges">
                        <span
                          className={`sp-source-chip ${
                            isRef ? "is-oncourt" : "is-survey"
                          }`}
                        >
                          {isRef ? (
                            <>
                              <ShieldCheck size={16} /> Xác nhận bởi Trọng tài
                              trên sân (On-Court)
                            </>
                          ) : (
                            <>
                              <ClipboardCheck size={16} /> Tự khảo sát ban đầu
                              (Điểm tạm thời)
                            </>
                          )}
                        </span>
                      </div>

                      <h4>
                        {isRef ? "Trọng tài chấm điểm:" : "Người thực hiện:"}{" "}
                        <strong>
                          {displayedAssessment.assessorName || "Trọng tài TKSC"}
                        </strong>
                      </h4>

                      {sessInfo && (
                        <p>
                          Buổi chơi đánh giá: <strong>{sessInfo}</strong>
                        </p>
                      )}
                      {displayedAssessment.comment && (
                        <div className="sp-referee-comment">
                          <strong>Nhận xét của trọng tài</strong>
                          <p>{displayedAssessment.comment}</p>
                        </div>
                      )}
                      {evaluatedTime && (
                        <p>
                          Thời điểm ghi nhận: <strong>{evaluatedTime}</strong>
                        </p>
                      )}
                    </div>

                    <div className="sp-assessment-total">
                      <span>
                        {isRef ? "Điểm Trọng tài chấm" : "Kết quả kỳ này"}
                      </span>
                      <strong>
                        {skillTitle(bandCode)} · {formatSkillScore(totalScoreNum)}
                      </strong>
                      {previousTotal != null ? (
                        <>
                          <small className="sp-prev-score-note">
                            Lần trước: {skillTitle(previousBand)} · {formatSkillScore(previousTotal)}
                          </small>
                          <ScoreChange current={skillScore(totalScoreNum)} previous={skillScore(previousTotal)} />
                        </>
                      ) : <small>Đánh giá đầu tiên · Chưa có điểm trước để so sánh</small>}
                    </div>
                  </div>
                );
              })()}

            </>
          )}

          {/* Band Reference Table */}
          <div className="sp-band-legend">
            <h4>Thang trình độ 1–10</h4>
            <div className="sp-band-chips">
              {skillLevels.map((b) => (
                <div
                  key={b.code}
                  className={`sp-band-chip ${
                    activeProfile?.currentBand === b.code ? "is-active" : ""
                  }`}
                >
                  <strong>
                    {b.range} điểm
                  </strong>
                  <span>{b.title}</span>
                </div>
              ))}
            </div>
          </div>
        </section>

        {/* 3C. Rating History Timeline */}
        <section
          className="sp-panel sp-history-panel"
          aria-label="Lịch sử biến động trình độ"
        >
          <div className="sp-panel-head">
            <div>
              <span className="sp-eyebrow-sm">LỊCH SỬ THAY ĐỔI TRÌNH ĐỘ</span>
              <h2>Lịch sử Biến động · {activeSportNameVi}</h2>
              <p className="sp-subtext">
                Theo dõi quá trình thay đổi trình độ từ khảo sát ban đầu đến các
                buổi được Trọng tài đánh giá trên sân.
              </p>
            </div>
          </div>

          {ratingHistory.length === 0 ? (
            <div className="sp-empty-box">
              <History size={30} />
              <h3>Chưa có lịch sử biến động điểm</h3>
              <p>
                Sau khi bạn hoàn thành khảo sát ban đầu hoặc được Trọng tài chấm
                điểm sau buổi chơi, lịch sử tăng/giảm sẽ hiển thị tại đây.
              </p>
            </div>
          ) : (
            <div className="sp-history-timeline">
              {<PaginatedList items={ratingHistory}>{(item, idx) => {
                const isReferee = isOnCourtType(
                  item.assessmentType,
                  item.changedByRole,
                );
                const hasOld = item.oldScore != null;
                const delta = hasOld
                  ? skillScore(item.newScore) - skillScore(item.oldScore)
                  : null;
                const isUp = delta != null && delta > 0;
                const isDown = delta != null && delta < 0;
                const sessLabel = formatSessionInfo(item);
                const itemAssId =
                  item.assessmentId ?? item.assessmentDetails?.id ?? null;
                const isViewingThis =
                  itemAssId != null &&
                  Number(displayedAssessment?.id) === Number(itemAssId);

                return (
                  <article
                    key={item.id || idx}
                    className={`sp-history-item ${
                      isReferee ? "is-referee" : "is-survey"
                    } ${isViewingThis ? "is-selected-history" : ""}`}
                  >
                    <div className="sp-history-marker">
                      {isReferee ? (
                        <UserCheck size={17} />
                      ) : (
                        <ClipboardCheck size={17} />
                      )}
                    </div>
                    <div className="sp-history-body">
                      <div className="sp-history-top">
                        <span
                          className={`sp-history-tag ${
                            isReferee ? "is-referee" : "is-survey"
                          }`}
                        >
                          {isReferee
                            ? "Trọng tài chấm trên sân"
                            : "Tự khảo sát ban đầu"}
                        </span>
                        {item.sessionDate && (
                          <time>Ngày: {item.sessionDate}</time>
                        )}
                      </div>

                      <div className="sp-history-transition">
                        <div className="sp-trans-nodes">
                          {hasOld ? (
                            <>
                              <span className="sp-node-old">
                                {skillTitle(item.oldBand)} ({formatSkillScore(item.oldScore)})
                              </span>
                              <ArrowRight size={15} />
                            </>
                          ) : (
                            <span className="sp-node-init">
                              Khởi tạo tạm thời →
                            </span>
                          )}
                          <strong className="sp-node-new">
                            {skillTitle(item.newBand)} ({formatSkillScore(item.newScore)})
                          </strong>
                        </div>

                        {delta != null && (
                          <span
                            className={`sp-delta-badge ${
                              isUp ? "is-up" : isDown ? "is-down" : "is-same"
                            }`}
                          >
                            <TrendingUp size={13} />
                            {delta > 0
                              ? `+${delta.toFixed(0)} điểm`
                              : delta < 0
                                ? `${delta.toFixed(0)} điểm`
                                : "Giữ nguyên (0đ)"}
                          </span>
                        )}
                      </div>

                      <div className="sp-history-details">
                        {item.changedByName && (
                          <span>
                            Người ghi nhận: <strong>{item.changedByName}</strong>
                          </span>
                        )}
                        {sessLabel && (
                          <span>
                            Buổi chơi: <strong>{sessLabel}</strong>
                          </span>
                        )}
                      </div>

                      {itemAssId != null && (
                        <div className="sp-history-actions">
                          <button
                            type="button"
                            className={`sp-history-view-btn ${
                              isViewingThis ? "is-active" : ""
                            }`}
                            onClick={() => setSelectedAssessmentId(itemAssId)}
                          >
                            {isViewingThis
                              ? "✓ Đang hiển thị lần đánh giá này"
                              : "Xem điểm lần đánh giá này →"}
                          </button>
                        </div>
                      )}
                    </div>
                  </article>
                );
              }}</PaginatedList>}
            </div>
          )}
        </section>
      </div>
      <SkillReviews role="player" sportId={selectedSportId} />
    </div>
  );
}
