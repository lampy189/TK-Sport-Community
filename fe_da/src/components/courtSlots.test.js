import { test } from 'node:test';
import assert from 'node:assert/strict';
import { availableCourtSlots, consecutiveSlots, durationOptions, rentalTimes } from './courtSlots.js';

test('end times follow the start and fit the same court in every week', () => {
  const date = '2026-12-28';
  const court = { courtId: 1, sportId: 1, venueName: 'TKSC' };
  const calendar = { minMinutes: 30, maxMinutes: 240, courts: [
    { ...court, date, windows: [{ start: '12:00', end: '18:00', capacity: 8 }] },
    { ...court, date: '2027-01-04', windows: [{ start: '12:00', end: '14:00', capacity: 8 }] },
    { ...court, courtId: 2, date: '2027-01-04', windows: [{ start: '14:00', end: '18:00', capacity: 8 }] },
  ] };
  assert.deepEqual(rentalTimes(calendar, date, 1, 'TKSC', 1).get('12:00'), ['13:00', '14:00', '15:00', '16:00']);
  const repeat = rentalTimes(calendar, date, 2, 'TKSC', 1);
  assert.deepEqual(repeat.get('12:00'), ['13:00', '14:00']);
  assert.equal(repeat.has('14:00'), false);
});
const a = { id: 1, courtId: 3, sportId: 1, sessionDate: '2026-12-07', startTime: '08:00:00', endTime: '10:00:00', status: 'Open', capacity: 8, occupiedPlaces: 0, priceVnd: 60000 };
const b = { ...a, id: 2, startTime: '10:00:00', endTime: '12:00:00' };
test('only future empty and priced slots are visible', () => {
  assert.deepEqual(availableCourtSlots([a, { ...b, occupiedPlaces: 1 }, { ...b, status: 'Cancelled' }, { ...b, priceVnd: 0 }], Date.parse('2026-12-07T07:00:00+07:00')), [a]);
  assert.deepEqual(availableCourtSlots([a], Date.parse('2026-12-07T08:00:00+07:00')), []);
});
test('cannot jump across a booked slot or combine courts', () => {
  assert.equal(consecutiveSlots([b, a]), true);
  assert.equal(consecutiveSlots([a, { ...b, startTime: '12:00:00', endTime: '14:00:00' }]), false);
  assert.equal(consecutiveSlots([a, { ...b, courtId: 4 }]), false);
  assert.equal(consecutiveSlots([a, a]), false);
});

test('duration buttons include adjoining slots and stop at a gap', () => {
 const afterGap={...a,id:4,startTime:'14:00:00',endTime:'16:00:00'};
 const choices=durationOptions([a,b,afterGap],a.id);
 assert.deepEqual(choices.map(o=>o.minutes),[120,240]);
 assert.deepEqual(choices[1].slots.map(s=>s.id),[1,2]);
 assert.deepEqual(durationOptions([a,b,afterGap],b.id).map(o=>o.minutes),[120]);
 assert.deepEqual(durationOptions([a,b],99),[]);
});
