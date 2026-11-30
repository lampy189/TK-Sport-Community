import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useRef, useState } from "react";
import { CalendarDays, ClipboardPenLine, Sprout, UserRound } from "lucide-react";
import SectionLayout from "../../components/layout/SectionLayout";
import AssignedSessionsTimetable from "../payment/AssignedSessionsTimetable";
import { workflowRequest } from "../workflowClient";
import "../workflow.css";
import "../../styles/skill-profile.css";
import "./assessment.css";
import {
  DIMENSION_ANCHORS,
  calculateCriterionFromSubSkills,
  getSliderTierInfo,
  parseSubSkillEvidence,
  serializeSubSkillEvidence,
} from "./dimensionAnchors";

const wristbandColors = [
  { name: "đỏ", color: "#d32f2f" },
  { name: "cam", color: "#f57c00" },
  { name: "vàng", color: "#efbd00" },
  { name: "xanh lá", color: "#388e3c" },
  { name: "xanh ngọc", color: "#008e9b" },
  { name: "xanh dương", color: "#2163d5" },
  { name: "tím", color: "#8043bd" },
  { name: "hồng", color: "#d43e87" },
];

function assignWristbands(sessionId, players) {
  const palette = [...wristbandColors];
  let seed = Number(sessionId) >>> 0;
  for (let index = palette.length - 1; index > 0; index--) {
    seed = (Math.imul(seed, 1664525) + 1013904223) >>> 0;
    const swap = Math.floor((seed / 2 ** 32) * (index + 1));
    [palette[index], palette[swap]] = [palette[swap], palette[index]];
  }
  const playerIds = players.map(player => player.playerId).sort((a, b) => a - b);
  return new Map(playerIds.map((id, index) => [id, palette[index % palette.length]]));
}

function previewBandFromScore(score) {
  return score == null ? null : 'B' + Math.min(5, Math.floor(score / 20) + 1);
}

// Structured observations are authoritative; legacy evidence remains the fallback.
function observation(code, mark) {
  const parsed = parseSubSkillEvidence(code, mark.evidence, mark.score);
  if (mark.score == null || mark.sliderScores?.length !== parsed.subSkillList.length) return parsed;
  const subSkillList = parsed.subSkillList.map((sk,i)=>({...sk,value10:mark.sliderScores[i]}));
  return {...parsed,hasRecordedSliders:true,subSkillList,subSkillMap:Object.fromEntries(subSkillList.map(sk=>[sk.code,sk.value10]))};
}

function startingMark(form, mark) {
  return form.startingMarks?.find((item) => item.dimensionId === mark.dimensionId);
}

