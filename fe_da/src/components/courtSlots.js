export const defaultRentalPeople = 2;
export const courtKey = court => court.courtId + "-" + court.sportId;
export const minutes = time => Number(time.slice(0, 2)) * 60 + Number(time.slice(3, 5));
export const clock = value => String(Math.floor(value / 60)).padStart(2, "0") + ":" + String(value % 60).padStart(2, "0");
export const moveDate = (date, days) => {
  const result = new Date(date + "T12:00:00Z");
  result.setUTCDate(result.getUTCDate() + days);
  return result.toISOString().slice(0, 10);
};

export function freeHours(windows, minimum, earliest = 0) {
  const periods = [];
  for (const window of windows) {
    const start = minutes(window.start);
    const end = minutes(window.end);
    const previous = periods.at(-1);
    if (previous?.end === start && previous.capacity === window.capacity) previous.end = end;
    else periods.push({ start, end, capacity: window.capacity });
  }
  const hours = [];
  for (const period of periods) {
    const firstHour = Math.ceil(Math.max(period.start, earliest) / 60) * 60;
    for (let start = firstHour; start + minimum <= period.end; start += 60) {
      hours.push({ start, end: Math.min(period.end, start + 60), until: period.end });
    }
  }
  return hours;
}

export function rentalTimes(calendar, date, weeks, venue, sportId) {
  const { minMinutes, maxMinutes } = calendar;
  const options = new Map();
  const courts = calendar.courts.filter(c => (!venue || c.venueName === venue) && (!sportId || c.sportId === sportId));
  for (const court of courts.filter(c => c.date === date)) {
    const days = Array.from({ length: weeks }, (_, i) => {
      const day = courts.find(c => courtKey(c) === courtKey(court) && c.date === moveDate(date, i * 7));
      return freeHours(day?.windows || [], minMinutes);
    });
    for (const hour of days[0]) {
      const end = Math.min(hour.start + maxMinutes, ...days.map(day => day.find(h => h.start === hour.start)?.until ?? 0));
      if (end - hour.start < minMinutes) continue;
      const key = clock(hour.start);
      options.set(key, Math.max(end, options.get(key) || 0));
    }
  }
  return new Map([...options].sort().map(([start, until]) => {
    const ends = [];
    const begin = minutes(start);
    for (let end = begin + 60; end <= until; end += 60) {
      if (end - begin >= minMinutes) ends.push(clock(end));
    }
    if (!ends.length) ends.push(clock(until));
    return [start, ends];
  }));
}

export const slotStart = s => Date.parse(`${s.sessionDate}T${s.startTime}+07:00`);
export function availableCourtSlots(sessions, now = Date.now()) {
  return sessions.filter(s => s.occupiedPlaces === 0 && s.capacity > 0 && s.capacity <= 8 && s.priceVnd > 0
    && ['open', 'published'].includes(s.status?.toLowerCase()) && slotStart(s) > now)
    .sort((a, b) => slotStart(a) - slotStart(b));
}
export function consecutiveSlots(slots) {
  if (!slots.length || new Set(slots.map(s => s.id)).size !== slots.length) return false;
  const sorted = [...slots].sort((a, b) => slotStart(a) - slotStart(b));
  return sorted.every((s, i) => s.courtId === sorted[0].courtId && s.sportId === sorted[0].sportId
    && s.sessionDate === sorted[0].sessionDate && (!i || sorted[i - 1].endTime === s.startTime));
}

export function durationOptions(slots, startId) {
  const first = slots.find(s => s.id === startId);
  if (!first) return [];
  const chain = [first];
  const options = [];
  while (chain.length <= 12) {
    const last = chain.at(-1);
    const minutes = (Date.parse(`${last.sessionDate}T${last.endTime}+07:00`) - slotStart(first)) / 60000;
    if (!(minutes > 0)) break;
    options.push({ slots: [...chain], minutes, endTime: last.endTime });
    const next = slots.find(s => s.courtId === first.courtId && s.sportId === first.sportId
      && s.sessionDate === first.sessionDate && s.startTime === last.endTime && !chain.some(c => c.id === s.id));
    if (!next) break;
    chain.push(next);
  }
  return options;
}
