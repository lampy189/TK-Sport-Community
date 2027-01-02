import { useEffect, useState } from "react";
import { createPortal } from "react-dom";
import { QRCodeSVG } from "qrcode.react";
import { Banknote, CalendarDays, CheckCircle2, Minus, Plus, Printer, ReceiptText, Search, Ticket, UserRound } from "lucide-react";
import { workflowRequest } from "../workflowClient";
import { sessionTime, venueToday } from "./sessionTime";
import "../workflow.css";
import "./counter-ticket-receipt.css";

const money = amount => Number(amount).toLocaleString("vi-VN") + " ₫";

const paymentTime = new Intl.DateTimeFormat("vi-VN", {
  timeZone: "Asia/Ho_Chi_Minh", dateStyle: "short", timeStyle: "short",
});
const showDate = date => date.split("-").reverse().join("/");
const getReceipt = code => workflowRequest("/api/sessions/counter/receipts/" + encodeURIComponent(code));

function ReceiptDetails({ receipt }) {
  return <>
    <h3>Biên nhận thanh toán vé TKSC</h3>
    <p><strong>{receipt.venue}</strong> · {receipt.court} · {receipt.sport}</p>
    <p>Ngày chơi {showDate(receipt.sessionDate)} · {receipt.startsAt.slice(0, 5)}–{receipt.endsAt.slice(0, 5)}</p>
    {receipt.paidAt && <p>Thu tiền lúc {paymentTime.format(new Date(receipt.paidAt))}</p>}
    <p>{receipt.quantity} vé · Đã thu tiền mặt <strong>{money(receipt.amountPaidVnd)}</strong></p>
    <p>Mã đơn <code className="counter-receipt-code">{receipt.orderCode}</code></p>
    <p>Đã điểm danh {receipt.checkedInAdmissions}/{receipt.quantity} · Còn {receipt.availableAdmissions} lượt</p>
    {receipt.ticketCode ? <QRCodeSVG value={receipt.ticketCode} size={152} marginSize={4} title="QR điểm danh tại sân" />
      : <p>Đơn này hiện không còn lượt sử dụng QR.</p>}
    <p>Giữ mã đơn để tra lại vé tại quầy của cơ sở.</p>
  </>;
}