export default function AssessmentPage({ dirtyRef } = {}) {
  const [sessions, setSessions] = useState([]);
  const [sessionId, setSessionId] = useState(null);
  const [weekDate, setWeekDate] = useState(null);
  const selectedSession = sessions.find(session => session.id === sessionId);
  const now = Date.now();
  const sessionHasStarted = selectedSession &&
    Date.parse(`${selectedSession.sessionDate}T${selectedSession.startTime}+07:00`) <= now;
  const deadline = selectedSession?.scoringDeadline;
  const scoringExpired = Boolean(deadline && Date.parse(deadline) < now);
  const canScore = sessionHasStarted && !scoringExpired;
  const [players, setPlayers] = useState([]);
  const [form, setForm] = useState(null);
  const [dirty, setDirty] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
  const [stage, setStage] = useState("score");
  const [confirmed, setConfirmed] = useState(false);
  const [playerContext, setPlayerContext] = useState(null);
  const formHeading = useRef(null);
  const formId = form?.id;

  useEffect(() => {
    if (formId) formHeading.current?.focus();
  }, [formId]);

  useEffect(() => {
    if (!dirty) return;
    if (dirtyRef) dirtyRef.current = true;
    const warn = (event) => {
      event.preventDefault();
      event.returnValue = "";
    };
    window.addEventListener("beforeunload", warn);
    return () => {
      if (dirtyRef) dirtyRef.current = false;
      window.removeEventListener("beforeunload", warn);
    };
  }, [dirty, dirtyRef]);

  useEffect(() => {
    let active = true;
    const refresh = () => workflowRequest("/api/v1/skill/sessions")
      .then((data) => {
        if (active) setSessions(data);
      })
      .catch((e) => {
        if (active) setError(e.message);
      });
    refresh();
    const timer = window.setInterval(refresh, 30000);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, []);

  async function run(action) {
    setBusy(true);
    setError("");
    setMessage("");
    try {
      await action();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }

  function selectSession(id) {
    setStage("score");
    setConfirmed(false);
    setSessionId(id);
    setPlayers([]);
    setForm(null);
    setDirty(false);
    setPlayerContext(null);
    if (id) {
      run(async () =>
        setPlayers(await workflowRequest(`/api/v1/skill/sessions/${id}/attendees`))
      );
    }
  }

  function open(playerId) {
    run(async () => {
      const next = await workflowRequest(
        `/api/v1/skill/sessions/${sessionId}/players/${playerId}/assessment`,
        "POST"
      );
      setForm(next);
      setStage(next.status === "published" ? "review" : "score");
      setConfirmed(false);
      setDirty(false);
      setPlayerContext(null);
    });
  }

  async function saveDraft(review = false) {
    const next = await workflowRequest(
      `/api/v1/skill/assessments/${form.id}`,
      "PUT",
      { revision: form.revision, marks: form.marks.map(m => {
        const c = form.rubric.criteria.find(c => c.id === m.dimensionId);
        return { ...m, sliderScores: sliderValues(c, m) };
      }) }
    );
    setForm(next);
    setDirty(false);
    setConfirmed(false);
    if (review) setStage("review");
    setMessage(
      review
        ? "Đã lưu phiếu. Rà soát điểm trước khi xác nhận."
        : "Đã lưu nháp. Bạn có thể mở lại phiếu để tiếp tục chấm."
    );
  }

  function setCriterionScore(criterionCode, dimensionId, score) {
    setForm((current) => ({
      ...current,
      marks: current.marks.map((mark) => mark.dimensionId === dimensionId ? {
        ...mark,
        score,
        sliderScores: null,
        evidence: parseSubSkillEvidence(criterionCode, mark.evidence, mark.score).customNote,
      } : mark),
    }));
    setDirty(true);
    setMessage("");
    setConfirmed(false);
  }
  function startingValue(assessment) {
    const attendee = players.find((p) => p.playerId === assessment.playerId);
    return attendee?.ratingStatus?.toLowerCase() === "rated"
      ? Math.max(0, Math.min(10, Math.round((assessment.currentScore ?? 0) / 10)))
      : 0;
  }

  function startingObservation(assessment, code, mark) {
    const parsed = observation(code, mark);
    if (mark.score != null) return parsed;
    const prior = startingMark(assessment, mark);
    const fallback = prior?.score == null ? startingValue(assessment) : Math.round(prior.score * 2.5);
    const subSkillList = parsed.subSkillList.map((skill, index) => ({
      ...skill,
      value10: prior?.sliderScores?.[index] ?? fallback,
    }));
    return { ...parsed, subSkillList, subSkillMap: Object.fromEntries(subSkillList.map(skill => [skill.code, skill.value10])) };
  }

  function updateSubSkillSlider(criterionCode, dimensionId, subSkillCode, newValue10) {
    const clamped = Math.min(10, Math.max(0, Math.round(Number(newValue10 ?? 0))));
    setForm((current) => ({
      ...current,
      marks: current.marks.map((m) => {
        if (m.dimensionId !== dimensionId) return m;
        const parsed = startingObservation(current, criterionCode, m);
        const nextMap = {
          ...parsed.subSkillMap,
          [subSkillCode]: clamped,
        };
        const anchor = DIMENSION_ANCHORS[criterionCode];
        const subSkills = anchor?.subSkills || [];
        const values = subSkills.map((sk) => nextMap[sk.code]);
        const calc = calculateCriterionFromSubSkills(values);
        const nextEvidence = serializeSubSkillEvidence(
          criterionCode,
          nextMap,
          parsed.customNote
        );
        return {
          ...m,
          score: calc.score0to4,
          sliderScores: values,
          evidence: nextEvidence,
        };
      }),
    }));
    setDirty(true);
    setMessage("");
    setConfirmed(false);
  }

  function updateCustomCourtNote(criterionCode, dimensionId, newNote) {
    setForm((current) => ({
      ...current,
      marks: current.marks.map((m) => {
        if (m.dimensionId !== dimensionId) return m;
        const parsed = observation(criterionCode, m);
        if (!parsed.hasRecordedSliders && m.score == null) {
          return { ...m, evidence: newNote };
        }
        const nextEvidence = serializeSubSkillEvidence(
          criterionCode,
          parsed.subSkillMap,
          newNote
        );
        return { ...m, evidence: nextEvidence };
      }),
    }));
    setDirty(true);
    setMessage("");
    setConfirmed(false);
  }

  const published = form?.status === "published";
  function sliderValues(c, m) {
    if (m.score == null) return null;
    if (m.sliderScores?.length === 4) return m.sliderScores;
    // Recalculate old drafts only when the referee saves; published results remain historical.
    const parsed = observation(c.code, m);
    return !published && parsed.hasRecordedSliders && parsed.subSkillList.length === 4
      ? parsed.subSkillList.map(sk => sk.value10) : null;
  }
  function criterionPoints(c, m) {
    if (!m || m.score == null) return null;
    const values = sliderValues(c, m);
    return values ? values.reduce((sum, v) => sum + v, 0) / 2 : m.score * c.weightPercent / 4;
  }
  const scored = form?.marks.filter((m) => m.score != null).length || 0;
  const preview =
    form?.rubric.scoringSupported && scored === form.rubric.criteria.length
      ? Math.round(form.rubric.criteria.reduce((sum, c) => sum + criterionPoints(c, form.marks.find(m => m.dimensionId === c.id)), 0))
      : null;
  const previewBand =
    preview == null ? null : `B${Math.min(5, Math.floor(preview / 20) + 1)}`;
  const liveBandLabel = previewBandFromScore(preview);
  const ready = preview != null;
  const player = players.find((p) => p.playerId === form?.playerId);
  const session = selectedSession;
  const wristbands = assignWristbands(sessionId, players);

  return (
    <SectionLayout
      title="Đánh giá kỹ năng"
    >
      <div className="workflow assessment-workspace">
        {error && (
          <p role="alert" className="workflow-error">
            {error}
          </p>
        )}
        {message && <p role="status">{message}</p>}

        <ol className="assessment-steps" aria-label="Quy trình đánh giá">
          {[
            "Chọn hồ sơ",
            "Quan sát & chấm điểm",
            "Rà soát & xác nhận",
            "Đã công bố",
          ].map((label, index) => {
            const current = published ? 3 : !form ? 0 : stage === "score" ? 1 : 2;
            return (
              <li
                key={label}
                aria-current={index === current ? "step" : undefined}
                className={index < current ? "is-done" : ""}
              >
                <span>{index < current ? "✓" : index + 1}</span>
                {label}
              </li>
            );
          })}
        </ol>

        {selectedSession ? (
          <div className="assessment-session-summary">
            <span className="assessment-session-icon"><CalendarDays size={21} aria-hidden="true" /></span>
            <div>
              <h3>{selectedSession.name === "Badminton" ? "Cầu lông" : selectedSession.name} · {selectedSession.court}</h3>
              <p>
                {selectedSession.sessionDate.split("-").reverse().join("/")} · {selectedSession.startTime.slice(0, 5)}
                {selectedSession.endTime && ` – ${selectedSession.endTime.slice(0, 5)}`}
              </p>
              {deadline && <p>Hạn chấm điểm: {new Date(deadline).toLocaleString("vi-VN", {
                timeZone: "Asia/Ho_Chi_Minh", dateStyle: "short", timeStyle: "short",
              })}</p>}
            </div>
            <button type="button" className="button button-secondary" disabled={busy || dirty} onClick={() => selectSession(null)}>
              Chọn buổi khác
            </button>
          </div>
        ) : (
          <AssignedSessionsTimetable
            sessions={sessions.map(session => ({ ...session, sessionId: session.id, sportName: session.name, courtName: session.court }))}
            weekDate={weekDate}
            onWeekDateChange={setWeekDate}
            onSelect={selectSession}
            busy={busy || dirty}
            label="Lịch đánh giá theo tuần"
            action="Chọn buổi đánh giá"
          />
        )}
        {selectedSession && !sessionHasStarted && <p role="status">Có thể chấm điểm sau khi buổi chơi bắt đầu.</p>}
        {scoringExpired && <p role="status">Đã hết hạn chấm điểm 72 giờ sau khi buổi chơi kết thúc.</p>}
        {sessionId && !busy && players.length === 0 && (
          <p>
            Chưa có người chơi đủ điều kiện: vé đã thanh toán và đã điểm danh.
          </p>
        )}
        {players.length > 0 && (
          <section className="assessment-roster" aria-labelledby="assessment-roster-title">
            <header className="assessment-roster-heading">
              <h3 id="assessment-roster-title">Người chơi đã điểm danh</h3>
              <span>{players.length} người</span>
            </header>
            <ul className="assessment-roster-list">
              {players.map(p => {
                const selected = form?.playerId === p.playerId;
                const action = p.assessmentId ? "Mở phiếu" : "Chấm điểm";
                const wristband = wristbands.get(p.playerId);
                const wristbandLabel = `Băng tay màu ${wristband.name}`;
                return (
                  <li key={p.playerId} className={selected ? "is-selected" : undefined}>
                    <div className="assessment-roster-player">
                      <span className="assessment-wristband" role="img" aria-label={wristbandLabel}
                        title={wristbandLabel} style={{ backgroundColor: wristband.color }} />
                      <strong className="assessment-roster-name">
                        {p.name}
                        {p.ratingStatus?.toLowerCase() === "provisional" && (
                          <span className="assessment-new-player" tabIndex={0} aria-label="Người mới tham gia">
                            <Sprout size={14} aria-hidden="true" />
                            <span className="assessment-new-player-tooltip" aria-hidden="true">Người mới tham gia</span>
                          </span>
                        )}
                      </strong>
                      <small>{p.band || "Chưa xếp hạng"}</small>
                    </div>
                    <span className="assessment-roster-status" data-has-form={Boolean(p.assessmentId)}>
                      {!p.profileId ? "Thiếu hồ sơ môn" : p.assessmentId ? "Có phiếu" : "Chưa chấm"}
                    </span>
                    <div className="assessment-roster-actions">
                      <button type="button" className="button button-secondary" disabled={busy}
                        aria-label={`Xem hồ sơ ${p.name}`}
                        onClick={() => run(async () => {
                          setPlayerContext(null);
                          setPlayerContext(await workflowRequest(
                            `/api/v1/skill/sessions/${sessionId}/players/${p.playerId}/context`
                          ));
                        })}>
                        <UserRound size={16} aria-hidden="true" /> Xem hồ sơ
                      </button>
                      <button type="button" className="button button-primary"
                        aria-label={`${action} ${p.name}`} aria-pressed={selected}
                        disabled={busy || dirty || !p.profileId || (!p.assessmentId && !canScore)} onClick={() => open(p.playerId)}>
                        <ClipboardPenLine size={16} aria-hidden="true" /> {action}
                      </button>
                    </div>
                  </li>
                );
              })}
            </ul>
            {playerContext && (
              <div className="assessment-player-context">
                <h4>
                  {playerContext.name} · #{playerContext.playerId}
                </h4>
                <p>
                  {playerContext.profile?.sport || session?.name} · Điểm:{" "}
                  {playerContext.profile?.currentScore ?? "Chưa có"} ·{" "}
                  {playerContext.profile?.currentBand || "Chưa xếp Band"} ·{" "}
                  {playerContext.profile?.ratingStatus?.toLowerCase() === "rated"
                    ? "Đã xác nhận"
                    : "Chưa xác nhận"}
                </p>
                <details open>
                  <summary>
                    Buổi đã tham gia ({playerContext.participation.length})
                  </summary>
                  {playerContext.participation.length ? (
                    <ul>
                      {<PaginatedList items={playerContext.participation} listItem hideShortPager>{(p) => (
                        <li key={p.sessionId}>
                          {p.sessionDate} · {p.startTime} · {p.court} · Đã điểm
                          danh
                        </li>
                      )}</PaginatedList>}
                    </ul>
                  ) : (
                    <p>Chưa có buổi tham gia trước đó.</p>
                  )}
                </details>
                <details open>
                  <summary>
                    Lịch sử điểm chính thức ({playerContext.ratings.length})
                  </summary>
                  {playerContext.ratings.length ? (
                    <ul>
                      {<PaginatedList items={playerContext.ratings} listItem hideShortPager>{(r) => (
                        <li key={r.id}>
                          {r.sessionDate} · {r.oldScore ?? "—"} /{" "}
                          {r.oldBand || "Chưa xếp hạng"} →{" "}
                          <strong>
                            {r.newScore ?? "—"} / {r.newBand}
                          </strong>{" "}
                          · {r.rubric}
                        </li>
                      )}</PaginatedList>}
                    </ul>
                  ) : (
                    <p>Chưa có kết quả chấm chính thức.</p>
                  )}
                </details>
                <button
                  className="button button-secondary"
                  onClick={() => setPlayerContext(null)}
                >
                  Đóng hồ sơ xem nhanh
                </button>
              </div>
            )}
          </section>
        )}

        {form && (
          <>
            <div className="assessment-form-banner">
              <div>
                <h3 ref={formHeading} tabIndex={-1}>
                  Phiếu #{form.id} · {player?.name}
                </h3>
                <p>
                  {session?.sessionDate} · {session?.startTime} ·{" "}
                  {session?.court} · {session?.name}
                </p>
                <p>
                  {form.rubric.name} · {form.rubric.version} ·{" "}
                  {published ? "Đã công bố" : "Bản nháp"}
                </p>
              </div>
              <div className="assessment-live-summary">
                <span>Tổng điểm</span>
                <strong>
                  {preview != null
                    ? `${preview} / 100 điểm · ${liveBandLabel}`
                    : `Đã chấm ${scored}/${form.rubric.criteria.length} tiêu chí`}
                </strong>
              </div>
            </div>

            {!published && stage === "score" && (
              <section className="assessment-protocol">
                <label>
                  Tiến độ chấm: {scored}/{form.rubric.criteria.length}
                  <progress value={scored} max={form.rubric.criteria.length} />
                </label>
              </section>
            )}

            {!form.rubric.scoringSupported && (
              <div className="workflow-error" role="alert">
                <strong>Phiếu đang bị khóa chấm điểm</strong>
                <p>
                  Hệ thống chưa bật chấm điểm cho bộ tiêu chí này. Nếu vừa cập
                  nhật ứng dụng, cần khởi động lại backend rồi tải lại phiếu.
                </p>
                <button
                  className="button button-secondary"
                  disabled={busy}
                  onClick={() =>
                    run(async () => {
                      setForm(
                        await workflowRequest(
                          `/api/v1/skill/assessments/${form.id}`
                        )
                      );
                      setDirty(false);
                    })
                  }
                >
                  Tải lại phiếu
                </button>
              </div>
            )}

            {form.rubric.version === "PK-IPTPA-DUPR-V1" && (
              <p className="assessment-rubric-note">
                Điểm Pickleball nội bộ, không phải xếp hạng DUPR chính thức.
              </p>
            )}

            <details className="assessment-summary">
              <summary>Điểm và Band</summary>
                  <div
                    className="assessment-bands"
                    aria-label="Ngưỡng điểm Band nội bộ"
                  >
                    {[
                      ["B1", "0–19"],
                      ["B2", "20–39"],
                      ["B3", "40–59"],
                      ["B4", "60–79"],
                      ["B5", "80–100"],
                    ].map(([band, range]) => (
                      <div
                        key={band}
                        className={previewBand === band ? "is-current" : ""}
                      >
                        <strong>{band}</strong>
                        <span>{range} điểm</span>
                        {previewBand === band && <small>Phiếu hiện tại</small>}
                      </div>
                    ))}
                  </div>
                  <p className="assessment-preview" role="status">
                    Đã chấm {scored}/{form.rubric.criteria.length} tiêu chí ·{" "}
                    {preview == null
                      ? "Chưa đủ quan sát để quy đổi Band"
                      : `Điểm phiếu hiện tại: ${preview}/100 · ${previewBand}`}
                    {dirty && " · Chưa lưu"}
                  </p>
              <p>
                Hồ sơ hiện tại:{" "}
                {form.currentScore == null
                  ? "Chưa có điểm"
                  : `${form.currentScore}/100`}{" "}
                · {form.currentBand || "Chưa xếp Band"}. Lưu nháp chưa thay đổi
                hồ sơ.
              </p>
            </details>

            {stage === "score" && (
              <fieldset
                className="assessment-criteria sp-questions-list"
                disabled={busy || published || !canScore}
              >
                <legend>Chấm điểm</legend>
                {form.rubric.criteria.map((c, index) => {
                  const m = form.marks.find((x) => x.dimensionId === c.id) || {
                    dimensionId: c.id,
                    score: null,
                    evidence: "",
                  };
                  const parsed = startingObservation(form, c.code, m);
                  const subSkills = parsed.subSkillList || [];
                  const isObserved = m.score != null;

                  return (
                    <section
                      className="sp-question-card assessment-criterion-card"
                      key={c.id}
                      aria-labelledby={`criterion-${c.id}`}
                    >
                      <div className="sp-question-head">
                        <div>
                          <span className="sp-q-index">
                            Tiêu chí {index + 1} / {form.rubric.criteria.length}{" "}
                            · {c.weightPercent}%
                          </span>
                          <h3 id={`criterion-${c.id}`}>
                            {c.name}
                          </h3>
                        </div>
                        <div className="sp-q-score-pill">
                          <strong>
                            {m.score == null ? "—" : `${criterionPoints(c, m)} / 20`}
                          </strong>
                          <span>
                            {m.score == null
                              ? "Chưa quan sát"
                              : "Điểm tiêu chí"}
                          </span>
                        </div>
                      </div>

                      {/* 4 THANH TRƯỢT KỸ NĂNG THÀNH PHẦN (0 - 10) */}
                      {subSkills.length > 0 && (
                        <div className="assessment-subskills-box">
                          <div className="assessment-subskills-header">
                            <strong>Kỹ năng thành phần (0–10)</strong>
                          </div>

                          <div className="assessment-sliders-grid">
                            {subSkills.map((sk, skIdx) => {
                              const currentVal = sk.value10;
                              const tierInfo = getSliderTierInfo(currentVal);
                              return (
                                <div
                                  key={sk.code}
                                  className={`assessment-slider-item ${
                                    isObserved
                                      ? tierInfo.colorClass
                                      : "is-unobserved"
                                  }`}
                                >
                                  <div className="assessment-slider-top">
                                    <div>
                                      <span className="assessment-slider-title">
                                        {index + 1}.{skIdx + 1}. {sk.name}
                                      </span>
                                      {sk.unit && (
                                        <small className="assessment-slider-unit">
                                          * Đơn vị đo: {sk.unit}
                                        </small>
                                      )}
                                    </div>
                                    <div className="assessment-slider-badges">
                                      <span
                                        className={`assessment-slider-tier-pill is-tier-${tierInfo.tierIndex}`}
                                      >
                                        {isObserved
                                          ? `${tierInfo.label} (${tierInfo.bandHint})`
                                          : "Điểm mặc định"}
                                      </span>
                                      <strong className="assessment-slider-score">
                                        {`${currentVal} / 10`}
                                      </strong>
                                    </div>
                                  </div>

                                  <div className="assessment-slider-control-row">
                                    <input
                                      type="range"
                                      min="0"
                                      max="10"
                                      step="1"
                                      value={currentVal}
                                      disabled={!form.rubric.scoringSupported}
                                      aria-label={sk.name}
                                      onChange={(e) =>
                                        updateSubSkillSlider(
                                          c.code,
                                          c.id,
                                          sk.code,
                                          e.target.value
                                        )
                                      }
                                      className="assessment-range-input"
                                    />
                                  </div>

                                  <div className="assessment-slider-ticks">
                                    {[0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map(
                                      (tick) => (
                                        <button
                                          key={tick}
                                          type="button"
                                          disabled={
                                            !form.rubric.scoringSupported
                                          }
                                          className={`assessment-tick-btn ${
                                            currentVal === tick
                                              ? "is-active-tick"
                                              : ""
                                          }`}
                                          onClick={() =>
                                            updateSubSkillSlider(
                                              c.code,
                                              c.id,
                                              sk.code,
                                              tick
                                            )
                                          }
                                        >
                                          {tick}
                                        </button>
                                      )
                                    )}
                                  </div>

                                </div>
                              );
                            })}
                          </div>
                        </div>
                      )}

                      {subSkills.length === 0 && form.rubric.scoringSupported && (
                        <div className="assessment-slider-ticks" role="group" aria-label={`Điểm ${c.name}`}>
                          {[0, 1, 2, 3, 4].map((score) => (
                            <button key={score} type="button" className={`assessment-tick-btn ${
                              score === (m.score ?? startingMark(form, m)?.score ?? Math.round(startingValue(form) / 2.5))
                                ? "is-active-tick"
                                : ""
                            }`} onClick={() => setCriterionScore(c.code, c.id, score)}>
                              {score}
                            </button>
                          ))}
                        </div>
                      )}
                      {isObserved && (
                        <button type="button" className="button button-secondary assessment-clear-score"
                          onClick={() => setCriterionScore(c.code, c.id, null)}>
                          Đặt lại tiêu chí
                        </button>
                      )}
                      {!form.rubric.scoringSupported && (
                        <p>
                          Môn/rubric này chưa hỗ trợ chấm điểm. Bạn vẫn có thể
                          lưu bằng chứng quan sát.
                        </p>
                      )}

                      <label className="assessment-evidence">
                        Nhận xét
                        <textarea
                          maxLength={800}
                          placeholder="Nhận xét quan sát"
                          value={parsed.customNote || ""}
                          onChange={(e) => updateCustomCourtNote(c.code, c.id, e.target.value)}
                        />
                      </label>
                    </section>
                  );
                })}
              </fieldset>
            )}

            {stage === "review" && (
              <section
                className="assessment-review"
                aria-labelledby="review-title"
              >
                <h3 id="review-title">
                  {published
                    ? "Biên bản đánh giá đã công bố"
                    : "Rà soát phiếu trước khi công bố"}
                </h3>
                <p>
                  Người chơi: <strong>{player?.name}</strong> · Phiếu #{form.id}{" "}
                  · {form.rubric.name}
                </p>
                <div className="assessment-table-scroll">
                  <table className="assessment-review-table">
                    <thead>
                      <tr>
                        <th scope="col">Tiêu chí</th>
                        <th scope="col">Điểm / 20</th>
                        <th scope="col">Mức tham khảo</th>
                        <th scope="col">
                          Nhận xét
                        </th>
                      </tr>
                    </thead>
                    <tbody>
                      {form.rubric.criteria.map((c) => {
                        const m = form.marks.find(
                          (item) => item.dimensionId === c.id
                        );
                        return (
                          <tr key={c.id}>
                            <th scope="row">
                              {c.name}
                              <small>Trọng số {c.weightPercent}%</small>
                            </th>
                            <td>{criterionPoints(c, m) ?? "Chưa quan sát"}</td>
                            <td>
                              {m?.score == null || !form.rubric.scoringSupported
                                ? "—"
                                : `${m.score}/4`}
                            </td>
                            <td className="assessment-evidence-text">
                              {parseSubSkillEvidence(c.code, m?.evidence, m?.score).customNote || "—"}
                            </td>
                          </tr>
                        );
                      })}
                    </tbody>
                  </table>
                </div>
                {!published && (
                  <>
                    <ul className="assessment-checklist">
                      <li>
                        {preview != null ? "✓" : "○"} Đã chấm đầy đủ các tiêu
                        chí
                      </li>
                      <li>{!dirty ? "✓" : "○"} Phiếu đã lưu trên hệ thống</li>
                    </ul>
                    <p>
                      Công bố sẽ cập nhật hồ sơ kỹ năng khi đáp ứng điều kiện
                      nghiệp vụ, lưu lịch sử và kiểm tra lại vé tương lai theo
                      Band. Phiếu đã công bố không sửa trực tiếp; điều chỉnh cần
                      Manager review.
                    </p>
                    <label className="assessment-confirm">
                      <input
                        type="checkbox"
                        checked={confirmed}
                        disabled={busy || !ready || dirty || !canScore}
                        onChange={(e) => setConfirmed(e.target.checked)}
                      />
                      Tôi đã kiểm tra người chơi và điểm từng tiêu chí; xác nhận công bố kết quả.
                    </label>
                  </>
                )}
              </section>
            )}

            <p>
              Kết quả đã lưu: {form.totalScore ?? "Chưa đủ quan sát"}{" "}
              {form.bandResult && `· ${form.bandResult}`}
            </p>
            {published && (
              <p role="status">
                Điểm chính thức trên hồ sơ: {form.currentScore} ·{" "}
                {form.currentBand} · Rated
              </p>
            )}
            {!published && (
              <div className="workflow-actions">
                {stage === "score" && (
                  <>
                    <button
                      className="button button-secondary"
                      disabled={busy || !canScore}
                      onClick={() => run(() => saveDraft())}
                    >
                      Lưu nháp
                    </button>
                    <button
                      className="button button-primary"
                      disabled={busy || preview == null || !canScore}
                      onClick={() => run(() => saveDraft(true))}
                    >
                      Lưu và rà soát phiếu
                    </button>
                  </>
                )}
                {stage === "review" && (
                  <>
                    <button
                      className="button button-secondary"
                      disabled={busy}
                      onClick={() => {
                        setStage("score");
                        setConfirmed(false);
                      }}
                    >
                      Quay lại chỉnh sửa
                    </button>
                    <button
                      className="button button-primary"
                      disabled={
                        busy ||
                        !canScore ||
                        !confirmed ||
                        !ready ||
                        dirty ||
                        form.totalScore == null
                      }
                      onClick={() =>
                        run(async () => {
                          setForm(
                            await workflowRequest(
                              `/api/v1/skill/assessments/${form.id}/publish`,
                              "POST",
                              {
                                revision: form.revision,
                                expectedScore: form.currentScore,
                                expectedBand: form.currentBand,
                              }
                            )
                          );
                          setConfirmed(false);
                          setMessage(
                            "Đã công bố điểm. Người chơi có thể xem kết quả chính thức trong Hồ sơ kỹ năng."
                          );
                        })
                      }
                    >
                      {busy ? "Đang xử lý…" : "Xác nhận công bố"}
                    </button>
                  </>
                )}
                <button
                  className="button button-secondary"
                  disabled={busy}
                  onClick={() =>
                    run(async () => {
                      if (
                        dirty &&
                        !window.confirm(
                          "Bỏ các thay đổi chưa lưu và tải lại bản đã lưu?"
                        )
                      )
                        return;
                      const next = await workflowRequest(
                        `/api/v1/skill/assessments/${form.id}`
                      );
                      setForm(next);
                      setDirty(false);
                      setConfirmed(false);
                      setStage(next.status === "published" ? "review" : "score");
                    })
                  }
                >
                  Tải lại bản đã lưu
                </button>
              </div>
            )}
            {!published && canScore && preview == null && (
              <p role="status">
                Cần chấm đủ {form.rubric.criteria.length} tiêu chí để chuyển
                sang rà soát. Có thể lưu nháp và tiếp tục quan sát.
              </p>
            )}
            {dirty && (
              <p>
                Phiếu có thay đổi chưa lưu. Lưu trước khi công bố hoặc chọn
                người chơi khác.
              </p>
            )}
          </>
        )}
      </div>
    </SectionLayout>
  );
}
