import { formatSkillScore, skillTitle } from "../../config/skillScale";
import { matchesText } from '../../components/ui/managerUiState';
import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useState } from "react";
import { workflowRequest } from "../workflowClient";
import "../workflow.css";
import "./skill-reviews.css";

const base = "/api/v1/skill-reviews";
const labels = { Pending: "Chờ xử lý", UnderReview: "Đang xem xét", Kept: "Giữ nguyên điểm", Corrected: "Đã điều chỉnh điểm" };

function ReasonForm({ label, onSubmit, children }) {
  const [reason, setReason] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  return <form onSubmit={async e => {
    e.preventDefault(); if (busy || !reason.trim()) return; setBusy(true); setError("");
    try { await onSubmit(reason.trim()); setReason(""); } catch (err) { setError(err.message); } finally { setBusy(false); }
  }}>
    <label>Lý do / nhận xét<textarea required maxLength={2000} value={reason} onChange={e => setReason(e.target.value)} /></label>
    {children}
    {error && <p role="alert">{error}</p>}
    <button className="button button-primary" disabled={busy || !reason.trim()}>{busy ? "Đang lưu…" : label}</button>
  </form>;
}

function Decision({ row, role, reload }) {
  const [choice, setChoice] = useState("keep");
  const [score, setScore] = useState("");
  if (!["Pending", "UnderReview"].includes(row.status)) return null;
  if (role === "referee") return <ReasonForm label="Gửi nhận xét nội bộ" onSubmit={async reason => {
    await workflowRequest(`${base}/appeals/${row.id}/review`, "POST", { reason }); await reload();
  }} />;
  if (role !== "manager") return null;
  if (row.status === "Pending") return <p>Chờ Trọng tài ghi nhận ý kiến review trước khi quyết định.</p>;
  return <ReasonForm label="Phê duyệt kết quả" onSubmit={async reason => {
    await workflowRequest(`${base}/appeals/${row.id}/decision`, "POST", { reason, correct: choice === "correct", score: choice === "correct" ? Number(score) : null, expectedHistoryId: row.expectedHistoryId }); await reload();
  }}><label>Quyết định<select value={choice} onChange={e => setChoice(e.target.value)}><option value="keep">Giữ nguyên điểm</option><option value="correct">Điều chỉnh điểm</option></select></label>
    {choice === "correct" && <label>Điểm điều chỉnh (0–100)<input type="number" min="0" max="100" step="1" required value={score} onChange={e => setScore(e.target.value)} /></label>}
  </ReasonForm>;
}

export default function SkillReviews({ role, sportId, openOnly = false }) {
  return <ReviewList key={`${role}-${sportId}`} role={role} sportId={sportId} openOnly={openOnly} />;
}

function ReviewList({ role, sportId, openOnly }) {
  const [query,setQuery] = useState(''), [statusFilter,setStatusFilter] = useState('');
  const [rows, setRows] = useState([]);
  const [results, setResults] = useState([]);
  const [selected, setSelected] = useState("");
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  async function reload() { setRows(await workflowRequest(`${base}/appeals`)); }
  useEffect(() => {
    let active = true;
    Promise.all([workflowRequest(`${base}/appeals`), role === "player" && sportId
      ? workflowRequest(`/api/v1/skill/my-results?sportId=${sportId}`) : Promise.resolve([])])
      .then(([items, history]) => { if (active) { setRows(items); setResults(history.filter((r, i) => history.findIndex(h => h.assessmentId === r.assessmentId) === i)); } })
      .catch(err => { if (active) setError(err.message); }).finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, [role, sportId]);
  const displayed = rows.filter(row => (!openOnly || ['Pending','UnderReview'].includes(row.status)) && (role!=='manager' || (matchesText(row.player,query)&&(!statusFilter||row.status===statusFilter))));
  return <section className="workflow-page skill-reviews">
    <h2>{openOnly ? "Yêu cầu xem xét lại điểm" : "Khiếu nại đánh giá"}</h2>
    {role==='manager'&&<div className="manager-filters"><label>Tìm người chơi<input type="search" value={query} onChange={e=>setQuery(e.target.value)} placeholder="Tên người chơi…"/></label><label>Trạng thái xử lý<select value={statusFilter} onChange={e=>setStatusFilter(e.target.value)}><option value="">Tất cả trạng thái</option>{[...new Set(rows.map(r=>r.status))].map(s=><option key={s} value={s}>{labels[s]||s}</option>)}</select></label></div>}
    {loading ? <p role="status">Đang tải…</p> : error ? <p role="alert">{error}</p> : <>
      {(role !== 'manager' || error) && <button className="button button-secondary" onClick={() => reload().catch(err => setError(err.message))}>Tải lại danh sách</button>}
      {role === "player" && (results.length ? <>
        <label>Kết quả muốn khiếu nại<select value={selected} onChange={e => setSelected(e.target.value)}><option value="">Chọn kết quả đã công bố</option>
          {results.map(r => <option key={r.id} value={r.assessmentId}>Kết quả #{r.id} — {formatSkillScore(r.score)} · {skillTitle(r.band)}</option>)}</select></label>
        {selected && <ReasonForm key={selected} label="Gửi khiếu nại" onSubmit={async reason => {
          await workflowRequest(`${base}/assessments/${selected}/appeals`, "POST", { reason }); await reload(); setSelected("");
        }} />}
      </> : <p>Chưa có kết quả Trọng tài đã công bố cho môn này để khiếu nại.</p>)}
      {!displayed.length && <p>Chưa có yêu cầu.</p>}
      {<PaginatedList items={displayed}>{row => <article className="detail-card" key={row.id}>
        <h3>#{row.id} · {row.player} · {row.sport}</h3><p><strong>{labels[row.status] || row.status}</strong></p>
        <p>Kết quả bị khiếu nại: {formatSkillScore(row.disputedScore)} · {skillTitle(row.disputedBand)} · Hiện tại: {formatSkillScore(row.currentScore)} · {skillTitle(row.currentBand)}</p>
        {row.reason && <p>{row.reason}</p>}
        {row.events?.map((event, i) => <p key={i}><time>{new Date(event.at).toLocaleString("vi-VN")}</time> · {labels[event.status] || event.status}: {event.reason}</p>)}
        {row.history?.length > 0 && <details><summary>Lịch sử kết quả</summary>{row.history.map(h => <p key={h.id}>#{h.id}: {formatSkillScore(h.oldScore)} · {skillTitle(h.oldBand)} → {formatSkillScore(h.newScore)} · {skillTitle(h.newBand)}</p>)}</details>}
        {role !== "player" && row.evidence && <details><summary>Bằng chứng chấm điểm (nội bộ)</summary>{(row.evidence.Marks || []).map(m => <p key={m.DimensionId}>Tiêu chí #{m.DimensionId}: {m.Score ?? "Chưa quan sát"} — {m.Evidence || "Chưa có ghi chú"}</p>)}</details>}
        <Decision row={row} role={role} reload={reload} />
      </article>}</PaginatedList>}
    </>}
  </section>;
}
