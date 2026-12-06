import assert from 'node:assert/strict';
import test from 'node:test';
import { bookingSkillRange, formatSkillScore, skillBandFromScore, skillRange, skillScore, skillTitle } from './skillScale.js';

test('the ten-point display agrees with stored bands at all boundaries', () => {
  const boundaries = [[0, 1, 'B1'], [19, 2, 'B1'], [20, 3, 'B2'], [39, 4, 'B2'], [40, 5, 'B3'], [59, 6, 'B3'],
    [60, 7, 'B4'], [79, 8, 'B4'], [80, 9, 'B5'], [100, 10, 'B5']];
  for (const [raw, displayed, band] of boundaries) {
    assert.equal(skillScore(raw), displayed);
    assert.equal(skillBandFromScore(raw), band);
  }
  assert.equal(formatSkillScore(null), '—');
  assert.equal(skillRange('P3'), 'Trung bình khá · 5–6 điểm');
  assert.equal(skillTitle('Unrated'), 'Chưa xếp hạng');
});

test('booking shows one adjacent level on either side and supports old numeric targets', () => {
  const intermediate = 'Trung bình · Nhận Yếu, Trung bình, Trung bình khá';
  for (const target of ['B2', 'P2', '3', '4']) {
    assert.equal(bookingSkillRange(target), intermediate);
  }
  assert.equal(bookingSkillRange('B1'), 'Yếu · Nhận Yếu, Trung bình');
  assert.equal(bookingSkillRange('10'), 'Tốt · Nhận Khá, Tốt');
});
