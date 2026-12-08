import { bookingSkillLevel, bookingSkillTitle, skillLevels } from "../../config/skillScale";
import { displayDate, sportLabel, matchesText } from '../../components/ui/managerUiState';
import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useMemo, useState } from 'react';
import { CalendarPlus, CircleCheck, Save, UserRound } from 'lucide-react';
import SectionLayout from '../../components/layout/SectionLayout';
import { workflowRequest } from '../workflowClient';
import '../workflow.css';
import './session-management.css';

import { hasEnded, sessionTime, venueToday } from './sessionTime';

const root = '/api/sessions/manage';
const blank = () => ({ sportId: '', courtId: '', timeSlotId: '', sessionDate: venueToday(), band: '', capacity: '8', priceVnd: '0' });
const money = value => `${Number(value || 0).toLocaleString('vi-VN')} ₫`;
const statusNames = { Draft: 'Nháp', Open: 'Đang mở', Published: 'Đang mở', Closed: 'Đã đóng', cancelled: 'Đã hủy', completed: 'Đã kết thúc' };

export default function SessionManagementPage() {
  const [filters,setFilters] = useState({query:'',date:'',sport:'',status:''});
  const [options, setOptions] = useState({ sports: [], courts: [], timeSlots: [], personnel: [] });
  const [sessions, setSessions] = useState([]);
  const [form, setForm] = useState(blank);
  const [selectedId, setSelectedId] = useState(null);
  const [refereeIds, setRefereeIds] = useState([]);
  const [staffIds, setStaffIds] = useState([]);
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [notice, setNotice] = useState('');

  async function reload() {
    setError('');
    const [available, rows] = await Promise.all([workflowRequest(`${root}/options`), workflowRequest(root)]);
    setOptions(available);
    setSessions(rows);
  }

  useEffect(() => {
    let active = true;
    Promise.all([workflowRequest(`${root}/options`), workflowRequest(root)])
      .then(([available, rows]) => {
        if (!active) return;
        setOptions(available);
        setSessions(rows);
      })
      .catch(e => { if (active) setError(e.message); })
      .finally(() => { if (active) setLoading(false); });
    return () => { active = false; };
  }, []);

  const [now, setNow] = useState(Date.now);
  useEffect(() => { const timer = setInterval(() => setNow(Date.now()), 1000); return () => clearInterval(timer); }, []);
  const visibleSessions = sessions.filter(session => !hasEnded(session, now));
  const filteredSessions = visibleSessions.filter(session => matchesText(session.courtName,filters.query) && (!filters.date || session.sessionDate === filters.date) && (!filters.sport || String(session.sportId)===filters.sport) && (!filters.status || session.status===filters.status));
  const availableSlots = options.timeSlots.filter(slot => sessionTime(form.sessionDate, slot.startTime) > now);
  const validSlot = availableSlots.some(slot => String(slot.id) === form.timeSlotId);

  const courts = useMemo(() => options.courts.filter(court => !form.sportId || !court.sportId || court.sportId === Number(form.sportId)), [options.courts, form.sportId]);
  const occupied = sessions.find(session => session.id === selectedId)?.occupiedPlaces ?? 0;

  function choose(session) {
    if (hasEnded(session)) return;
    setSelectedId(session.id);
    setForm({ sportId: String(session.sportId), courtId: String(session.courtId), timeSlotId: String(session.timeSlotId), sessionDate: session.sessionDate, band: session.band ?? '', capacity: String(session.capacity), priceVnd: String(session.priceVnd) });
    setRefereeIds(session.referees.map(person => String(person.id)));
    setStaffIds(session.staff.map(person => String(person.id)));
    setError('');
    setNotice('');
  }

  function createNew() {
    setSelectedId(null);
    setForm({ ...blank(), sportId: String(options.sports[0]?.id ?? ''), courtId: String(courts[0]?.id ?? ''), timeSlotId: '' });
    setRefereeIds([]);
    setStaffIds([]);
    setError('');
    setNotice('');
  }

  function toggle(setter, current, id) {
    setter(current.includes(id) ? current.filter(value => value !== id) : [...current, id]);
  }

  async function save(event) {
    event.preventDefault();
    if (!availableSlots.some(slot => String(slot.id) === form.timeSlotId && sessionTime(form.sessionDate, slot.startTime) > Date.now())) { setError('Chọn khung giờ chưa bắt đầu.'); return; }
    setBusy(true); setError(''); setNotice('');
    try {
      const body = { ...form, sportId: Number(form.sportId), courtId: Number(form.courtId), timeSlotId: Number(form.timeSlotId), capacity: Number(form.capacity), priceVnd: Number(form.priceVnd), band: form.band || null };
      const saved = await workflowRequest(selectedId ? `${root}/${selectedId}` : root, selectedId ? 'PUT' : 'POST', body);
      const id = saved.id;
      const assigned = await workflowRequest(`${root}/${id}/assignments`, 'PUT', { refereeIds: refereeIds.map(Number), staffIds: staffIds.map(Number) });
      await reload();
      choose(assigned);
      setNotice(selectedId ? 'Đã lưu buổi chơi và phân công.' : 'Đã tạo buổi nháp và lưu phân công.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  async function changeStatus(action) {
    if (!selectedId) return;
    if (action === 'open' && (!selected || sessionTime(selected.sessionDate, selected.startTime) <= Date.now())) { setError('Không thể mở đăng ký buổi đã bắt đầu.'); return; }
    setBusy(true); setError(''); setNotice('');
    try {
      const updated = await workflowRequest(`${root}/${selectedId}/${action}`, 'POST', {});
      await reload();
      choose(updated);
      setNotice(action === 'open' ? 'Đã mở đăng ký. Người chơi có thể tìm và đăng ký buổi này.' : 'Đã đóng đăng ký; vé hiện có vẫn được giữ nguyên.');
    } catch (e) { setError(e.message); }
    finally { setBusy(false); }
  }

  const selected = visibleSessions.find(session => session.id === selectedId);
  return <SectionLayout title="Quản lý buổi chơi" description="Lập lịch, phân công nhân sự và điều khiển đăng ký tại cơ sở của bạn.">
    <div className="workflow manager-sessions" aria-busy={busy || loading}>
      <div className="workflow-actions">
        <button className="button button-primary" type="button" disabled={busy || loading} onClick={createNew}><CalendarPlus size={17} />Tạo buổi</button>
      </div>
      {error && <p className="workflow-error" role="alert">{error}</p>}
      {notice && <p className="manager-session-notice" role="status"><CircleCheck size={17} />{notice}</p>}
      <div className="manager-filters manager-session-filters">
        <label>Tìm sân<input type="search" placeholder="Tên sân…" value={filters.query} onChange={e=>setFilters({...filters,query:e.target.value})}/></label>
        <label>Ngày chơi<input type="date" value={filters.date} onChange={e=>setFilters({...filters,date:e.target.value})}/></label>
        <label>Môn chơi<select value={filters.sport} onChange={e=>setFilters({...filters,sport:e.target.value})}><option value="">Tất cả môn</option>{options.sports.map(s=><option key={s.id} value={s.id}>{sportLabel(s.name)}</option>)}</select></label>
        <label>Trạng thái buổi<select value={filters.status} onChange={e=>setFilters({...filters,status:e.target.value})}><option value="">Tất cả trạng thái</option>{[...new Set(visibleSessions.map(s=>s.status))].map(s=><option key={s} value={s}>{statusNames[s]||s}</option>)}</select></label>
        {Object.values(filters).some(Boolean)&&<button className="button button-secondary" type="button" onClick={()=>setFilters({query:'',date:'',sport:'',status:''})}>Xóa bộ lọc</button>}
      </div>
      <div className="manager-session-layout">
        <section className="manager-session-list" aria-label="Lịch buổi chơi">
          <h3>Lịch tại cơ sở</h3>
          {loading ? <p>Đang tải lịch…</p> : filteredSessions.length === 0 ? <p>Không có buổi chơi phù hợp.</p> : <PaginatedList items={filteredSessions}>{session => (
            <button type="button" key={session.id} className={`manager-session-row ${selectedId === session.id ? 'is-selected' : ''}`} onClick={() => choose(session)} aria-pressed={selectedId === session.id}>
              <span className="manager-session-row-top"><strong>{sportLabel(session.sportName)} · {session.courtName}</strong><span>{statusNames[session.status] || session.status}</span></span>
              <span>{displayDate(session.sessionDate)} · {session.startTime.slice(0, 5)}–{session.endTime.slice(0, 5)}</span>
              <small>{bookingSkillTitle(session.band)} · {session.occupiedPlaces}/{session.capacity} chỗ · {money(session.priceVnd)} · {session.referees.length} trọng tài · {session.staff.length} nhân viên</small>
            </button>
          )}</PaginatedList>}
        </section>
        {selectedId && !selected ? <p role="status">Buổi đã kết thúc. Chọn buổi khác hoặc tạo buổi mới.</p> : <form className="manager-session-form" onSubmit={save}>
          <div className="manager-session-form-heading"><div><h3>{selectedId ? `Buổi #${selectedId}` : 'Thông tin buổi'}</h3><p>{selected ? statusNames[selected.status] || selected.status : 'Buổi mới được lưu ở trạng thái nháp.'}</p></div></div>
          <div className="manager-session-fields">
            <label>Môn<select required value={form.sportId} onChange={event => setForm(current => ({ ...current, sportId: event.target.value, courtId: '' }))} disabled={busy}><option value="">Chọn môn</option>{options.sports.map(sport => <option key={sport.id} value={sport.id}>{sportLabel(sport.name)}</option>)}</select></label>
            <label>Sân<select required value={form.courtId} onChange={event => setForm(current => ({ ...current, courtId: event.target.value }))} disabled={busy}><option value="">Chọn sân</option>{courts.map(court => <option key={court.id} value={court.id}>{court.name}</option>)}</select></label>
            <label>Ngày<input type="date" min={venueToday(now)} required value={form.sessionDate} onChange={event => setForm(current => ({ ...current, sessionDate: event.target.value, timeSlotId: '' }))} disabled={busy} /></label>
            <label>Khung giờ<select required value={validSlot ? form.timeSlotId : ''} onChange={event => setForm(current => ({ ...current, timeSlotId: event.target.value }))} disabled={busy}><option value="">Chọn giờ</option>{availableSlots.map(slot => <option key={slot.id} value={slot.id}>{slot.label}</option>)}</select></label>
            <label>Sức chứa<input type="number" min="1" max="8" required value={form.capacity} onChange={event => setForm(current => ({ ...current, capacity: event.target.value }))} disabled={busy || (occupied > 0 && Number(form.capacity) < occupied)} /></label>
            <label>Giá vé (VND)<input type="number" min="0" step="1000" required value={form.priceVnd} onChange={event => setForm(current => ({ ...current, priceVnd: event.target.value }))} disabled={busy || occupied > 0} /></label>
            <label>Trình độ buổi chơi<select value={form.band} onChange={event => setForm(current => ({ ...current, band: event.target.value }))} disabled={busy || occupied > 0}><option value="">Mọi trình độ</option>{form.band && !bookingSkillLevel(form.band) && <option value={form.band}>{form.band}</option>}{skillLevels.map(level => (
              <option key={level.code} value={bookingSkillLevel(form.band) === level ? form.band : level.code}>{level.title}</option>
            ))}</select></label>
          </div>
          {occupied > 0 && <p className="manager-session-lock">Buổi có {occupied} vé đang giữ hoặc đã xác nhận. Môn, sân, giờ, giá và trình độ được khóa.</p>}
          <fieldset className="manager-session-people" disabled={busy}>
            <legend><UserRound size={17} />Trọng tài <span>Bắt buộc ít nhất một người để mở đăng ký</span></legend>
            {options.personnel.filter(person => person.role.toLowerCase() === 'referee').map(person => <label key={person.id}><input type="checkbox" checked={refereeIds.includes(String(person.id))} onChange={() => toggle(setRefereeIds, refereeIds, String(person.id))} />{person.name}</label>)}
          </fieldset>
          <fieldset className="manager-session-people" disabled={busy}>
            <legend><UserRound size={17} />Nhân viên <span>Tùy chọn</span></legend>
            {options.personnel.filter(person => person.role.toLowerCase() === 'staff').map(person => <label key={person.id}><input type="checkbox" checked={staffIds.includes(String(person.id))} onChange={() => toggle(setStaffIds, staffIds, String(person.id))} />{person.name}</label>)}
          </fieldset>
          <div className="workflow-actions manager-session-controls">
            <button className="button button-primary" disabled={busy || loading || !validSlot || (selectedId && !selected) || options.sports.length === 0 || options.courts.length === 0 || options.timeSlots.length === 0}><Save size={17} />{busy ? 'Đang lưu…' : 'Lưu buổi & phân công'}</button>
            {selected && selected.status !== 'Open' && selected.status !== 'Published' && <button className="button button-secondary" type="button" disabled={busy || refereeIds.length === 0 || sessionTime(selected.sessionDate, selected.startTime) <= now} onClick={() => changeStatus('open')}>Mở đăng ký</button>}
            {selected && (selected.status === 'Open' || selected.status === 'Published') && <button className="button button-secondary" type="button" disabled={busy} onClick={() => changeStatus('close')}>Đóng đăng ký</button>}
          </div>
        </form>}
      </div>
    </div>
  </SectionLayout>;
}
