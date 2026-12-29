const day = 86400000;
const iso = time => new Date(time).toISOString().slice(0, 10);

export function period(mode, from, to = from) {
  if (!from || (mode === 'custom' && !to)) return null;
  let start = Date.parse(from);
  let end = mode === 'custom' ? Date.parse(to) : start;
  if (mode === 'month') {
    const date = new Date(start);
    start = date.setUTCDate(1);
    end = date.setUTCMonth(date.getUTCMonth() + 1, 0);
  }
  if (mode === 'week') {
    start -= ((new Date(start).getUTCDay() + 6) % 7) * day;
    end = start + 6 * day;
  }
  if (!Number.isFinite(start + end) || end < start || end - start >= 366 * day ||
      start < Date.parse('0001-01-02') || end >= Date.parse('9999-12-31')) return null;
  return { from: iso(start), to: iso(end) };
}

export function comparisonPeriod(range, mode, anchor) {
  if (!range) return null;
  if (mode === 'month') return period('month', anchor ?? iso(Date.parse(range.from) - day));
  const duration = Date.parse(range.to) - Date.parse(range.from);
  if (anchor !== undefined) {
    if (!anchor) return null;
    if (mode === 'week') return period('week', anchor);
    return period('custom', anchor, iso(Date.parse(anchor) + duration));
  }
  const end = Date.parse(range.from) - day;
  return period('custom', iso(end - duration), iso(end));
}

export function difference(current, previous) {
  if (current == null || previous == null) return null;
  const change = current - previous;
  return { change, percent: previous > 0 ? change / previous * 100 : null };
}
