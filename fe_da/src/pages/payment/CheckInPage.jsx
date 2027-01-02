import { skillTitle } from "../../config/skillScale";
import { ManagerList } from '../../components/ui/ManagerUI';
import { displayDate, sportLabel } from '../../components/ui/managerUiState';
import { useEffect, useMemo, useRef, useState } from 'react';
import { paymentClient } from './paymentClient';
import { Camera, Upload, ScanLine, Ticket, UserRound, MapPin, CalendarDays, CircleCheck, ArrowLeft, ArrowRight, LoaderCircle, AlertCircle, Bell } from 'lucide-react';
import SectionLayout from '../../components/layout/SectionLayout';
import AssignedSessionsTimetable from './AssignedSessionsTimetable';
import { LateEntryManagement } from '../late-entry/LateEntrySales';
import './payment.css';
import './checkin.css';
import { canCheckIn, hasEnded, sessionScheduleLabel, venueToday } from '../sessions/sessionTime';

function SessionConditionBadge({ code }) {
  if (code === 'ready') return <span className="payment-badge confirmed">Sẵn sàng</span>;
  if (code === 'completed') return <span className="payment-badge failed">Đã kết thúc</span>;
  return <span className="payment-badge pending">Chưa phù hợp</span>;
}

export default function CheckInPage({ managerOnly = false }) {
  const [now, setNow] = useState(Date.now);
  useEffect(() => { const timer = setInterval(() => setNow(Date.now()), managerOnly ? 1000 : 30000); return () => clearInterval(timer); }, [managerOnly]);
  const [code, setCode] = useState('');
  const [ticket, setTicket] = useState(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);
  const [scanning, setScanning] = useState(false);
  const [verified, setVerified] = useState(false);
  const [sessions, setSessions] = useState([]);
  const [roster, setRoster] = useState([]);
  const [loadingRoster, setLoadingRoster] = useState(false);
  const [remindingTicketId, setRemindingTicketId] = useState(null);
  const [reminderError, setReminderError] = useState(null);
  const [selectedSessionId, setSelectedSessionId] = useState(null);
  const [loadingSessions, setLoadingSessions] = useState(true);
  const [weekDate, setWeekDate] = useState(null);
  const video = useRef(null);
  const controls = useRef(null);
  const generation = useRef(0);
  const rosterRequest = useRef(0);
  const busyRef = useRef(false);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const data = await paymentClient.getAssignedSessions();
        if (!active) return;
        setSessions(data || []);
      } catch (e) {
        if (active) setError(e.message);
      } finally {
        if (active) setLoadingSessions(false);
      }
    })();
    return () => {
      active = false;
      generation.current += 1;
      rosterRequest.current += 1;
      controls.current?.stop();
    };
  }, []);

  const selectedSession = useMemo(
    () => sessions.find((session) => session.sessionId === selectedSessionId) ?? null,
    [sessions, selectedSessionId],
  );

  function stop() {
    generation.current += 1;
    controls.current?.stop();
    controls.current = null;
    setScanning(false);
  }

  async function selectSession(sessionId) {
    if (busyRef.current) return;
    if (managerOnly && sessionId && !canCheckIn(sessions.find(session => session.sessionId === sessionId))) {
      setError('Buổi chưa bắt đầu hoặc đã kết thúc, không thể mở điểm danh.');
      return;
    }
    stop();
    const request = ++rosterRequest.current;
    setSelectedSessionId(sessionId);
    setRoster([]);
    setReminderError(null);
    setCode('');
    setTicket(null);
    setVerified(false);
    setError('');
    setLoadingRoster(Boolean(sessionId));
    if (!sessionId) return;
    try {
      const players = await paymentClient.getSessionRoster(sessionId);
      if (request === rosterRequest.current) setRoster(players);
    } catch (e) {
      if (request === rosterRequest.current) setError(e.message);
    } finally {
      if (request === rosterRequest.current) setLoadingRoster(false);
    }
  }

  function requireSelectedSession() {
    if (!selectedSession || (managerOnly && !canCheckIn(selectedSession))) {
      setError('Chọn một buổi được phân công trước khi điểm danh người chơi.');
      return false;
    }
    return true;
  }

  async function inspect(value) {
    if (!requireSelectedSession()) return;
    if (busyRef.current) return;
    busyRef.current = true;
    setBusy(true);
    setError('');
    setTicket(null);
    setVerified(false);
    try {
      setTicket(await paymentClient.inspectTicket(value, selectedSessionId));
    } catch (e) {
      setError(e.message);
    } finally {
      busyRef.current = false;
      setBusy(false);
    }
  }

  async function scan() {
    if (!requireSelectedSession()) return;
    stop();
    setError('');
    setTicket(null);
    setVerified(false);
    setScanning(true);
    const current = generation.current;
    try {
      if (!navigator.mediaDevices?.getUserMedia) throw new Error('Camera cần HTTPS hoặc localhost. Bạn có thể tải ảnh QR hoặc nhập mã vé.');
      const { BrowserQRCodeReader } = await import('@zxing/browser');
      if (current !== generation.current) return;
      const reader = new BrowserQRCodeReader();
      let found = false;
      const scanner = await reader.decodeFromConstraints({ video: { facingMode: { ideal: 'environment' } }, audio: false }, video.current, (result, _error, scannerControls) => {
        if (!result || found || current !== generation.current) return;
        found = true;
        scannerControls.stop();
        stop();
        setCode(result.getText());
        void inspect(result.getText());
      });
      if (current !== generation.current) scanner.stop(); else controls.current = scanner;
    } catch (e) {
      if (current === generation.current) {
        stop();
        setError(e.name === 'NotAllowedError' ? 'Chưa được cấp quyền camera. Hãy cho phép camera, tải ảnh QR hoặc nhập mã vé.' : e.message);
      }
    }
  }

  async function upload(file) {
    if (!file || busyRef.current || !requireSelectedSession()) return;
    stop();
    setError('');
    setTicket(null);
    setVerified(false);
    busyRef.current = true;
    setBusy(true);
    const current = generation.current;
    const url = URL.createObjectURL(file);
    let decoded;
    try {
      const { BrowserQRCodeReader } = await import('@zxing/browser');
      const result = await new BrowserQRCodeReader().decodeFromImageUrl(url);
      decoded = result.getText();
    } catch {
      if (current === generation.current) setError('Không đọc được QR trong ảnh. Hãy chọn ảnh rõ nét hoặc nhập mã vé.');
    } finally {
      URL.revokeObjectURL(url);
      busyRef.current = false;
      setBusy(false);
    }
    if (decoded && current === generation.current) {
      setCode(decoded);
      await inspect(decoded);
    }
  }

  async function confirm() {
    if (!requireSelectedSession() || busyRef.current || !ticket || !verified) return;
    busyRef.current = true;
    setBusy(true);
    setError('');
    try {
      setTicket(await paymentClient.checkIn(ticket.ticketCode, selectedSessionId, ticket.ticketId));
      setRoster(await paymentClient.getSessionRoster(selectedSessionId));
    } catch (e) {
      setTicket(null);
      setVerified(false);
      setError(e.message);
    } finally {
      busyRef.current = false;
      setBusy(false);
    }
  }
  const displayedSessions = managerOnly ? sessions.filter(session => !hasEnded(session, now)) : sessions;
  const sessionOpen = selectedSession && (!managerOnly || canCheckIn(selectedSession, now));
  const canSendReminder = !managerOnly && selectedSession?.sessionDate === venueToday(now)
    && ['open', 'published', 'closed', 'ongoing'].includes(selectedSession.sessionStatus?.toLowerCase())
    && !hasEnded(selectedSession, now);

  async function remindPlayer(ticketId) {
    if (!canSendReminder || remindingTicketId !== null) return;
    setRemindingTicketId(ticketId);
    setReminderError(null);
    try {
      await paymentClient.sendCheckInReminder(selectedSessionId, ticketId);
      setRoster(players => players.map(player => player.ticketId === ticketId ? { ...player, reminderSent: true } : player));
    } catch (e) {
      setReminderError({ ticketId, message: e.message });
    } finally {
      setRemindingTicketId(null);
    }
  }
  useEffect(() => {
    if (managerOnly && !sessionOpen) {
      generation.current += 1;
      controls.current?.stop();
      controls.current = null;
    }
  }, [managerOnly, sessionOpen]);
  const step = ticket?.checkedIn ? 3 : ticket ? 2 : 1;
  const date = ticket?.sessionDate?.split('-').reverse().join('/');
  return (
    <SectionLayout className="checkin-workspace" title="Điểm danh vào sân"
      description="Kiểm tra vé và đối chiếu người chơi trước khi xác nhận vào sân.">
      {managerOnly && <LateEntryManagement role="manager" />}

      <ol className="checkin-steps" aria-label="Quy trình điểm danh">
        {['Kiểm tra vé', 'Đối chiếu người chơi', 'Xác nhận vào sân'].map((label, index) => (
          <li key={label} className={step >= index + 1 ? 'is-active' : ''} aria-current={step === index + 1 ? 'step' : undefined}>
            <span>{step > index + 1 ? <CircleCheck size={16} aria-hidden="true" /> : index + 1}</span>{label}
          </li>
        ))}
      </ol>
      {error && <div role="alert" className="checkin-alert"><AlertCircle size={20} aria-hidden="true" /><p>{error}</p></div>}
      <section className="checkin-panel checkin-sessions" aria-labelledby="checkin-sessions-title">
        <div className="checkin-panel-heading"><span className="checkin-icon"><CalendarDays size={22} aria-hidden="true" /></span>
          <div><h3 id="checkin-sessions-title">Buổi được phân công</h3><p>Chọn buổi trước khi điểm danh người chơi.</p></div>
        </div>
        {selectedSession ? <div className="selected-session-summary">
          <strong>{selectedSession.sportName} · {selectedSession.courtName}</strong>
          <p>{managerOnly ? displayDate(selectedSession.sessionDate) : selectedSession.sessionDate} · {selectedSession.startTime} – {selectedSession.endTime}</p>
          <p>{managerOnly
            ? (sessionOpen ? selectedSession.conditionMessage : 'Buổi hiện không thể điểm danh. Hãy chọn buổi khác.')
            : sessionScheduleLabel(selectedSession, now) || selectedSession.conditionMessage}</p>
          <button type="button" className="button button-secondary" disabled={busy} onClick={() => selectSession(null)}>
            <ArrowLeft size={18} aria-hidden="true" />Chọn buổi khác
          </button>
        </div> : loadingSessions ? <p>Đang tải danh sách buổi được phân công…</p>
          : !managerOnly ? <AssignedSessionsTimetable sessions={sessions} weekDate={weekDate} now={now}
              onWeekDateChange={setWeekDate} onSelect={selectSession} busy={busy} />
          : displayedSessions.length === 0 ? <p>Hiện chưa có buổi nào được giao cho bạn.</p>
          : <div className="session-list">
            {<ManagerList items={displayedSessions}>{session => (
              <button key={session.sessionId} type="button"
                className={`session-option ${selectedSessionId === session.sessionId ? 'selected' : ''}`}
                aria-pressed={selectedSessionId === session.sessionId}
                disabled={busy || session.wholeCourt || (managerOnly && !canCheckIn(session, now))}
                onClick={() => selectSession(session.sessionId)}>
                <div className="session-option-header"><strong>{managerOnly ? sportLabel(session.sportName) : session.sportName}</strong><SessionConditionBadge code={managerOnly ? (canCheckIn(session, now) ? 'ready' : 'not_ready') : session.conditionCode} /></div>
                <span>{session.courtName} · {session.venueName}</span>
                <small>{managerOnly ? displayDate(session.sessionDate) : session.sessionDate} · {session.startTime} – {session.endTime}</small>
                <small>{session.conditionMessage}</small>
                <strong>{session.wholeCourt ? 'Thuê riêng · Không điểm danh' : managerOnly && !canCheckIn(session, now) ? 'Chưa thể điểm danh' : 'Mở điểm danh →'}</strong>
              </button>
            )}</ManagerList>}
          </div>}
      </section>
      {sessionOpen && <section className="checkin-panel checkin-roster" aria-labelledby="checkin-roster-title" aria-busy={loadingRoster}>
        <div className="checkin-panel-heading"><span className="checkin-icon"><UserRound size={22} aria-hidden="true" /></span>
          <div><h3 id="checkin-roster-title">Người chơi của buổi</h3>
            {roster.length > 0 && <p>{roster.filter(player => player.checkedIn).length}/{roster.length} người đã điểm danh</p>}
          </div>
        </div>
        {loadingRoster ? <p role="status">Đang tải danh sách người chơi…</p> : roster.length === 0 ? <p>Chưa có vé hợp lệ trong buổi này.</p> : <div className="checkin-roster-list">
          {<ManagerList items={roster}>{player => <div className="checkin-roster-row" key={player.ticketId}>
            <div className="checkin-roster-player"><strong>{player.fullName}</strong><span>{player.groupGuest ? 'Vé nhóm' : skillTitle(player.currentBand)}{!player.groupGuest && player.isProvisional ? ' · Chưa xác nhận' : ''}</span></div>
            <div className="checkin-roster-actions">
              <span className={`checkin-roster-status ${player.checkedIn ? 'is-checked' : ''}`}>{player.checkedIn ? 'Đã điểm danh' : 'Chưa điểm danh'}</span>
              {!managerOnly && !player.groupGuest && !player.checkedIn && (player.reminderSent
                ? <small role="status">Đã gửi nhắc</small>
                : canSendReminder && <button type="button" className="button button-secondary checkin-remind-button"
                    aria-label={`Nhắc điểm danh cho ${player.fullName}`} disabled={remindingTicketId !== null}
                    onClick={() => remindPlayer(player.ticketId)}>
                    <Bell size={15} aria-hidden="true" />{remindingTicketId === player.ticketId ? 'Đang gửi…' : 'Nhắc điểm danh'}
                  </button>)}
            </div>
            {reminderError?.ticketId === player.ticketId && <p className="checkin-reminder-error" role="alert">{reminderError.message}</p>}
          </div>}</ManagerList>}
        </div>}
      </section>}
      {sessionOpen && <div className="checkin-grid">
        <section className="checkin-panel" aria-labelledby="checkin-scan-title">
          <div className="checkin-panel-heading"><span className="checkin-icon"><ScanLine size={22} aria-hidden="true" /></span>
            <div><h3 id="checkin-scan-title">Quét vé người chơi</h3><p>Sử dụng mã QR hoặc mã vé đã được cấp.</p></div>
          </div>
          <div className={`checkin-viewfinder ${scanning ? 'is-scanning' : ''}`}>
            <video ref={video} hidden={!scanning} muted playsInline aria-label="Camera quét QR" />
            {!scanning && <div className="checkin-camera-placeholder"><ScanLine size={48} strokeWidth={1.3} aria-hidden="true" />
              <strong>Sẵn sàng quét mã QR</strong><p>Đưa mã trên vé vào giữa khung hình.</p></div>}
          </div>
          <div className="checkin-scan-actions">
            <button type="button" className="button button-primary" disabled={busy || !selectedSession} onClick={scanning ? stop : scan}>
              <Camera size={18} aria-hidden="true" />{scanning ? 'Dừng camera' : 'Mở camera'}</button>
            <label className={`button button-secondary checkin-upload ${busy || scanning || !selectedSession ? 'is-disabled' : ''}`}>
              <Upload size={18} aria-hidden="true" />Tải ảnh QR
              <input type="file" aria-label="Tải ảnh mã QR của vé" accept="image/*" disabled={busy || scanning || !selectedSession}
                onChange={e => { void upload(e.target.files?.[0]); e.target.value = ''; }} />
            </label>
          </div>
          <div className="checkin-divider"><span>hoặc nhập mã vé</span></div>
          <form className="checkin-code-form" onSubmit={e => { e.preventDefault(); stop(); void inspect(code.trim()); }}>
            <label htmlFor="checkin-code">Mã vé</label>
            <input id="checkin-code" autoComplete="off" spellCheck={false} required maxLength={100} value={code}
              placeholder="Nhập mã trên vé người chơi" disabled={busy || scanning || !selectedSession}
              onChange={e => { setCode(e.target.value); setTicket(null); setVerified(false); }} />
            <button className="button button-secondary" disabled={busy || scanning || !selectedSession || !code.trim()}>
              {busy ? <LoaderCircle className="checkin-spinner" size={18} aria-hidden="true" /> : <Ticket size={18} aria-hidden="true" />}
              {busy ? 'Đang xử lý…' : 'Kiểm tra vé'}</button>
          </form>
        </section>
        <section className="checkin-panel checkin-result" aria-labelledby="checkin-result-title" aria-busy={busy}>
          <div className="checkin-panel-heading"><span className="checkin-icon"><UserRound size={22} aria-hidden="true" /></span>
            <div><h3 id="checkin-result-title">Thông tin vào sân</h3><p>Đối chiếu thông tin với người đang có mặt.</p></div>
          </div>
          <div aria-live="polite" className="checkin-result-body">
            {busy ? <div className="checkin-empty" role="status"><LoaderCircle size={32} className="checkin-spinner" aria-hidden="true" />
              <h4>Đang xử lý vé</h4><p>Vui lòng đợi trong giây lát.</p></div> : ticket ? <>
              <span className={`checkin-status ${ticket.checkedIn ? 'is-complete' : ''}`}><CircleCheck size={15} aria-hidden="true" />
                {ticket.checkedIn ? 'Đã điểm danh' : 'Vé hợp lệ · Chưa điểm danh'}</span>
              {ticket.groupSeats?.length > 1 ? <label className="checkin-player">Người vào sân{" "}
                <select value={ticket.ticketId} onChange={event => {
                  const seat = ticket.groupSeats.find(item => item.ticketId === Number(event.target.value));
                  setTicket(current => ({ ...current, ...seat }));
                  setVerified(false);
                }}>
                  {ticket.groupSeats.map(seat => <option key={seat.ticketId} value={seat.ticketId}>{seat.holderName}</option>)}
                </select>
              </label> : <h4 className="checkin-player">{ticket.holderName}</h4>}
              <dl className="checkin-details">
                <div><dt><MapPin size={16} aria-hidden="true" />Sân chơi</dt><dd>{ticket.courtName}<span>{ticket.sportName}</span></dd></div>
                <div><dt><CalendarDays size={16} aria-hidden="true" />Thời gian</dt><dd>{date}<span>{ticket.startTime?.slice(0, 5)} – {ticket.endTime?.slice(0, 5)}</span></dd></div>
                <div><dt><Ticket size={16} aria-hidden="true" />Mã vé</dt><dd><code>{ticket.ticketCode}</code></dd></div>
              </dl>
              {ticket.remainingAdmissions != null && <p>Vé nhóm · Còn {ticket.remainingAdmissions} lượt vào sân</p>}
              {ticket.checkedIn ? <div className="checkin-success"><CircleCheck size={20} aria-hidden="true" /><div><strong>Đã ghi nhận vào sân</strong>
                {ticket.remainingAdmissions > 0 && <button type="button" className="button button-secondary" onClick={() => inspect(ticket.ticketCode)}>Kiểm tra lượt tiếp theo</button>}
              </div></div> : <>
                <label className="checkin-confirm-label"><input type="checkbox" checked={verified} onChange={e => setVerified(e.target.checked)} />
                  <span>Tôi đã đối chiếu <strong>đúng người chơi và đúng sân</strong>.</span></label>
                <button type="button" className="button button-primary checkin-confirm-button" disabled={!verified || busy} onClick={confirm}>
                  Xác nhận vào sân<ArrowRight size={18} aria-hidden="true" /></button>
              </>}
            </> : <div className="checkin-empty"><span className="checkin-empty-icon"><Ticket size={32} strokeWidth={1.4} aria-hidden="true" /></span>
              <h4>Chưa có vé được chọn</h4><p>Quét QR, tải ảnh hoặc nhập mã vé.<br />Thông tin người chơi sẽ hiển thị tại đây.</p></div>}
          </div>
        </section>
      </div>}
    </SectionLayout>
  );
}
