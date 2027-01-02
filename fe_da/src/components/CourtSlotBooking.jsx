import { Plus } from "lucide-react";
import { useEffect, useState } from "react";
import SessionCourtPhoto from "./SessionCourtPhoto";
import { courtKey, minutes, clock, moveDate, freeHours } from "./courtSlots";

export default function CourtSlotBooking({ courts, week, firstDay, activeCourt, onChoose, minMinutes, maxMinutes }) {
  const columns = week
    ? Array.from({ length: 7 }, (_, index) => {
      const date = moveDate(firstDay, index);
      return { date, court: courts.find(c => courtKey(c) === activeCourt && c.date === date) };
    })
    : courts.map(court => ({ court, date: court.date }));
  const periods = columns.flatMap(({ court }) => court ? [...court.windows, ...court.busy] : []);
  const from = Math.floor(Math.min(7 * 60, ...periods.map(w => minutes(w.start))) / 60);
  const to = periods.length ? Math.ceil(Math.max(...periods.map(w => minutes(w.end))) / 60) : 22;
  const position = (start, end) => ({
    top: (start - from * 60) / ((to - from) * 60) * 100 + "%",
    height: (end - start) / ((to - from) * 60) * 100 + "%",
  });

  const [timestamp, setTimestamp] = useState(Date.now);
  useEffect(() => {
    const timer = setInterval(() => setTimestamp(Date.now()), 30000);
    return () => clearInterval(timer);
  }, []);
  const now = new Date(timestamp + 7 * 3600000).toISOString();
  const today = now.slice(0, 10);
  const currentMinute = minutes(now.slice(11)) + 1;

  return <div className="schedule-scroll" aria-label="Lịch sân" tabIndex={0}>
    <div className={week ? "schedule-grid" : "schedule-grid schedule-day"}
      style={{ "--columns": columns.length, "--hours": to - from }}>
      <div className="schedule-corner">Giờ</div>
      {columns.map(({ court, date }) => <div className="schedule-heading" key={week ? date : courtKey(court)}>
        {week ? <>
          <span>{new Date(date + "T12:00:00").toLocaleDateString("vi-VN", { weekday: "long" })}</span>
          <strong>{date.slice(8)}/{date.slice(5, 7)}</strong>
        </> : <>
          <SessionCourtPhoto session={court} />
          <strong>{court.courtName}</strong>
        </>}
      </div>)}
      <div className="schedule-times">
        {Array.from({ length: to - from }, (_, i) => <span key={i}>{clock((from + i) * 60)}</span>)}
      </div>
      {columns.map(({ court, date }) => <div className="schedule-column" key={week ? date : courtKey(court)}>
        {date <= today && <div className="schedule-past"
          style={position(from * 60, date < today ? to * 60 : Math.max(from * 60, Math.min(to * 60, currentMinute)))} />}
        {court?.busy.map((period, index) => <div key={index} className="schedule-busy"
          style={position(minutes(period.start), minutes(period.end))}>
          <strong>Đã có lịch</strong>
          <span>{period.start.slice(0, 5)} – {period.end.slice(0, 5)}</span>
        </div>)}
        {court && date >= today && freeHours(court.windows, minMinutes, date === today ? currentMinute : 0).map(({ start, end, until }) => {
          const time = clock(start);
          const label = "Đặt " + court.courtName + " ngày " + date.split("-").reverse().join("/") + " lúc " + time;
          return <button type="button" className="schedule-free" key={start} style={position(start, end)}
            aria-label={label} title={label} onClick={() => {
              const duration = Math.max(minMinutes, Math.min(60, maxMinutes));
              onChoose(court, time, clock(Math.min(until, start + duration)));
            }}>
            <span>{time}</span><Plus size={17} strokeWidth={2.4} aria-hidden="true" />
          </button>;
        })}
      </div>)}
    </div>
  </div>;
}
