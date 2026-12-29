import test from 'node:test';
import assert from 'node:assert/strict';
import { period, comparisonPeriod, difference } from './periods.js';

test('Sunday and Monday of the same week cross a year boundary', () => {
  const week = period('week', '2027-01-03');
  assert.deepEqual(week, { from: '2026-12-28', to: '2027-01-03' });
  assert.deepEqual(period('week', '2026-12-28'), week);
  assert.deepEqual(comparisonPeriod(week, 'week'), { from: '2026-12-21', to: '2026-12-27' });
  assert.deepEqual(comparisonPeriod(week, 'week', '2026-12-09'), { from: '2026-12-07', to: '2026-12-13' });
});

test('Single day and arbitrary comparison dates include leap day', () => {
  const day = period('day', '2024-03-01');
  assert.deepEqual(comparisonPeriod(day, 'day'), { from: '2024-02-29', to: '2024-02-29' });
  assert.deepEqual(comparisonPeriod(day, 'day', '2024-01-01'), period('day', '2024-01-01'));
});

test('Custom ranges compare equal numbers of days', () => {
  const range = period('custom', '2026-12-22', '2026-12-28');
  assert.deepEqual(comparisonPeriod(range, 'custom'), { from: '2026-12-15', to: '2026-12-21' });
  assert.deepEqual(comparisonPeriod(range, 'custom', '2026-11-30'), { from: '2026-11-30', to: '2026-12-06' });
  assert.equal(period('custom', '2026-12-22', '2026-12-21'), null);
  assert.equal(period('custom', '2024-01-01', '2025-01-01'), null);
  assert.equal(comparisonPeriod(range, 'week', ''), null);
});

test('Changes handle zero, losses and unreported occupancy', () => {
  assert.deepEqual(difference(150, 100), { change: 50, percent: 50 });
  assert.deepEqual(difference(0, 100), { change: -100, percent: -100 });
  assert.equal(difference(1, 0).percent, null);
  assert.equal(difference(10, -5).percent, null);
  assert.equal(difference(null, 50), null);
});

test('Calendar months honor leap years, year boundaries and selected comparisons', () => {
  const march = period('month', '2024-03-31');
  assert.deepEqual(march, { from: '2024-03-01', to: '2024-03-31' });
  assert.deepEqual(comparisonPeriod(march, 'month'), { from: '2024-02-01', to: '2024-02-29' });
  assert.deepEqual(comparisonPeriod(march, 'month', '2025-02-10'), { from: '2025-02-01', to: '2025-02-28' });
  assert.deepEqual(period('month', '2026-04-12'), { from: '2026-04-01', to: '2026-04-30' });
  assert.deepEqual(comparisonPeriod(period('month', '2026-01-11'), 'month'), { from: '2025-12-01', to: '2025-12-31' });
  assert.equal(comparisonPeriod(march, 'month', ''), null);
});
