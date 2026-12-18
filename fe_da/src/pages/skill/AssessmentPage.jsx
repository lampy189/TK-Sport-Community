import { formatSkillScore, overallSkillLevel, skillScore, skillTitle } from "../../config/skillScale";
import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useRef, useState } from "react";
import { ArrowLeft, CalendarDays, ClipboardPenLine, Sprout, UserRound } from "lucide-react";
import SectionLayout from "../../components/layout/SectionLayout";
import AssignedSessionsTimetable from "../payment/AssignedSessionsTimetable";
import { workflowRequest } from "../workflowClient";
import "../workflow.css";
import "./assessment.css";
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
  const [overallScore, setOverallScore] = useState(null);
  const [comment, setComment] = useState("");
  const [dirty, setDirty] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [message, setMessage] = useState("");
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
        if (!active) return;
        setSessions(data);
        setError(current => current?.source === "action" ? current : null);
      })
      .catch((e) => {
        if (active) setError(current => current?.source === "action" ? current : { source: "sessions", message: e.message });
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
      setError({ source: "action", message: e.message });
    } finally {
      setBusy(false);
    }
  }

  function selectSession(id) {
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
      updateForm(next);
      setPlayers(current => current.map(player => player.playerId === playerId
        ? { ...player, assessmentId: next.id }
        : player));
      setPlayerContext(null);
    });
  }

  function updateForm(next) {
    setForm(next);
    setOverallScore(skillScore(next.totalScore));
    setComment(next.comment ?? "");
    setDirty(false);
  }

  function closeForm() {
    if (dirty && !window.confirm("Bỏ các thay đổi chưa lưu?")) return;
    setForm(null);
    setDirty(false);
    setError("");
    setMessage("");
  }

  function changeScore(value) {
    setOverallScore(Number(value));
    setDirty(true);
    setMessage("");
  }

  async function saveDraft() {
    const next = await workflowRequest(
      `/api/v1/skill/assessments/${form.id}`, "PUT",
      { revision: form.revision, overallScore, comment }
    );
    updateForm(next);
    return next;
  }

  async function publish() {
    const saved = dirty ? await saveDraft() : form;
    const next = await workflowRequest(
      `/api/v1/skill/assessments/${saved.id}/publish`, "POST",
      { revision: saved.revision, expectedScore: form.currentScore, expectedBand: form.currentBand }
    );
    updateForm(next);
    setPlayers(current => current.map(player => player.playerId === next.playerId
      ? { ...player, band: next.currentBand }
      : player));
    setMessage("Đã công bố điểm.");
  }

  const published = form?.status === "published";
  const scoreLevel = overallSkillLevel(overallScore);
  const player = players.find((p) => p.playerId === form?.playerId);

  const wristbands = assignWristbands(sessionId, players);

  return (
    <SectionLayout
      title="Đánh giá kỹ năng"
    >
      <div className={`workflow assessment-workspace${form ? " is-scoring" : ""}`}>
        {error?.message && (
          <p role="alert" className="workflow-error">
            {error.message}
          </p>
        )}
        {message && <p role="status">{message}</p>}

        {!form && (selectedSession ? (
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
            sessions={sessions.map(session => ({ ...session, sessionId: session.id, sportName: session.name, courtName: session.court, assignmentLabel: session.assessmentRequestCount + " yêu cầu chấm trình" }))}
            weekDate={weekDate}
            onWeekDateChange={setWeekDate}
            onSelect={selectSession}
            busy={busy || dirty}
            label="Lịch đánh giá theo tuần"
            action="Chọn buổi đánh giá"
          />
        ))}
        {selectedSession && !sessionHasStarted && <p role="status">Có thể chấm điểm sau khi buổi chơi bắt đầu.</p>}
        {scoringExpired && <p role="status">Đã hết hạn chấm điểm 72 giờ sau khi buổi chơi kết thúc.</p>}
        {!form && sessionId && !busy && players.length === 0 && (
          <p>
            Chưa có người đăng ký chấm trình đã thanh toán và điểm danh.
          </p>
        )}
        {!form && players.length > 0 && (
          <section className="assessment-roster" aria-labelledby="assessment-roster-title">
            <header className="assessment-roster-heading">
              <h3 id="assessment-roster-title">Người đăng ký chấm trình đã điểm danh</h3>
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
                      <small>{skillTitle(p.band)}</small>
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
                  {playerContext.profile?.sport || selectedSession?.name} · Điểm:{" "}
                  {formatSkillScore(playerContext.profile?.currentScore)} ·{" "}
                  {skillTitle(playerContext.profile?.currentBand)} ·{" "}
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
                          {r.sessionDate} · {formatSkillScore(r.oldScore)} ·{" "}
                          {skillTitle(r.oldBand)} →{" "}
                          <strong>
                            {formatSkillScore(r.newScore)} · {skillTitle(r.newBand)}
                          </strong>{" "}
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
          <section className="assessment-overall" aria-labelledby="assessment-form-title">
            <button type="button" className="button button-secondary assessment-back" disabled={busy} onClick={closeForm}>
              <ArrowLeft size={16} aria-hidden="true" /> Danh sách người chơi
            </button>
            <div className="assessment-score-card">
              <header className="assessment-score-heading">
                <div className="assessment-score-player">
                  <span className="assessment-score-avatar" aria-hidden="true">
                    {player?.name?.trim().charAt(0).toLocaleUpperCase("vi-VN")}
                    {player?.avatarUrl && <img src={player.avatarUrl} alt="" onError={event => { event.currentTarget.hidden = true; }} />}
                  </span>
                  <div>
                    <h3 id="assessment-form-title" ref={formHeading} tabIndex={-1}>{player?.name}</h3>
                    <p>{selectedSession?.name === "Badminton" ? "Cầu lông" : selectedSession?.name} · {selectedSession?.court}{published && " · Đã công bố"}</p>
                  </div>
                </div>
                <p className="assessment-score-value" aria-live="polite">
                  {scoreLevel ? <><strong>{overallScore}/10</strong><span>{scoreLevel.title}</span></> : "Chưa chấm"}
                </p>
              </header>
              {published ? (
                comment && <div className="assessment-published-comment"><strong>Nhận xét của trọng tài</strong><p>{comment}</p></div>
              ) : (
                <>
                  <div className="assessment-score-control">
                    <label htmlFor="referee-score">Điểm (1–10)</label>
                    <input id="referee-score" type="range" min="1" max="10" step="1" value={overallScore ?? 5}
                      aria-valuetext={scoreLevel ? `${overallScore}/10, ${scoreLevel.title}` : "Chưa chấm"}
                      disabled={busy || !canScore}
                      onChange={event => changeScore(event.currentTarget.value)}
                      onClick={event => { if (overallScore == null) changeScore(event.currentTarget.value); }} />
                    <div className="assessment-score-scale" aria-hidden="true"><span>1 · Yếu</span><span>10 · Tốt</span></div>
                  </div>
                  <label className="assessment-comment">
                    <span>Nhận xét <small>(tùy chọn)</small></span>
                    <textarea rows={3} maxLength={1000} value={comment} disabled={busy || !canScore}
                      aria-describedby="referee-comment-hint" onChange={event => {
                        setComment(event.target.value);
                        setDirty(true);
                        setMessage("");
                      }} />
                    <small id="referee-comment-hint">Người chơi sẽ thấy nhận xét khi điểm được công bố.</small>
                  </label>
                  <div className="workflow-actions">
                    <button type="button" className="button button-secondary" disabled={busy || !canScore || !scoreLevel || !dirty}
                      onClick={() => run(async () => {
                        await saveDraft();
                        setMessage("Đã lưu nháp.");
                      })}>Lưu nháp</button>
                    <button type="button" className="button button-primary" disabled={busy || !canScore || !scoreLevel}
                      onClick={() => run(publish)}>Công bố điểm</button>
                  </div>
                </>
              )}
            </div>
          </section>
        )}
      </div>
    </SectionLayout>
  );
}
