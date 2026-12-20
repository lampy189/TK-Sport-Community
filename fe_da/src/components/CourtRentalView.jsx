import { useEffect, useState } from "react";
import { api } from "../api";
import CourtSlotBooking from "./CourtSlotBooking";
import "../styles/sessions.css";

export default function CourtRentalView({ user, onLogin, onPayment }) {
  const [date, setDate] = useState(() => new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Ho_Chi_Minh" }).format(new Date()));
  const [sport, setSport] = useState("ALL");
  const [sessions, setSessions] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  async function loadSessions() {
    setLoading(true);
    setError("");
    try {
      const data = await api.getSessions({ date, ...(sport === "ALL" ? {} : { sport }) });
      setSessions(Array.isArray(data) ? data : []);
    } catch {
      setSessions([]);
      setError("Chưa thể tải lịch sân. Vui lòng thử lại.");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadSessions();
  }, [user, date, sport]);

  return <>
    <section className="session-filters" aria-label="Bộ lọc sân thuê riêng">
      <label>Môn thể thao{" "}
        <select value={sport} onChange={event => setSport(event.target.value)} disabled={loading}>
          <option value="ALL">Tất cả bộ môn</option>
          <option value="badminton">Cầu lông</option>
          <option value="pickleball">Pickleball</option>
        </select>
      </label>
      <button className="button button-secondary" disabled={loading} onClick={loadSessions}>Tải lại</button>
    </section>
    <CourtSlotBooking key={date + "-" + sport} sessions={sessions} loading={loading} error={error}
      user={user} onLogin={onLogin} onPayment={onPayment} onRefresh={loadSessions}
      selectedDate={date} onDateChange={setDate} />
  </>;
}

