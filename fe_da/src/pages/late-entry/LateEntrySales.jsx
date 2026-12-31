import { previewVat } from "../../components/previewVat";
import { sessionAverageSkill } from "../../config/skillScale";
import PaginatedList from '../../components/ui/PaginatedList';
import { useEffect, useRef, useState } from 'react';
import { MapPin, Clock3, Users, Zap, ArrowLeft, ArrowRight, RefreshCw, ChevronLeft, ChevronRight, Pause, Play } from 'lucide-react';
import { workflowRequest } from '../workflowClient';
import { api } from '../../api';
import { venueToday } from '../sessions/sessionTime';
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
  return <><p className="le-location"><MapPin size={16}/>{offer.courtName}</p><div className="le-facts"><span><Clock3 size={16}/>Đến {time(offer.endsAt)} · còn {remainingMinutes(offer.endsAt)} phút</span><span><Users size={16}/>{offer.remaining} suất đang rao</span><span>{sessionAverageSkill(offer.averageSkillScore)}</span></div></>;
}
function OfferCard({ offer, onSelectSession, compact = false }) {
  return <article className={compact ? "le-card le-card-compact" : "le-card"}>
    <span className="le-badge">{offer.sportName === 'Badminton' ? 'Cầu lông' : 'Pickleball'}</span>
    <h3>{offer.courtName}{!compact && ' · Vé giờ lẻ'}</h3>
    <OfferFacts offer={offer}/>
    <div className="le-actions">
      <Price offer={offer}/>
      <button className="button button-primary" onClick={() => onSelectSession(offer.sessionId)}>
        {compact ? 'Xem vé' : 'Xem & mua vé'} <ArrowRight size={16}/>
      </button>
    </div>
  </article>;
}

export function OngoingSessions({ onMore, onSelectSession, className = '' }) {
  const { data, loading, error } = useOffers(root);
  const offers = data.filter(offer => remainingMinutes(offer.endsAt) > 0);
  const track = useRef(null);
  const [paused, setPaused] = useState(false);
  const [hovered, setHovered] = useState(false);
  const [focused, setFocused] = useState(false);
  const [overflow, setOverflow] = useState(false);
  const [reducedMotion, setReducedMotion] = useState(() => window.matchMedia('(prefers-reduced-motion: reduce)').matches);

  useEffect(() => {
    const media = window.matchMedia('(prefers-reduced-motion: reduce)');
    const update = () => setReducedMotion(media.matches);
    media.addEventListener('change', update);
    return () => media.removeEventListener('change', update);
  }, []);

  useEffect(() => {
    const element = track.current;
    if (!element) return;
    const update = () => setOverflow(element.scrollWidth > element.clientWidth + 2);
    const observer = new ResizeObserver(update);
    observer.observe(element);
    update();
    return () => observer.disconnect();
  }, [offers.length]);

  function move(direction) {
    const element = track.current;
    if (!element?.firstElementChild) return;
    const step = element.firstElementChild.getBoundingClientRect().width + parseFloat(getComputedStyle(element).columnGap || '0');
    const max = element.scrollWidth - element.clientWidth;
    const target = direction > 0 && element.scrollLeft >= max - 2 ? 0
      : direction < 0 && element.scrollLeft <= 2 ? max : element.scrollLeft + direction * step;
    element.scrollTo({ left: target, behavior: reducedMotion ? 'instant' : 'smooth' });
  }

  useEffect(() => {
    if (!overflow || paused || hovered || focused || reducedMotion) return;
    const timer = setInterval(() => {
      if (!document.hidden) move(1);
    }, 5000);
    return () => clearInterval(timer);
  }, [overflow, paused, hovered, focused, reducedMotion]);

  if (loading || error || !offers.length) return null;

  return <section className={"le-ongoing " + className} aria-label="Buổi chơi đang diễn ra"
    onMouseEnter={() => setHovered(true)} onMouseLeave={() => setHovered(false)}
    onFocusCapture={() => setFocused(true)} onBlurCapture={event => {
      if (!event.currentTarget.contains(event.relatedTarget)) setFocused(false);
    }}>
    <div className="le-ongoing-heading">
      <h2><span className="le-live-dot" aria-hidden="true" />Buổi chơi đang diễn ra</h2>
      <div className="le-ongoing-controls">
        {overflow && <>
          <button type="button" className="le-carousel-button" aria-label="Buổi trước" onClick={() => move(-1)}><ChevronLeft size={18}/></button>
          {!reducedMotion && <button type="button" className="le-carousel-button" aria-label={paused ? 'Bật tự trượt' : 'Tạm dừng tự trượt'} onClick={() => setPaused(value => !value)}>{paused ? <Play size={15}/> : <Pause size={15}/>}</button>}
          <button type="button" className="le-carousel-button" aria-label="Buổi tiếp theo" onClick={() => move(1)}><ChevronRight size={18}/></button>
        </>}
        <button className="text-button le-more-link" onClick={onMore}>Xem thêm <ArrowRight size={15}/></button>
      </div>
    </div>
    <div className="le-carousel" ref={track} aria-label="Các buổi đang mở bán vé giờ lẻ" tabIndex={0}>
      {offers.map(offer => <OfferCard key={offer.sessionId} offer={offer} compact onSelectSession={onSelectSession}/>)}
    </div>
  </section>;
}

