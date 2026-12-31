import { OngoingSessions } from "../pages/late-entry/LateEntrySales";
import { sessionAverageSkill } from "../config/skillScale";
import { DEFAULT_TIME_SLOTS } from "../config/sessionTimeSlots";
import PaginatedList from './ui/PaginatedList';
import { useState, useEffect, useMemo } from "react";
import { CalendarDays, CalendarRange, ChevronLeft, ChevronRight, Clock, List, MapPin, Users, Sparkles, ArrowRight, SlidersHorizontal, Ticket } from "lucide-react";
import StatePanel from "./ui/StatePanel";
import SessionCourtPhoto from "./SessionCourtPhoto";
import "../styles/sessions.css";
import { api } from "../api";
import { sessionTime } from "../pages/sessions/sessionTime";
function parseTimeToMinutes(rawTime) {
  if (!rawTime) return null;
  const clean = String(rawTime).trim().slice(0, 5);
  const parts = clean.split(":").map(n => parseInt(n, 10));
  if (parts.length < 2 || parts.some(n => Number.isNaN(n))) return null;
  return parts[0] * 60 + parts[1];
}
function getDurationMinutes(item) {
  if (!item) return 120;
  if (typeof item.durationMinutes === "number" && item.durationMinutes > 0) {
    return item.durationMinutes;
  }
  const startStr = item.startTime || (item.timeLabel || item.label || "").split("-")[0]?.trim();
  const endStr = item.endTime || (item.timeLabel || item.label || "").split("-")[1]?.trim();
  const sMin = parseTimeToMinutes(startStr);
  const eMin = parseTimeToMinutes(endStr);
  if (sMin != null && eMin != null && eMin > sMin) {
    return eMin - sMin;
  }
  return 120;
}
const WEEKDAY_LABELS = [{
  short: "Mon",
  vi: "Thứ 2"
}, {
  short: "Tue",
  vi: "Thứ 3"
}, {
  short: "Wed",
  vi: "Thứ 4"
}, {
  short: "Thu",
  vi: "Thứ 5"
}, {
  short: "Fri",
  vi: "Thứ 6"
}, {
  short: "Sat",
  vi: "Thứ 7"
}, {
  short: "Sun",
  vi: "CN"
}];
function parseLocalDate(dateStr) {
  if (!dateStr) return new Date();
  const parts = dateStr.split("-").map(n => parseInt(n, 10));
  if (parts.length === 3 && parts.every(n => !Number.isNaN(n))) {
    return new Date(parts[0], parts[1] - 1, parts[2], 12, 0, 0);
  }
  return new Date();
}
function getMondayOfWeek(dateObj) {
  const d = new Date(dateObj.getFullYear(), dateObj.getMonth(), dateObj.getDate(), 12, 0, 0);
  const day = d.getDay(); // 0 = Sun, 1 = Mon, ...
  const diff = day === 0 ? -6 : 1 - day;
  d.setDate(d.getDate() + diff);
  return d;
}
function addDays(dateObj, days) {
  const d = new Date(dateObj.getFullYear(), dateObj.getMonth(), dateObj.getDate(), 12, 0, 0);
  d.setDate(d.getDate() + days);
  return d;
}
function toIsoDateString(dateObj) {
  const y = dateObj.getFullYear();
  const m = String(dateObj.getMonth() + 1).padStart(2, "0");
  const d = String(dateObj.getDate()).padStart(2, "0");
  return `${y}-${m}-${d}`;
}
function formatDayMonth(dateObj) {
  const d = String(dateObj.getDate()).padStart(2, "0");
  const m = String(dateObj.getMonth() + 1).padStart(2, "0");
  return `${d}/${m}`;
}
function getIsoWeekInfo(dateObj) {
  const d = new Date(Date.UTC(dateObj.getFullYear(), dateObj.getMonth(), dateObj.getDate()));
  const dayNum = d.getUTCDay() || 7;
  d.setUTCDate(d.getUTCDate() + 4 - dayNum);
  const yearStart = new Date(Date.UTC(d.getUTCFullYear(), 0, 1));
  const weekNo = Math.ceil(((d - yearStart) / 86400000 + 1) / 7);
  return {
    week: weekNo,
    year: d.getUTCFullYear()
  };
}
function getSlotPeriodTag(slot) {
  const raw = slot.startTime || slot.label || "";
  const hour = parseInt(raw.slice(0, 2), 10);
  if (Number.isNaN(hour)) return "";
  if (hour < 11) return "Sáng";
  if (hour < 13) return "Trưa";
  if (hour < 18) return "Chiều";
  return "Tối";
}
function formatSlotTimeRange(slot) {
  if (slot.label) return slot.label;
  const start = (slot.startTime || "").slice(0, 5);
  const end = (slot.endTime || "").slice(0, 5);
  return start && end ? `${start} - ${end}` : "";
}
function getSessionStartMs(s) {
  if (!s?.sessionDate) return 0;
  const time = (s.startTime || s.timeLabel?.split("-")[0] || "").trim().slice(0, 5);
  return time ? sessionTime(s.sessionDate, time) : 0;
}
function isSessionPastStart(s, nowMs = Date.now()) {
  const startMs = getSessionStartMs(s);
  return startMs > 0 && startMs <= nowMs;
}
function isSessionFull(s) {
  const availableSlots = s.availableSlots ?? s.capacity - s.occupiedPlaces;
  return availableSlots <= 0;
}
export function BrowseSessionsView({
  user,
  onSelectSession,
  onMoreOngoing,
  onSelectOngoing,
  onNavigate,
  initialSport = "ALL"
}) {
  const [sessions, setSessions] = useState([]);
  const [timeSlots, setTimeSlots] = useState(DEFAULT_TIME_SLOTS);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState(null);

  // View mode: "list" (normal cards) | "timetable" (weekly slot timetable)
  const [viewMode, setViewMode] = useState("list");
  const [weekMonday, setWeekMonday] = useState(() => getMondayOfWeek(new Date()));

  // Filters state
  const [selectedSport, setSelectedSport] = useState(initialSport);
  const [selectedDate, setSelectedDate] = useState("");
  const [selectedSlot, setSelectedSlot] = useState("ALL");
  const [showSuggestions, setShowSuggestions] = useState(false);

  // Load time slots once. Session APIs use the signed-in center.
  useEffect(() => {
    let active = true;
    api.getTimeSlots().then(data => {
      if (active && Array.isArray(data) && data.length > 0) {
        setTimeSlots(data);
      }
    }).catch(() => {
      /* Fallback to DEFAULT_TIME_SLOTS when offline */
    });
    return () => {
      active = false;
    };
  }, []);
  useEffect(() => {
    loadSessions();
  }, [user, selectedSport, selectedDate, selectedSlot]);
  async function loadSessions() {
    setLoading(true);
    setError(null);
    try {
      const params = {};
      if (selectedSport !== "ALL") {
        params.sport = selectedSport;
      }
      if (selectedDate) {
        params.date = selectedDate;
      }
      if (selectedSlot !== "ALL") {
        params.timeSlotId = selectedSlot;
      }
      const data = await api.getSessions(params);
      setSessions(Array.isArray(data) ? data : []);
    } catch (err) {
      console.error("loadSessions error:", err);
      setError("Chưa thể tải buổi chơi. Vui lòng kiểm tra kết nối và thử lại.");
    } finally {
      setLoading(false);
    }
  }
  function handleDateFilterChange(val) {
    val = val || new Intl.DateTimeFormat('sv-SE', { timeZone: 'Asia/Ho_Chi_Minh' }).format(new Date());
    setSelectedDate(val);
    if (val) {
      setWeekMonday(getMondayOfWeek(parseLocalDate(val)));
    }
  }
  function shiftWeek(offsetWeeks) {
    if (selectedDate) {
      setSelectedDate("");
    }
    setWeekMonday(prev => addDays(prev, offsetWeeks * 7));
  }
  function jumpToCurrentWeek() {
    if (selectedDate) {
      setSelectedDate("");
    }
    setWeekMonday(getMondayOfWeek(new Date()));
  }
  function jumpToDateWeek(dateStr) {
    if (!dateStr) return;
    if (selectedDate && selectedDate !== dateStr) {
      setSelectedDate("");
    }
    setWeekMonday(getMondayOfWeek(parseLocalDate(dateStr)));
  }
  function formatPrice(val) {
    return new Intl.NumberFormat("vi-VN", {
      style: "currency",
      currency: "VND"
    }).format(val);
  }
  function formatSessionDate(dateStr) {
    if (!dateStr) return "";
    try {
      const parts = dateStr.split("-");
      if (parts.length === 3) {
        const year = parseInt(parts[0], 10);
        const month = parseInt(parts[1], 10);
        const day = parseInt(parts[2], 10);
        return `${day.toString().padStart(2, "0")}/${month.toString().padStart(2, "0")}/${year}`;
      }
    } catch {
      /* Keep the original date when formatting is unavailable. */
    }
    return dateStr;
  }
  function getSessionTitle(s) {
    if (s.sportName === "Badminton") {
      if (s.timeLabel?.includes("18:00")) return "Cầu lông sau giờ làm";
      if (s.timeLabel?.includes("20:00")) return "Cầu lông phong trào tối";
      return "Giao lưu cầu lông";
    } else {
      if (s.timeLabel?.includes("08:00")) return "Pickleball cuối tuần";
      return "Giao lưu Pickleball";
    }
  }
  const displayedSessions = useMemo(() => sessions.filter(s =>
    !isSessionPastStart(s) && (!showSuggestions || (s.skillDistance != null && s.priceVnd > 0))),
  [sessions, showSuggestions]);

  const openListSessions = useMemo(() => displayedSessions
    .filter(s => !isSessionFull(s) && !isSessionPastStart(s))
    .sort((a, b) => (showSuggestions ? a.skillDistance - b.skillDistance : 0) || getSessionStartMs(a) - getSessionStartMs(b)),
  [displayedSessions, showSuggestions]);

  // Build 7 days of the currently selected week (Monday -> Sunday)
  const todayIso = toIsoDateString(new Date());
  const currentWeekMondayIso = toIsoDateString(getMondayOfWeek(new Date()));
  const isViewingCurrentWeek = toIsoDateString(weekMonday) === currentWeekMondayIso;
  const weekInfo = getIsoWeekInfo(weekMonday);
  const weekDays = useMemo(() => {
    return WEEKDAY_LABELS.map((item, idx) => {
      const dateObj = addDays(weekMonday, idx);
      const iso = toIsoDateString(dateObj);
      return {
        ...item,
        dateObj,
        iso,
        dayMonth: formatDayMonth(dateObj),
        isToday: iso === todayIso,
        isSelectedDate: Boolean(selectedDate && iso === selectedDate)
      };
    });
  }, [weekMonday, todayIso, selectedDate]);

  // Visible time slots of the venue (all slots from dbo.time_slots, or filtered slot)
  const visibleTimeSlots = useMemo(() => {
    if (selectedSlot !== "ALL") {
      return timeSlots.filter(ts => String(ts.id) === String(selectedSlot));
    }
    return timeSlots;
  }, [timeSlots, selectedSlot]);

  // Sessions inside the currently viewed week
  const weekStartIso = weekDays[0].iso;
  const weekEndIso = weekDays[6].iso;
  const sessionsInSelectedWeek = useMemo(() => displayedSessions.filter(s => s.sessionDate >= weekStartIso && s.sessionDate <= weekEndIso), [displayedSessions, weekStartIso, weekEndIso]);

  // Nearest session date if the current week has no sessions (helps quick navigation)
  const nearestSessionWeek = useMemo(() => {
    if (sessionsInSelectedWeek.length > 0 || displayedSessions.length === 0) {
      return null;
    }
    const sorted = [...displayedSessions].sort((a, b) => (a.sessionDate || "").localeCompare(b.sessionDate || ""));
    const target = sorted.find(s => s.sessionDate >= todayIso) || sorted[sorted.length - 1];
    if (!target?.sessionDate) return null;
    const targetMonday = getMondayOfWeek(parseLocalDate(target.sessionDate));
    const targetSunday = addDays(targetMonday, 6);
    return {
      dateStr: target.sessionDate,
      label: `${formatDayMonth(targetMonday)} - ${formatDayMonth(targetSunday)}/${targetSunday.getFullYear()}`
    };
  }, [sessionsInSelectedWeek.length, displayedSessions, todayIso]);
  return <div className="sessions-page">
      <section className="session-filters" aria-label="Bộ lọc buổi chơi">
        <div className="filter-heading">
          <SlidersHorizontal size={18} />
          <strong>Tìm buổi chơi</strong>
        </div>
        <div className="filter-fields">
          <div className="filter-field">
            <label htmlFor="session-sport">Môn thể thao</label>
            <select id="session-sport" value={selectedSport} onChange={e => setSelectedSport(e.target.value)}>
              <option value="ALL">Tất cả bộ môn</option>
              <option value="Badminton">Cầu lông</option>
              <option value="Pickleball">Pickleball</option>
            </select>
          </div>
          <div className="filter-field">
            <label htmlFor="session-date">Ngày ra sân</label>
            <input id="session-date" type="date" value={selectedDate} onChange={e => handleDateFilterChange(e.target.value)} />
          </div>
          <div className="filter-field">
            <label htmlFor="session-slot">Khung giờ của sân</label>
            <select id="session-slot" value={selectedSlot} onChange={e => setSelectedSlot(e.target.value)}>
              <option value="ALL">Tất cả khung giờ</option>
              {timeSlots.map(slot => {
              const range = formatSlotTimeRange(slot);
              const period = getSlotPeriodTag(slot);
              return <option key={slot.id} value={String(slot.id)}>
                    {range}
                    {period ? ` (${period})` : ""}
                  </option>;
            })}
            </select>
          </div>
          <button className="button button-primary" onClick={loadSessions}>
            Tìm buổi chơi <ArrowRight size={16} />
          </button>
        </div>

        <div className="filter-footer">
          <button type="button" className="button button-secondary" aria-pressed={showSuggestions} onClick={() => {
            if (!showSuggestions) setViewMode("list");
            setShowSuggestions(!showSuggestions);
          }}><Sparkles size={15} aria-hidden="true" /> {showSuggestions ? "Xem tất cả buổi chơi" : "Gợi ý buổi chơi"}</button>
          <button className="text-button" onClick={() => {
          setSelectedSport("ALL");
          setSelectedDate("");
          setSelectedSlot("ALL");
          setShowSuggestions(false);
        }}>
            Đặt lại toàn bộ bộ lọc
          </button>
        </div>
      </section>

      {onMoreOngoing && <OngoingSessions onMore={onMoreOngoing} onSelectSession={onSelectOngoing} />}

      <div className="results-heading">
        <div className="results-heading-left">
          <h2>Xé vé</h2>
          <span role="status">
            {loading ? "Đang tìm buổi chơi…" : error ? "Chưa tải được dữ liệu" : viewMode === "timetable" ? `${sessionsInSelectedWeek.length} buổi trong tuần (${displayedSessions.length} tổng)` : `${openListSessions.length} buổi chơi đang mở`}
          </span>
        </div>
        <div className="view-mode-toggle" role="group" aria-label="Chế độ hiển thị lịch đấu">
          <button type="button" className={viewMode === "list" ? "view-mode-btn is-active" : "view-mode-btn"} aria-pressed={viewMode === "list"} onClick={() => setViewMode("list")}>
            <List size={15} />
            <span>Danh sách</span>
          </button>
          <button type="button" className={viewMode === "timetable" ? "view-mode-btn is-active" : "view-mode-btn"} aria-pressed={viewMode === "timetable"} onClick={() => setViewMode("timetable")}>
            <CalendarRange size={15} />
            <span>Thời gian biểu</span>
          </button>
        </div>
      </div>

      {loading ? <div className="session-grid" role="status" aria-label="Đang tải buổi chơi" aria-busy="true">
          {[1, 2, 3].map(i => <div key={i} className="session-skeleton">
              <span />
              <span />
              <span />
              <span />
            </div>)}
        </div> : error ? <StatePanel kind="error" title="Kết nối đang gián đoạn" description={error} action={<button className="button button-primary" onClick={loadSessions}>
              Thử lại
            </button>} /> : viewMode === "timetable" ? <section className="timetable-section" aria-label="Thời gian biểu theo tuần của sân">
          <div className="timetable-toolbar">
            <div className="timetable-week-picker">
              <label htmlFor="timetable-week-date">Chọn tuần</label>
              <div className="timetable-week-input-row">
                <span className="timetable-week-badge">
                  Tuần {weekInfo.week}, {weekInfo.year} (
                  {weekDays[0].dayMonth} - {weekDays[6].dayMonth})
                </span>
                <input id="timetable-week-date" type="date" aria-label="Chọn ngày bất kỳ để xem tuần tương ứng" value={toIsoDateString(weekMonday)} onChange={e => {
                if (e.target.value) jumpToDateWeek(e.target.value);
              }} />
              </div>
            </div>
            <div className="timetable-nav-buttons">
              <button type="button" className="timetable-nav-btn" onClick={() => shiftWeek(-1)}>
                <ChevronLeft size={15} />
                <span>Tuần trước</span>
              </button>
              <button type="button" className={isViewingCurrentWeek ? "timetable-nav-btn is-current" : "timetable-nav-btn"} onClick={jumpToCurrentWeek}>
                <CalendarDays size={15} />
                <span>Tuần này</span>
              </button>
              <button type="button" className="timetable-nav-btn" onClick={() => shiftWeek(1)}>
                <span>Tuần sau</span>
                <ChevronRight size={15} />
              </button>
            </div>
          </div>

          {nearestSessionWeek && <div className="timetable-quick-jump" role="status">
              <span>
                Tuần đang chọn ({weekDays[0].dayMonth} - {weekDays[6].dayMonth})
                chưa có lịch mở trên hệ thống.
              </span>
              <button type="button" className="text-button" onClick={() => jumpToDateWeek(nearestSessionWeek.dateStr)}>
                Xem tuần có lịch ({nearestSessionWeek.label}) →
              </button>
            </div>}

          <div className="timetable-card">
            <div className="timetable-card-header">
              <div>
                <h3>Lịch theo khung giờ sân</h3>
                <p>
                  Tuần ({weekDays[0].dayMonth} - {weekDays[6].dayMonth}/
                  {weekDays[6].dateObj.getFullYear()})
                </p>
              </div>
              <div className="timetable-legend" aria-label="Chú thích">
                <span className="legend-item">
                  <i className="legend-dot is-badminton" /> Cầu lông
                </span>
                <span className="legend-item">
                  <i className="legend-dot is-pickleball" /> Pickleball
                </span>
                <span className="legend-item">
                  <i className="legend-dot is-locked" /> Đã khóa (Qua giờ / Đủ chỗ)
                </span>
              </div>
            </div>

            <div className="timetable-scroll">
              <table className="timetable-table">
                <thead>
                  <tr>
                    <th scope="col" className="timetable-slot-col">
                      Khung giờ
                    </th>
                    {weekDays.map(day => <th scope="col" key={day.iso} className={day.isToday || day.isSelectedDate ? "timetable-day-col is-today" : "timetable-day-col"}>
                        <span className="day-title">
                          {day.vi}
                        </span>
                        <small className="day-subtitle">{day.dayMonth}</small>
                      </th>)}
                  </tr>
                </thead>
                <tbody>
                  {visibleTimeSlots.map((slot, slotIdx) => {
                  const rangeLabel = formatSlotTimeRange(slot);
                  const periodTag = getSlotPeriodTag(slot);
                  return <tr key={slot.id}>
                        <th scope="row" className="timetable-slot-cell">
                          <span className="slot-number">
                            Khung {slotIdx + 1}
                          </span>
                          <span className="slot-range">{rangeLabel}</span>
                          {periodTag && <small className="slot-period">Ca {periodTag}</small>}
                        </th>
                        {weekDays.map(day => {
                      const cellSessions = displayedSessions.filter(s => s.sessionDate === day.iso && (Number(s.timeSlotId) === Number(slot.id) || !s.timeSlotId && s.timeLabel === rangeLabel));
                      const available = cellSessions.filter(s => !isSessionFull(s) && !isSessionPastStart(s)).length;
                      const cards = <div className="timetable-cell-list">
                                  {cellSessions.map(s => {
                            const availableSlots = s.availableSlots ?? s.capacity - s.occupiedPlaces;
                            const isFull = availableSlots <= 0;
                            const isPast = isSessionPastStart(s);
                            const isLocked = isFull || isPast;
                            const isBadminton = s.sportName === "Badminton";
                            const averageLabel = sessionAverageSkill(s.averageSkillScore);
                            return <button type="button" key={s.id} disabled={isLocked} aria-disabled={isLocked} className={["timetable-event", isLocked ? "is-locked" : isBadminton ? "is-badminton" : "is-pickleball"].filter(Boolean).join(" ")} onClick={() => {
                              if (!isLocked) onSelectSession(s.id);
                            }} title={isPast ? "Buổi chơi đã qua thời điểm bắt đầu (Đã khóa)" : isFull ? "Buổi chơi đã đủ người (Đã khóa)" : `Xem chi tiết: ${getSessionTitle(s)} (${s.courtName})`}>

                                        <div className="timetable-event-title">
                                          <span>
                                            {isBadminton ? "Cầu lông" : "Pickleball"}{" "}
                                            - {averageLabel}
                                          </span>

                                        </div>
                                        <div className="timetable-event-meta">
                                          <MapPin size={12} />
                                          <span>{s.courtName}</span>
                                        </div>
                                        <div className="timetable-event-footer">
                                          <span className={isLocked ? "timetable-places is-locked" : "timetable-places"}>
                                            {isPast ? "Đã qua giờ" : isFull ? "Đã đủ chỗ" : `Còn ${availableSlots}/${s.capacity} chỗ`}
                                          </span>
                                          <span className="timetable-price">
                                            {formatPrice(s.priceVnd)}
                                          </span>
                                        </div>
                                      </button>;
                          })}
                                </div>;
                      return <td key={day.iso} className={day.isToday || day.isSelectedDate ? "timetable-cell is-today-col" : "timetable-cell"}>
                        {cellSessions.length === 0 ? <span className="timetable-empty" aria-label="Trống">–</span>
                          : cellSessions.length === 1 ? cards
                          : <details className="timetable-group">
                              <summary>
                                <strong>{cellSessions.length} buổi chơi</strong>
                                <small>{available ? `${available} buổi còn chỗ` : "Đã khóa đăng ký"}</small>
                              </summary>
                              {cards}
                            </details>}
                            </td>;
                    })}
                      </tr>;
                })}
                </tbody>
              </table>
            </div>
          </div>
        </section> : openListSessions.length === 0 ? <StatePanel title={showSuggestions ? "Chưa có gợi ý buổi chơi" : "Chưa tìm thấy buổi chơi đang mở"} description={showSuggestions ? "Gợi ý cần điểm cá nhân theo môn và buổi còn chỗ đã có người chơi có điểm." : "Chọn ngày khác hoặc xem thời gian biểu để xem toàn bộ lịch tuần."} action={<button className="button button-primary" onClick={() => {
        setSelectedSport("ALL");
        setSelectedDate("");
        setSelectedSlot("ALL");
        setShowSuggestions(false);
      }}>
              Xóa bộ lọc
            </button>} /> : <div className="session-list">
          <PaginatedList items={openListSessions}>{s => {
            const availableSlots = s.availableSlots ?? s.capacity - s.occupiedPlaces;
            const averageLabel = sessionAverageSkill(s.averageSkillScore);
            return (
              <article className="session-card session-list-row" key={s.id}>
                <SessionCourtPhoto session={s} />
                <div className="session-row-main">
                  <h3>{getSessionTitle(s)}</h3>
                  <ul className="session-meta">
                    <li><MapPin size={16} aria-hidden="true" /> <span>{s.courtName}{s.venueName ? ` · ${s.venueName}` : ""}</span></li>
                    <li><Clock size={16} aria-hidden="true" /> <span><strong>{s.timeLabel || `${s.startTime} - ${s.endTime}`}</strong> · {formatSessionDate(s.sessionDate)}</span></li>
                    <li><Users size={16} aria-hidden="true" /> <span>{averageLabel}</span></li>
                  </ul>
                  {showSuggestions && <span className="session-match">
                    <Sparkles size={14} aria-hidden="true" /> Chênh {(Number(s.skillDistance) / 10).toLocaleString("vi-VN", { maximumFractionDigits: 2 })} điểm
                  </span>}
                </div>
                <div className="session-row-booking">
                  <span className="session-status">Còn {availableSlots}/{s.capacity} chỗ</span>
                  <div className="session-price">{formatPrice(s.priceVnd)} <span>/ người</span></div>
                  <button type="button" className="button button-accent" onClick={() => onSelectSession(s.id)}>
                    Xem buổi chơi <ArrowRight size={16} aria-hidden="true" />
                  </button>
                </div>
              </article>
            );
          }}</PaginatedList>
        </div>}
      <aside className="tickets-callout">
        <span className="callout-icon">
          <Ticket size={24} />
        </span>
        <div>
          <strong>Lịch ra sân, luôn trong tầm tay.</strong>
          <p>Theo dõi vé và thông tin đăng ký của bạn tại một nơi.</p>
        </div>
        <button className="button button-secondary" onClick={() => onNavigate && onNavigate("tickets")}>
          Xem vé của tôi <ArrowRight size={16} />
        </button>
      </aside>
    </div>;
}