export default function CounterTicketSales() {
  const [mode, setMode] = useState("sale");
  const [hasAccount, setHasAccount] = useState(false);
  const [date, setDate] = useState(venueToday);
  const [sessions, setSessions] = useState([]);
  const [sessionId, setSessionId] = useState("");
  const [quantity, setQuantity] = useState(1);
  const [name, setName] = useState("");
  const [email, setEmail] = useState("");
  const [requestAssessment, setRequestAssessment] = useState(false);
  const [requestId, setRequestId] = useState(null);
  const [receipt, setReceipt] = useState(null);
  const [issuedOrderCode, setIssuedOrderCode] = useState(null);
  const [lookupCode, setLookupCode] = useState("");
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [refresh, setRefresh] = useState(0);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setSessions([]);
    workflowRequest("/api/sessions?date=" + encodeURIComponent(date)).then(rows => {
      if (active) setSessions(rows.filter(s => s.availableSlots > 0 && s.priceVnd > 0 && sessionTime(s.sessionDate, s.startTime) > Date.now()));
    }).catch(err => {
      if (active) setError(err.message);
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => { active = false; };
  }, [date, refresh]);

  const selected = sessions.find(session => String(session.id) === sessionId);
  const maximum = Math.min(selected?.availableSlots ?? 0, 8);
  const total = selected ? selected.priceVnd * quantity : 0;
  const customerReady = hasAccount ? /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email.trim()) : Boolean(name.trim());
  const canSell = !busy && !loading && !!selected && Number.isInteger(quantity) && quantity >= 1 && quantity <= maximum && customerReady;

  function change(setter, value) {
    setRequestId(null);
    setError("");
    setter(value);
  }

  async function sell(event) {
    event.preventDefault();
    if (!canSell) return;
    const id = requestId ?? Array.from(crypto.getRandomValues(new Uint8Array(16)), byte => byte.toString(16).padStart(2, "0")).join("").replace(/^(........)(....)(....)(....)(............)$/, "$1-$2-$3-$4-$5");
    setRequestId(id);
    setBusy(true);
    setError("");
    try {
      const result = await workflowRequest("/api/sessions/" + selected.id + "/counter", "POST", {
        requestId: id,
        quantity,
        receivedAmount: total,
        playerEmail: hasAccount ? email.trim() : null,
        customerName: hasAccount ? null : name.trim(),
        requestAssessment: hasAccount && requestAssessment,
      });
      setIssuedOrderCode(result.orderCode);
      setLookupCode(result.orderCode);
      setReceipt(await getReceipt(result.orderCode));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function lookup(event) {
    event.preventDefault();
    const code = lookupCode.trim();
    if (busy || !code) return;
    setBusy(true);
    setError("");
    setReceipt(null);
    try {
      setReceipt(await getReceipt(code));
    } catch (err) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  function nextSale() {
    setMode("sale");
    setHasAccount(false);
    setReceipt(null);
    setIssuedOrderCode(null);
    setLookupCode("");
    setError("");
    setSessionId("");
    setQuantity(1);
    setName("");
    setEmail("");
    setRequestAssessment(false);
    setRequestId(null);
    setRefresh(value => value + 1);
  }

  return <section className="counter-sales">
    <nav className="counter-tabs" aria-label="Chức năng bán vé">
      <button type="button" aria-pressed={mode === "sale"} disabled={busy}
        onClick={() => { if (mode !== "sale") nextSale(); }}>
        <Ticket size={17} /> Bán vé
      </button>
      <button type="button" aria-pressed={mode === "lookup"} disabled={busy}
        onClick={() => { setMode("lookup"); setReceipt(null); setError(""); }}>
        <Search size={17} /> Tra biên nhận
      </button>
    </nav>
    {error && <p className="counter-error" role="alert">{error}</p>}

    {mode === "lookup" && <form className="counter-panel counter-lookup" onSubmit={lookup}>
      <div className="counter-field">
        <label htmlFor="counter-lookup">Mã đơn trên biên nhận</label>
        <input id="counter-lookup" value={lookupCode} onChange={event => setLookupCode(event.target.value)}
          placeholder="Nhập mã đơn" required maxLength={100} autoComplete="off" disabled={busy} />
      </div>
      <button className="button button-primary" disabled={busy || !lookupCode.trim()}>
        <Search size={17} /> Tra vé
      </button>
    </form>}

    {receipt ? <>
      <article className="counter-panel counter-receipt">
        <div className="counter-success"><CheckCircle2 size={22} /> Đã thanh toán</div>
        <ReceiptDetails receipt={receipt} />
        <div className="counter-receipt-actions">
          <button type="button" className="button button-primary" onClick={() => window.print()} disabled={busy}>
            <Printer size={17} /> In biên nhận
          </button>
          <button type="button" className="button button-secondary" onClick={nextSale} disabled={busy}>Bán vé tiếp</button>
        </div>
      </article>
      {createPortal(<article className="counter-print-sheet" aria-hidden="true"><ReceiptDetails receipt={receipt} /></article>, document.body)}
    </> : issuedOrderCode && mode === "sale" ? <article className="counter-panel">
      <p>Đã thu tiền và cấp vé cho đơn <code className="counter-receipt-code">{issuedOrderCode}</code>.</p>
      <div className="counter-receipt-actions">
        <button type="button" className="button button-primary" onClick={() => { setLookupCode(issuedOrderCode); setMode("lookup"); setError(""); }}>Tra biên nhận</button>
        <button type="button" className="button button-secondary" onClick={nextSale} disabled={busy}>Bán vé tiếp</button>
      </div>
    </article> : mode === "sale" && <form className="counter-layout" onSubmit={sell}>
      <div className="counter-form">
        <section className="counter-panel" aria-labelledby="counter-session-title">
          <h3 id="counter-session-title"><CalendarDays size={19} /> Chọn buổi chơi</h3>
          <div className="counter-field counter-date">
            <label htmlFor="counter-date">Ngày chơi</label>
            <input id="counter-date" type="date" min={venueToday()} required value={date} disabled={busy} onChange={event => {
              change(setDate, event.target.value);
              setSessionId("");
              setQuantity(1);
            }} />
          </div>
          <div className="counter-field">
            <label htmlFor="counter-session">Buổi chơi</label>
            <select id="counter-session" required value={sessionId} disabled={busy || loading} onChange={event => {
              change(setSessionId, event.target.value);
              setQuantity(1);
            }}>
              <option value="">{loading ? "Đang tải buổi chơi…" : sessions.length ? "Chọn buổi chơi" : "Không có buổi còn chỗ"}</option>
              {["Badminton", "Pickleball"].map(sport => {
                const matches = sessions.filter(session => session.sportName === sport);
                return matches.length > 0 && <optgroup key={sport} label={sport === "Badminton" ? "Cầu lông" : "Pickleball"}>
                  {matches.map(session => <option key={session.id} value={session.id}>
                    {session.startTime.slice(0, 5)}–{session.endTime.slice(0, 5)} · {session.courtName} · còn {session.availableSlots} chỗ
                  </option>)}
                </optgroup>;
              })}
            </select>
          </div>
          <div className="counter-quantity-row">
            <div>
              <label htmlFor="counter-quantity">Số vé</label>
              {selected && <small>Còn {maximum} chỗ trống</small>}
            </div>
            <div className="counter-stepper">
              <button type="button" aria-label="Giảm số vé" disabled={busy || !selected || quantity <= 1} onClick={() => change(setQuantity, quantity - 1)}><Minus size={16}/></button>
              <input id="counter-quantity" type="number" min={1} max={maximum || 1} required value={quantity}
                disabled={busy || !selected} onChange={event => change(setQuantity, Number(event.target.value))} />
              <button type="button" aria-label="Tăng số vé" disabled={busy || !selected || quantity >= maximum} onClick={() => change(setQuantity, Math.min(maximum, quantity + 1))}><Plus size={16}/></button>
            </div>
          </div>
        </section>
        <section className="counter-panel" aria-labelledby="counter-customer-title">
          <h3 id="counter-customer-title"><UserRound size={19} /> Thông tin khách</h3>
          <label className="counter-check">
            <input type="checkbox" checked={hasAccount} disabled={busy} onChange={event => {
              change(setHasAccount, event.target.checked);
              setName("");
              setEmail("");
              setRequestAssessment(false);
            }} />
            Khách đã có tài khoản
          </label>
          {hasAccount ? <>
            <div className="counter-field">
              <label htmlFor="counter-email">Email tài khoản Player</label>
              <input id="counter-email" type="email" required maxLength={254} value={email} disabled={busy}
                placeholder="Nhập email khách hàng" autoComplete="off" onChange={event => change(setEmail, event.target.value)} />
            </div>
            <label className="counter-check"><input type="checkbox" checked={requestAssessment} disabled={busy}
              onChange={event => change(setRequestAssessment, event.target.checked)} /> Khách muốn được trọng tài chấm trình</label>
          </> : <div className="counter-field">
            <label htmlFor="counter-name">Tên khách</label>
            <input id="counter-name" required maxLength={100} value={name} disabled={busy} placeholder="Nhập tên khách" autoComplete="off"
              onChange={event => change(setName, event.target.value)} />
          </div>}
        </section>
      </div>
      <aside className="counter-panel counter-summary" aria-label="Tóm tắt thanh toán">
        <h3><ReceiptText size={19} /> Thanh toán</h3>
        {selected ? <div className="counter-selected">
          <strong>{selected.courtName}</strong>
          <span>{showDate(selected.sessionDate)} · {selected.startTime.slice(0, 5)}–{selected.endTime.slice(0, 5)}</span>
        </div> : <p className="counter-empty">Chọn buổi chơi để tính tiền vé.</p>}
        <dl className="counter-amounts">
          <div><dt>Loại khách</dt><dd>{hasAccount ? "Có tài khoản" : "Khách vãng lai"}</dd></div>
          <div><dt>Đơn giá</dt><dd>{selected ? money(selected.priceVnd) : "—"}</dd></div>
          <div><dt>Số vé</dt><dd>{selected ? quantity : "—"}</dd></div>
          <div><dt>Hình thức</dt><dd><Banknote size={16} /> Tiền mặt</dd></div>
        </dl>
        <div className="counter-total">
          <span>Tổng tiền phải thu</span>
          <strong>{money(total)}</strong>
        </div>
        <button className="button button-primary counter-confirm" disabled={!canSell}>
          <CheckCircle2 size={18} /> {busy ? "Đang cấp vé…" : "Xác nhận đã thu tiền"}
        </button>
      </aside>
    </form>}
  </section>;
}
