import VatSummary from '../../components/VatSummary';
import { previewVat } from '../../components/previewVat';
import { bookingSkillRange } from "../../config/skillScale";
import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useState } from 'react';
import { MapPin, Clock3, Users, Zap, ArrowRight, RefreshCw } from 'lucide-react';
import { workflowRequest } from '../workflowClient';
import './late-entry.css';

const root = '/api/late-entry';
const money = n => new Intl.NumberFormat('vi-VN', { style: 'currency', currency: 'VND' }).format(n);
const time = value => new Intl.DateTimeFormat('vi-VN', { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date(value));
const percent = value => new Intl.NumberFormat('vi-VN', { maximumFractionDigits: 1 }).format(value);
function Price({ offer }) {
  return <strong>{money(offer.priceVnd)}<small>{percent(offer.pricePercent)}% giá gốc {money(offer.basePriceVnd)}</small></strong>;
}
function remainingMinutes(endsAt, now = Date.now()) { return Math.max(0, Math.ceil((new Date(endsAt).getTime() - now) / 60000)); }
function changed() { window.dispatchEvent(new Event('tksc:late-entry-changed')); }
function useOffers(path) {
  const [state, setState] = useState({ data: [], loading: true, error: '' });
  const [version, setVersion] = useState(0);
  const reload = () => setVersion(v => v + 1);
  useEffect(() => {
    let active = true;
    async function load() {
      try { const data = await workflowRequest(path); if (active) setState({ data, loading: false, error: '' }); }
      catch (e) { if (active) setState({ data: [], loading: false, error: e.message }); }
    }
    void load(); const tick = setInterval(load, 15000);
    return () => { active = false; clearInterval(tick); };
  }, [path, version]);
  useEffect(() => {
    const refresh = () => setVersion(v => v + 1);
    window.addEventListener('tksc:late-entry-changed', refresh);
    return () => window.removeEventListener('tksc:late-entry-changed', refresh);
  }, []);
  return { ...state, reload };
}
function OfferFacts({ offer }) {
  return <><p className="le-location"><MapPin size={16}/>{offer.courtName}</p><div className="le-facts"><span><Clock3 size={16}/>Đến {time(offer.endsAt)} · còn {remainingMinutes(offer.endsAt)} phút</span><span><Users size={16}/>{offer.remaining} suất đang rao · {bookingSkillRange(offer.band)}</span></div></>;
}
export function LateEntryOffers({ sport, sessionIds, showEmpty = false, onSelectSession }) {
  const { data, loading, error, reload } = useOffers(root);
  const allowedIds = sessionIds == null ? null : new Set(sessionIds.map(String));
  const offers = data.filter(o => (!sport || sport === 'ALL' || o.sportName.toLowerCase() === sport.toLowerCase()) && (!allowedIds || allowedIds.has(String(o.sessionId))) && remainingMinutes(o.endsAt) > 0);
  if (!showEmpty && (loading || (!error && !offers.length))) return null;
  return <section className="le-section" aria-label="Vé giờ lẻ"><div className="le-heading"><div><h2><Zap size={22}/>Vé giờ lẻ</h2></div><button className="button button-secondary" onClick={reload} aria-label="Tải lại vé giờ lẻ"><RefreshCw size={16}/></button></div>{error && <p role="alert" className="payment-error">{error}</p>}{loading && <p role="status">Đang tải vé giờ lẻ…</p>}{!loading && !error && !offers.length && <p>Chưa có vé giờ lẻ phù hợp.</p>}<div className="le-grid">{<PaginatedList items={offers} hideShortPager>{o => <article className="le-card" key={o.sessionId}><span className="le-badge">ĐANG RAO · {o.sportName === 'Badminton' ? 'Cầu lông' : 'Pickleball'}</span><h3>{o.courtName} · Vé giờ lẻ</h3><OfferFacts offer={o}/><div className="le-actions"><Price offer={o}/><button className="button button-primary" onClick={() => onSelectSession?.(o.sessionId)}>Xem & mua vé <ArrowRight size={16}/></button></div></article>}</PaginatedList>}</div></section>;
}
export function LateEntryPurchase({ sessionId, user, onLogin, onPayment, skillBlockReason }) {
  const { data, error, reload } = useOffers(`${root}?sessionId=${sessionId}`);
  const [busy, setBusy] = useState(false); const [feedback, setFeedback] = useState('');
  const [quantity, setQuantity] = useState(1);
  const offer = data[0];
  if (!offer || remainingMinutes(offer.endsAt) < 1) return null;
  const count = Math.min(quantity, offer.remaining);
  async function hold() {
    if (!user) { onLogin?.(); return; }
    setBusy(true); setFeedback('');
    try { const result = await workflowRequest(`${root}/${sessionId}/holds`, 'POST', { expectedRevision: offer.revision, quantity: count }); changed(); onPayment?.(result.orderId); }
    catch (e) { setFeedback(e.message); reload(); }
    finally { setBusy(false); }
  }
  return <section className="le-purchase"><span className="le-badge">BUỔI ĐANG DIỄN RA · SUẤT THAM GIA MUỘN</span><h2>Vé giờ lẻ</h2><OfferFacts offer={offer}/><p>Vé hết hiệu lực lúc <strong>{time(offer.endsAt)}</strong>.</p><label>Số vé{" "}
    <select value={count} onChange={event => setQuantity(Number(event.target.value))} disabled={busy}>
      {Array.from({ length: offer.remaining }, (_, i) => i + 1).map(value => <option key={value} value={value}>{value} vé</option>)}
    </select>
  </label><VatSummary vat={previewVat([{ price: offer.priceVnd, quantity: count }])} showTotal /><div className="le-actions"><Price offer={offer}/><button className="button button-primary" disabled={busy || !!error || !!skillBlockReason || count < 1} onClick={hold}>{busy ? 'Đang kiểm tra chỗ…' : user ? 'Giữ chỗ & thanh toán' : 'Đăng nhập để mua vé'}<ArrowRight size={17}/></button></div>{(error || feedback || skillBlockReason) && <p role="alert" className="payment-error">{feedback || error || skillBlockReason}</p>}</section>;
}
function AutomaticOffer({ offer }) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  async function changeSale() {
    setBusy(true);
    setError('');
    try {
      await workflowRequest(`${root}/${offer.sessionId}/paused`, 'PUT', !offer.isPaused);
      changed();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  }
  return <article className="le-card">
    <span className="le-badge">{offer.isPaused ? 'TẠM DỪNG BÁN' : offer.isOpen ? 'TỰ ĐỘNG ĐANG RAO' : 'HẾT CHỖ'} · {offer.sportName}</span>
    <h3>{offer.courtName} · đến {time(offer.endsAt)}</h3>
    <p className="le-location">{offer.venueName} · {bookingSkillRange(offer.band)}</p>
    <div className="le-capacity">
      <span><strong>{offer.playing}</strong>Đang chơi</span>
      <span><strong>{offer.confirmed}</strong>Đã mua, chưa đến</span>
      <span><strong>{offer.holds}</strong>Đang giữ chỗ</span>
      <span><strong>{offer.remaining}</strong>Có thể bán</span>
    </div>
    <div className="le-actions"><Price offer={offer}/>
      <button className="button button-secondary" disabled={busy} onClick={changeSale}>
        {offer.isPaused ? 'Mở bán lại' : 'Tạm dừng bán'}
      </button>
    </div>
    {error && <p role="alert" className="payment-error">{error}</p>}
    <p className="le-hint">Giá giảm theo từng phút đã trôi, tối đa giảm 50%. Vé hết lúc {time(offer.endsAt)}.</p>

  </article>;
}
export function LateEntryManagement({ role }) {
  const { data, error, loading, reload } = useOffers(`${root}/manage`);
  return <section className="le-section">
    <div className="le-heading"><div>

      <h2>Vé giờ lẻ tự động</h2>

    </div>{(role !== 'manager' || error) && <button className="button button-secondary" onClick={reload}><RefreshCw size={17}/>Tải lại</button>}</div>
    {error && <p role="alert" className="payment-error">{error}</p>}
    {loading && <p>Đang tải buổi chơi…</p>}
    {!loading && !error && !data.length && <p>Chưa có vé giờ lẻ đang mở bán.</p>}
    <div className="le-grid">{<PaginatedList items={data}>{o => <AutomaticOffer key={o.sessionId} offer={o}/>}</PaginatedList>}</div>
  </section>;
}
