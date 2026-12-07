import { useEffect, useState } from 'react';
import { api } from '../api';
import { availableCourtSlots, consecutiveSlots, durationOptions } from './courtSlots';
const money = n => new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(n);
const duration = minutes => minutes % 60 === 0 ? `${minutes / 60} giờ` : `${Math.floor(minutes / 60) ? `${Math.floor(minutes / 60)} giờ ` : ''}${minutes % 60} phút`;

export default function CourtSlotBooking({ sessions, loading, error, user, onLogin, onPayment, onRefresh }) {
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
  const groups = Map.groupBy(available, s => `${s.courtId}-${s.sessionDate}-${s.sportId}`);
  function chooseStart(slot) {
    setFeedback('');
    setStartId(slot.id);
    setSelected([]);
  }
  async function book() {
    if (!user) { onLogin?.(); return; }
    setBusy(true); setFeedback('');
    try {
      const result = await api.bookCourtSlots(chosen.map(s => s.id), needsReferee);
      setOrder(result);
      setSelected([]);
      setStartId(null);
      await onRefresh();
    } catch (err) {
      setFeedback(err.message || 'Không thể giữ sân. Vui lòng tải lại và chọn lại slot.');
      setSelected([]);
      setStartId(null);
      await onRefresh();
    } finally { setBusy(false); }
  }
  return <section className="court-rental" aria-label="Thuê sân riêng">
    <div className="results-heading"><div><h2>Thuê sân riêng</h2><p>Chọn giờ bắt đầu và thời lượng · Không cần điểm danh</p></div></div>
    {loading ? <p role="status">Đang tải slot trống…</p> : error ? <p role="alert">{error}</p> : !available.length ? <p>Không có slot trống để thuê riêng theo bộ lọc này.</p> :
      <div className="court-rental-grid">{[...groups].map(([key, slots]) => <article className="court-rental-card" key={key}>
        <h3>{slots[0].courtName} · {slots[0].sportName === 'Badminton' ? 'Cầu lông' : slots[0].sportName}</h3>
        <p>{slots[0].sessionDate.split('-').reverse().join('/')}</p>
        <p>Giờ bắt đầu</p>
        <div className="court-slot-options" role="group" aria-label={`Giờ bắt đầu ${slots[0].courtName}`}>{slots.map(s => <button type="button" key={s.id} aria-pressed={startId === s.id} disabled={busy || !!order}
          onClick={() => chooseStart(s)}><strong>{s.startTime.slice(0, 5)}</strong><small>Còn trống</small></button>)}</div>
        {slots.some(s => s.id === startId) && <div className="court-duration-picker">
          <p>Thời lượng thuê</p>
          <div className="court-slot-options" role="group" aria-label="Thời lượng thuê">{durationOptions(slots, startId).map(option => <button type="button" key={option.slots.length}
            aria-pressed={valid && selected.length === option.slots.length} disabled={busy || !!order}
            onClick={() => setSelected(option.slots.map(s => s.id))}>
            <strong>{duration(option.minutes)}</strong><span>{option.slots[0].startTime.slice(0, 5)}–{option.endTime.slice(0, 5)}</span>
            <small>{money(option.slots.reduce((sum, s) => sum + s.priceVnd * s.capacity, 0))}</small>
          </button>)}</div>
        </div>}
      </article>)}</div>}
    {!!selected.length && !order && <div className="court-rental-checkout">
      <strong>{chosen.length} slot · {money(chosen.reduce((sum, s) => sum + s.priceVnd * s.capacity, 0))}</strong>
      <label><input type="checkbox" checked={needsReferee} disabled={busy} onChange={e => setNeedsReferee(e.target.checked)} /> Cần trọng tài</label>
      <button className="button button-primary" disabled={!valid || busy || loading || !!error} onClick={book}>{busy ? 'Đang giữ sân…' : user ? 'Đặt sân riêng' : 'Đăng nhập để đặt sân'}</button>
      <button className="button button-secondary" disabled={busy} onClick={() => { setSelected([]); setStartId(null); }}>Bỏ chọn</button>
    </div>}
    {feedback && <p role="alert">{feedback}</p>}
    {order && <div className="court-rental-checkout" role="status"><strong>Đã giữ sân · {money(order.amountVnd)}</strong><span>Thanh toán trước {new Date(order.expiresAt).toLocaleTimeString('vi-VN', { timeZone: 'Asia/Ho_Chi_Minh' })}</span><button className="button button-primary" onClick={() => onPayment(order.orderId)}>Tiếp tục thanh toán qua payOS</button></div>}
  </section>;
}
