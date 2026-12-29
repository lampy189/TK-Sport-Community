import VatSummary from './VatSummary';
import { previewVat } from './previewVat';
import { useEffect, useState } from 'react';
import SessionCourtPhoto from './SessionCourtPhoto';
import { api } from '../api';
import { availableCourtSlots, consecutiveSlots, durationOptions } from './courtSlots';
const money = n => new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(n);
const duration = minutes => minutes % 60 === 0 ? `${minutes / 60} giờ` : `${Math.floor(minutes / 60) ? `${Math.floor(minutes / 60)} giờ ` : ''}${minutes % 60} phút`;

function CourtRentalCard({ sessions, loading, error, user, onLogin, onRefresh, onReserved, onError, locked }) {
  const [selected, setSelected] = useState([]);
  const [startId, setStartId] = useState(null);
  const [needsReferee, setNeedsReferee] = useState(false);
  const [busy, setBusy] = useState(false);
  const [feedback, setFeedback] = useState('');
  const [order, setOrder] = useState(null);
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const timer = setInterval(() => setNow(Date.now()), 30000); return () => clearInterval(timer); }, []);
  const available = availableCourtSlots(sessions, now);
  const chosen = available.filter(s => selected.includes(s.id));
  const valid = chosen.length === selected.length && consecutiveSlots(chosen);
  const slots = available;
  const options = durationOptions(slots, startId);
  async function book() {
    if (!valid || loading || error || busy) return;
    if (!user) { onLogin?.(); return; }
    setBusy(true); setFeedback('');
    try {
      const result = await api.bookCourtSlots(chosen.map(s => s.id), needsReferee);
      setOrder(result);
      onReserved(result);
      setSelected([]);
      setStartId(null);
      await onRefresh();
    } catch (err) {
      onError(err.message || 'Không thể giữ sân. Vui lòng chọn lại.');
      setFeedback(err.message || 'Không thể giữ sân. Vui lòng tải lại và chọn lại slot.');
      setSelected([]);
      setStartId(null);
      await onRefresh();
    } finally { setBusy(false); }
  }
  return <article className="session-card session-list-row rental-court-card" aria-label={sessions[0].courtName}>
    <SessionCourtPhoto session={sessions[0]} />
    <div className="rental-court-body">
      <div className="rental-court-heading"><h4>{sessions[0].courtName}</h4><span>{sessions[0].sportName === 'Badminton' ? 'Cầu lông' : sessions[0].sportName}</span></div>
      <div className="rental-court-meta">
        {sessions[0].venueName && <span>{sessions[0].venueName}</span>}
        {sessions[0].venueAddress && <span>{sessions[0].venueAddress}</span>}
        <span>Ngày {sessions[0].sessionDate.split('-').reverse().join('/')}</span>
      </div>
      <div className="rental-available-times">
        <span>Còn trống</span>
        <ul className="rental-slot-row" aria-label="Các slot còn trống" tabIndex={0}>
          {available.map(s => <li key={s.id}><strong>{s.startTime.slice(0, 5)}–{s.endTime.slice(0, 5)}</strong></li>)}
        </ul>
      </div>
    </div>
    <div className="rental-booking-panel">
      <div className="court-booking-bar">
        <label>Giờ bắt đầu
          <select aria-label="Giờ bắt đầu" value={slots.some(s => s.id === startId) ? startId : ''} disabled={!slots.length || busy || !!order || locked} onChange={e => { setStartId(e.target.value ? Number(e.target.value) : null); setSelected([]); }}>
            <option value="">Chọn giờ bắt đầu</option>
            {slots.map(s => <option key={s.id} value={s.id}>{s.startTime.slice(0, 5)}</option>)}
          </select>
        </label>
        <label>Thời lượng thuê
          <select aria-label="Thời lượng thuê" value={valid ? selected.length : ''} disabled={!options.length || busy || !!order || locked} onChange={e => setSelected(options.find(o => o.slots.length === Number(e.target.value))?.slots.map(s => s.id) || [])}>
            <option value="">Chọn thời lượng</option>
            {options.map(o => <option key={o.slots.length} value={o.slots.length}>{duration(o.minutes)} · {o.slots[0].startTime.slice(0, 5)}–{o.endTime.slice(0, 5)}</option>)}
          </select>
        </label>
      </div>
    {!order && <div className="court-rental-checkout">
      {valid ? <VatSummary vat={previewVat(chosen.map(s => ({ price: s.priceVnd, quantity: s.capacity })))} showTotal />
        : <div className="court-booking-total"><span>Từ / slot (trước VAT)</span><strong>{money(Math.min(...available.map(s => s.priceVnd * s.capacity)))}</strong></div>}
      <label><input type="checkbox" checked={needsReferee} disabled={busy} onChange={e => setNeedsReferee(e.target.checked)} /> Cần trọng tài</label>
      <button type="button" className="button button-primary court-booking-submit" disabled={!valid || busy || loading || !!error || locked} onClick={book}>{busy ? 'Đang giữ sân…' : user ? 'Đặt sân' : 'Đăng nhập để đặt sân'}</button>
    </div>}
    {feedback && <p role="alert">{feedback}</p>}
    </div>
  </article>;
}