export function LateEntryOffers({ user, onSelectSession }) {
  const { data, loading, error, reload } = useOffers(root);
  const [sport, setSport] = useState('ALL');
  const [suggestions, setSuggestions] = useState(false);
  const [distances, setDistances] = useState(null);
  const [suggestionError, setSuggestionError] = useState('');

  useEffect(() => {
    if (!suggestions) return;
    let active = true;
    api.getSessions({ date: venueToday() }).then(sessions => {
      if (active) setDistances(new Map(sessions.filter(s => s.skillDistance != null).map(s => [s.id, s.skillDistance])));
    }).catch(() => {
      if (active) setSuggestionError('Chưa thể tải gợi ý. Bạn có thể xem tất cả vé lẻ.');
    });
    return () => { active = false; };
  }, [suggestions]);

  const offers = data.filter(o => (sport === 'ALL' || o.sportName.toLowerCase() === sport)
    && remainingMinutes(o.endsAt) > 0 && (!suggestions || distances?.has(o.sessionId)));
  if (suggestions && distances)
    offers.sort((a, b) => distances.get(a.sessionId) - distances.get(b.sessionId));
  const findingSuggestions = suggestions && !distances && !suggestionError;

  return <section className="le-section" aria-label="Vé giờ lẻ">
    <div className="le-heading">
      <h2><Zap size={22}/>Vé giờ lẻ</h2>
      <button className="button button-secondary" onClick={reload} aria-label="Tải lại vé lẻ"><RefreshCw size={16}/></button>
    </div>
    <div className="le-toolbar">
      <label>Môn thể thao
        <select value={sport} onChange={event => setSport(event.target.value)}>
          <option value="ALL">Tất cả bộ môn</option>
          <option value="badminton">Cầu lông</option>
          <option value="pickleball">Pickleball</option>
        </select>
      </label>
      {user && <button type="button" className="button button-secondary" aria-pressed={suggestions} onClick={() => {
        setSuggestionError('');
        setDistances(null);
        setSuggestions(!suggestions);
      }}>{suggestions ? 'Xem tất cả vé lẻ' : 'Gợi ý vé giờ lẻ'}</button>}
    </div>
    {(error || suggestionError) && <p role="alert" className="payment-error">{error || suggestionError}</p>}
    {(loading || findingSuggestions) && <p role="status">Đang tải vé lẻ…</p>}
    {!loading && !findingSuggestions && !error && !suggestionError && !offers.length &&
      <p>{suggestions ? 'Chưa có vé lẻ phù hợp với điểm của bạn.' : 'Chưa có vé lẻ đang mở bán.'}</p>}
    <div className="le-grid">
      <PaginatedList items={offers} hideShortPager>{offer => <OfferCard key={offer.sessionId} offer={offer} onSelectSession={onSelectSession}/>}</PaginatedList>
    </div>
  </section>;
}
export function LateEntryPurchase({ sessionId, user, onLogin, onPayment, onBack }) {
  const { data, loading, error, reload } = useOffers(`${root}?sessionId=${sessionId}`);
  const [busy, setBusy] = useState(false); const [feedback, setFeedback] = useState('');
  const [quantity, setQuantity] = useState(1);
  const [requestAssessment, setRequestAssessment] = useState(false);
  const offer = data[0];
  const back = <button type="button" className="text-button detail-back" onClick={onBack}>
    <ArrowLeft size={16} /> Quay lại danh sách vé lẻ
  </button>;
  if (!offer || remainingMinutes(offer.endsAt) < 1)
    return <div className="session-detail">{back}<h2>Vé giờ lẻ</h2>
      <p role={error ? "alert" : "status"}>{error || (loading ? 'Đang tải vé lẻ…' : 'Suất này đã ngừng bán vé lẻ.')}</p>
    </div>;
  const count = Math.min(quantity, offer.remaining);
  async function hold() {
    if (!user) { onLogin?.(); return; }
    setBusy(true); setFeedback('');
    try { const result = await workflowRequest(`${root}/${sessionId}/holds`, 'POST', { expectedRevision: offer.revision, quantity: count, requestAssessment }); changed(); onPayment?.(result.orderId); }
    catch (e) { setFeedback(e.message); reload(); }
    finally { setBusy(false); }
  }
  return <div className="session-detail">{back}<section className="le-purchase"><h2>Vé giờ lẻ · {offer.courtName}</h2><OfferFacts offer={offer}/><p>Vé hết hiệu lực lúc <strong>{time(offer.endsAt)}</strong>.</p><label>Số vé{" "}
    <select value={count} onChange={event => setQuantity(Number(event.target.value))} disabled={busy}>
      {Array.from({ length: offer.remaining }, (_, i) => i + 1).map(value => <option key={value} value={value}>{value} vé</option>)}
    </select>{" · "}{money(previewVat([{price:offer.priceVnd,quantity:1}]).totalVnd * count)}
  </label>{user && <label><input type="checkbox" checked={requestAssessment} onChange={event => setRequestAssessment(event.target.checked)} disabled={busy} /> Tôi muốn được trọng tài chấm trình</label>}<div className="le-actions"><Price offer={offer}/><button className="button button-primary" disabled={busy || !!error || count < 1} onClick={hold}>{busy ? 'Đang kiểm tra chỗ…' : user ? 'Giữ chỗ & thanh toán' : 'Đăng nhập để mua vé'}<ArrowRight size={17}/></button></div>{(error || feedback) && <p role="alert" className="payment-error">{feedback || error}</p>}</section></div>;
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
    <p className="le-location">{offer.venueName}</p>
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
