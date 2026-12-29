import { useEffect, useRef, useState } from "react";
import { CalendarDays, ChevronLeft, ChevronRight, Plus, Search, X } from "lucide-react";
import { api } from "../api";
import CourtSlotBooking from "./CourtSlotBooking";
import SessionCourtPhoto from "./SessionCourtPhoto";
import { courtKey, moveDate, defaultRentalPeople, rentalTimes } from "./courtSlots";
import "../styles/sessions.css";
import "../styles/courtRental.css";

const today = () => new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Ho_Chi_Minh" }).format(new Date());
const money = value => value.toLocaleString("vi-VN", { style: "currency", currency: "VND" });
const dateLabel = date => new Date(date + "T12:00:00").toLocaleDateString("vi-VN", {
  weekday: "long", day: "numeric", month: "long", year: "numeric",
});

function BookingDialog({ initial, calendar, sport, venue, user, onLogin, onClose, onReserved }) {
  const dialog = useRef(null);
  const [date, setDate] = useState(initial.date);
  const [requestedStart, setStart] = useState(initial.start);
  const [requestedEnd, setEnd] = useState(initial.end);
  const [times, setTimes] = useState(null);
  const [people, setPeople] = useState(defaultRentalPeople);
  const [weeks, setWeeks] = useState(1);
  const [referee, setReferee] = useState(false);
  const [choice, setChoice] = useState("");
  const [quotes, setQuotes] = useState(null);
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [retry, setRetry] = useState(0);

  useEffect(() => {
    const element = dialog.current;
    element.showModal();
    return () => element.close();
  }, []);

  function changeQuote(setter, value, reloadTimes = false) {
    setQuotes(null);
    setError("");
    if (reloadTimes) setTimes(null);
    setter(value);
  }

  useEffect(() => {
    if (!date) return;
    const controller = new AbortController();
    api.searchCourtRentals({ date, calendarDays: 1, people, weeks,
      ...(sport && { sport }), ...(initial.sportId && { sportId: initial.sportId }) }, controller.signal)
      .then(data => {
        if (!controller.signal.aborted) setTimes(rentalTimes(data, date, weeks, venue, initial.sportId));
      }).catch(err => {
        if (!controller.signal.aborted) setError(err.message || "Chưa tải được giờ trống.");
      });
    return () => controller.abort();
  }, [date, people, weeks, sport, venue, retry, initial.sportId]);

  const start = times?.has(requestedStart) ? requestedStart : "";
  const ends = times?.get(start) || [];
  const end = ends.includes(requestedEnd) ? requestedEnd : ends[0] || "";

  useEffect(() => {
    if (!start || !end || !date) return;
    const controller = new AbortController();
    const timer = setTimeout(async () => {
      try {
        const data = await api.searchCourtRentals({ date, start, end, people, weeks,
          ...(sport && { sport }), ...(initial.sportId && { sportId: initial.sportId }) }, controller.signal);
        if (!controller.signal.aborted) setQuotes(data.courts.filter(c => !venue || c.venueName === venue));
      } catch (err) {
        if (!controller.signal.aborted) setError(err.message || "Chưa thể tải giá thuê. Vui lòng thử lại.");
      }
    }, 180);
    return () => { clearTimeout(timer); controller.abort(); };
  }, [date, start, end, weeks, people, sport, venue, retry, initial.sportId]);

  const selected = quotes?.find(c => courtKey(c) === choice) || (!choice && quotes?.[0]);
  const preview = selected || calendar.courts.find(c => courtKey(c) === choice);
  async function book(event) {
    event.preventDefault();
    if (!selected || busy) return;
    if (!user) { onLogin?.(); return; }
    setBusy(true);
    try {
      const result = await api.bookCourtRental({
        date, start, end, people, weeks, needsReferee: referee, courtId: selected.courtId,
        sportId: selected.sportId, expectedAmountVnd: selected.amountVnd,
      });
      onReserved({ ...result, courtName: selected.courtName, date, start, end, weeks });
    } catch (err) {
      setQuotes(null);
      setError(err.message || "Không thể giữ sân. Vui lòng tìm lại.");
      setBusy(false);
    }
  }

  return <dialog className="booking-dialog" ref={dialog} aria-labelledby="booking-title"
    onCancel={event => { event.preventDefault(); if (!busy) onClose(); }}>
    <form onSubmit={book}>
      <div className="booking-head">
        {preview && <SessionCourtPhoto session={preview} detail />}
        <div><h2 id="booking-title">{preview?.courtName || "Đặt sân"}</h2>
          <span>{preview?.venueName || venue || "Tất cả cơ sở"}</span></div>
        <button type="button" aria-label="Đóng" disabled={busy} onClick={onClose}><X size={21} /></button>
      </div>
      <fieldset disabled={busy}>
        <label className="booking-date">Ngày thuê<input type="date" required min={today()} value={date}
          onChange={e => changeQuote(setDate, e.target.value, true)} /></label>
        <label>Bắt đầu<select aria-label="Bắt đầu" required value={start} disabled={!times?.size}
          onChange={e => { changeQuote(setStart, e.target.value); setEnd(""); }}>
          <option value="" disabled>{times?.size === 0 ? "Hết giờ trống" : "Chọn giờ"}</option>
          {times && [...times.keys()].map(time => <option key={time}>{time}</option>)}
        </select></label>
        <label>Kết thúc<select aria-label="Kết thúc" required value={end} disabled={!start}
          onChange={e => changeQuote(setEnd, e.target.value)}>
          {!start && <option value="">Chọn giờ</option>}
          {ends.map(time => <option key={time}>{time}</option>)}
        </select></label>
        <label>Số người<select value={people} onChange={e => changeQuote(setPeople, Number(e.target.value), true)}>
          {Array.from({ length: 8 }, (_, i) => <option key={i} value={i + 1}>{i + 1} người</option>)}
        </select></label>
        <label>Lặp hằng tuần<select value={weeks} onChange={e => changeQuote(setWeeks, Number(e.target.value), true)}>
          <option value={1}>Một lần</option>
          {Array.from({ length: 11 }, (_, i) => <option key={i + 2} value={i + 2}>{i + 2} tuần</option>)}
        </select></label>
        <label className="booking-court">Sân phù hợp
          <select value={selected ? courtKey(selected) : ""} onChange={e => setChoice(e.target.value)}>
            {!selected && <option value="">Chọn sân</option>}
            {quotes?.map(c => <option key={courtKey(c)} value={courtKey(c)}>
              {c.courtName} · {money(c.amountVnd)}
            </option>)}
          </select>
        </label>
        <label className="booking-referee"><input type="checkbox" checked={referee}
          onChange={e => setReferee(e.target.checked)} /> Cần trọng tài</label>
      </fieldset>
      <div className="booking-status" aria-live="polite">
        {error && <p role="alert">{error} <button type="button" onClick={() => changeQuote(setRetry, retry + 1, true)}>Tìm lại</button></p>}
        {!error && !times && <span>Đang tải giờ trống…</span>}
        {times?.size === 0 && <p>Không có giờ trống đủ {weeks} buổi. Hãy đổi ngày hoặc số tuần.</p>}
        {times?.size > 0 && !start && <span>Chọn giờ bắt đầu để xem giá thuê.</span>}
        {!error && start && !quotes && <span>Đang kiểm tra lịch sân…</span>}
        {quotes?.length === 0 && <p>Không có sân trống đủ {weeks} buổi. Hãy đổi thời gian hoặc số tuần.</p>}
        {quotes?.length > 0 && !selected && <p>Sân vừa chọn đã bận. Chọn sân khác trong danh sách.</p>}
        {selected && <div className="booking-price"><span>Tổng tiền · {weeks} buổi</span>
          <strong>{money(selected.amountVnd)}</strong></div>}
        <small>Thời lượng từ {calendar.minMinutes} đến {calendar.maxMinutes} phút mỗi buổi.</small>
      </div>
      <button className="booking-submit" type="submit" disabled={busy || !selected}>
        {busy ? "Đang giữ sân…" : user ? "Xác nhận đặt sân" : "Đăng nhập để đặt sân"}
      </button>
    </form>
  </dialog>;
}