export default function CourtSlotBooking({ sessions, loading, error, user, onLogin, onPayment, onRefresh, selectedDate = '', onDateChange }) {
  const [order, setOrder] = useState(null);
  const [feedback, setFeedback] = useState('');
  const [now, setNow] = useState(Date.now());
  useEffect(() => { const timer = setInterval(() => setNow(Date.now()), 30000); return () => clearInterval(timer); }, []);
  const today = new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date(now));
  const activeDate = selectedDate || today;
  const available = availableCourtSlots(sessions, now).filter(s => s.sessionDate === activeDate);
  const days = Map.groupBy(available, s => s.sessionDate);
  return <section className="court-rental rental-catalog" aria-label="Thuê sân riêng">
    <div className="results-heading"><div><h2>Thuê sân riêng</h2><p>Chỉ hiển thị slot trống · Không cần điểm danh</p></div>
      <label className="rental-date-filter">Ngày thuê sân<input type="date" aria-label="Ngày thuê sân" value={activeDate} disabled={!!order} onChange={e => onDateChange(e.target.value || today)} /></label>
      {activeDate !== today && !order && <button className="button button-secondary" onClick={() => onDateChange(today)}>Hôm nay</button>}
    </div>
    {feedback && <p role="alert">{feedback}</p>}
    {order && <div className="court-rental-checkout" role="status"><VatSummary vat={order.vat} /><strong>Đã giữ sân · {money(order.amountVnd)}</strong><span>Thanh toán trước {new Date(order.expiresAt).toLocaleTimeString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })}</span><button className="button button-primary" onClick={() => onPayment(order.orderId)}>Tiếp tục thanh toán qua payOS</button></div>}
    {loading ? <p role="status">Đang tải slot trống…</p> : error ? <p role="alert">{error}</p> : !available.length ? <p>Không có slot trống ngày {activeDate.split('-').reverse().join('/')}.</p> : [...days].map(([date, daySlots]) =>
      <section className="rental-day" key={date} aria-label={'Ngày ' + date.split('-').reverse().join('/')}>
        <h3>{date.split('-').reverse().join('/')}</h3>
        <div className="rental-cards">{[...Map.groupBy(daySlots, s => s.courtId + '-' + s.sportId)].map(([key, slots]) =>
          <CourtRentalCard key={key} sessions={slots} loading={loading} error={error} user={user} onLogin={onLogin} onRefresh={onRefresh}
            onReserved={setOrder} onError={setFeedback} locked={!!order} />)}</div>
      </section>)}
  </section>;
}
