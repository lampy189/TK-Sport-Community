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