export default function CourtRentalView({ user, onLogin, onPayment }) {
  const [date, setDate] = useState(today);
  const [week, setWeek] = useState(false);
  const [sport, setSport] = useState("");
  const [venue, setVenue] = useState("");
  const [court, setCourt] = useState("");
  const [calendar, setCalendar] = useState(null);
  const [draft, setDraft] = useState(null);
  const [result, setResult] = useState(null);
  const [error, setError] = useState("");
  const [refresh, setRefresh] = useState(0);
  const weekday = new Date(date + "T12:00:00").getDay();
  const firstDay = week ? moveDate(date, -((weekday + 6) % 7)) : date;

  useEffect(() => {
    const controller = new AbortController();
    api.searchCourtRentals({ date: firstDay, calendarDays: week ? 7 : 1, people: defaultRentalPeople,
      ...(sport && { sport }) }, controller.signal)
      .then(data => {
        if (controller.signal.aborted) return;
        setCalendar(data);
        setError("");
      }).catch(err => {
        if (!controller.signal.aborted) setError(err.message || "Không tải được lịch sân.");
      });
    return () => controller.abort();
  }, [firstDay, week, sport, refresh]);

  function navigate(next) {
    if (!next || next === date) return;
    if (!week || next < firstDay || next > moveDate(firstDay, 6)) setCalendar(null);
    setDate(next);
    setError("");
  }

  const venues = [...new Set(calendar?.courts.map(c => c.venueName))];
  const currentVenue = venues.includes(venue) ? venue : venues.reduce((best, name) => {
    const count = value => calendar.courts.filter(c => c.venueName === value).length;
    return count(name) > count(best) ? name : best;
  }, venues[0]);
  const courts = calendar?.courts.filter(c => c.venueName === currentVenue) || [];
  courts.sort((a, b) => a.courtName.localeCompare(b.courtName, "vi"));
  const options = [...new Map(courts.map(c => [courtKey(c), c])).values()];
  const activeCourt = options.find(c => courtKey(c) === court) || options[0];
  const nextDate = offset => navigate(moveDate(date, offset * (week ? 7 : 1)));

  if (result) return <section className="court-rental" role="status">
    <h2>Đã giữ {result.courtName} · {money(result.amountVnd)}</h2>
    <p>{dateLabel(result.date)} · {result.start}–{result.end} · {result.weeks} buổi</p>
    <p>Thanh toán trước {new Date(result.expiresAt).toLocaleTimeString("vi-VN", { timeZone: "Asia/Ho_Chi_Minh" })}</p>
    <button className="button button-primary" onClick={() => onPayment(result.orderId)}>Tiếp tục thanh toán</button>
  </section>;

  return <section className="rental-planner" aria-label="Thuê sân riêng">
    <div className="planner-title">
      <div><h1>Lịch đặt sân</h1><span>Bấm + tại giờ trống để đặt sân</span></div>
      <button className="planner-add" disabled={!calendar} onClick={() => setDraft({
        date: date < today() ? today() : date, start: "", end: "",
        sportId: week ? activeCourt?.sportId : undefined,
      })}><Plus size={19} /> Đặt sân</button>
    </div>
    <div className="planner-controls">
      <div className="planner-navigation">
        <button onClick={() => navigate(today())}>Hôm nay</button>
        <button aria-label="Trước" onClick={() => nextDate(-1)}><ChevronLeft size={18} /></button>
        <button aria-label="Sau" onClick={() => nextDate(1)}><ChevronRight size={18} /></button>
        <label className="planner-date"><CalendarDays size={17} />
          {week ? firstDay.slice(8) + "/" + firstDay.slice(5, 7) + " – " + moveDate(firstDay, 6).split("-").reverse().join("/") : dateLabel(date)}
          <input aria-label="Ngày xem lịch" type="date" value={date} onChange={e => navigate(e.target.value)}
            onClick={event => event.currentTarget.showPicker?.()} />
        </label>
      </div>
      <div className="planner-filters">
        {venues.length > 1 && <select aria-label="Cơ sở" value={currentVenue} onChange={e => setVenue(e.target.value)}>
          {venues.map(name => <option key={name}>{name}</option>)}
        </select>}
        <select aria-label="Môn thể thao" value={sport} onChange={e => { setSport(e.target.value); setCalendar(null); }}>
          <option value="">Tất cả bộ môn</option><option value="badminton">Cầu lông</option><option value="pickleball">Pickleball</option>
        </select>
        {week && activeCourt && <select aria-label="Sân" value={courtKey(activeCourt)} onChange={e => setCourt(e.target.value)}>
          {options.map(c => <option key={courtKey(c)} value={courtKey(c)}>{c.courtName}</option>)}
        </select>}
        <div className="planner-switch">
          {["Ngày", "Tuần"].map((text, index) => <button key={text} aria-pressed={week === Boolean(index)}
            onClick={() => { if (week !== Boolean(index)) { setCalendar(null); setWeek(Boolean(index)); } }}>{text}</button>)}
        </div>
      </div>
    </div>
    <div className="planner-legend">
      <span>Trống</span><span>Đã có lịch</span><span>Không mở đặt</span><span>Đã qua</span>
      <button disabled={!calendar} onClick={() => setDraft({ date: date < today() ? today() : date, start: "", end: "" })}>
        <Search size={16} /> Tìm theo giờ
      </button>
    </div>
    {error && <p role="alert">{error} <button onClick={() => setRefresh(refresh + 1)}>Tải lại</button></p>}
    {!calendar && !error && <p role="status">Đang tải lịch sân…</p>}
    {calendar && !courts.length && <p>Ngày này chưa có lịch sân. Hãy chọn ngày khác.</p>}
    {week && activeCourt && <div className="schedule-week-court">
      <SessionCourtPhoto session={activeCourt} />
      <strong>{activeCourt.courtName}</strong>
    </div>}
    {courts.length > 0 && <CourtSlotBooking key={firstDay + currentVenue + sport} courts={courts}
      week={week} firstDay={firstDay} activeCourt={courtKey(activeCourt)}
      minMinutes={calendar.minMinutes} maxMinutes={calendar.maxMinutes}
      onChoose={(chosen, start, end) => setDraft({ date: chosen.date, start, end, sportId: chosen.sportId })} />}
    {draft && <BookingDialog initial={draft} calendar={calendar} venue={currentVenue} sport={sport}
      user={user} onLogin={onLogin} onClose={() => setDraft(null)} onReserved={setResult} />}
  </section>;
}
