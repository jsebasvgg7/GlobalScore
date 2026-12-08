import test from 'node:test';
import assert from 'node:assert/strict';
import { localMatchTime, localInstant, kickoffInstant } from '../localMatchTime.js';
import { predictionClosed, predictionDeadline } from '../predictionDeadline.js';

const match = { status: 'pending', kickoff_at: '2026-12-04T05:10:00Z', date: '2026-12-04', time: '00:10' };

test('the same kickoff displays on the previous day in Los Angeles and later in Tokyo', () => {
  const colombia = localMatchTime(match, 'America/Bogota');
  assert.equal(colombia.date, '2026-12-04');
  assert.equal(colombia.time, '00:10');
  const pacific = localMatchTime(match, 'America/Los_Angeles');
  assert.equal(pacific.date, '2026-12-03');
  assert.equal(pacific.time, '21:10');
  assert.equal(localMatchTime(match, 'Asia/Tokyo').time, '14:10');
});

test('deadline and kickoff dates are converted independently across midnight', () => {
  assert.equal(localInstant(predictionDeadline(match), 'America/Bogota').date, '2026-12-03');
  assert.equal(localInstant(predictionDeadline(match), 'America/Bogota').time, '23:40');
  assert.equal(predictionClosed(match, false, Date.parse('2026-12-04T04:40:00Z')), true);
  assert.equal(predictionClosed(match, true, Date.parse('2026-12-04T04:40:00Z')), false);
});

test('daylight saving time uses the offset at the match instant', () => {
  const before = localInstant('2026-11-01T05:30:00Z', 'America/New_York');
  const after = localInstant('2026-11-01T06:30:00Z', 'America/New_York');
  assert.equal(before.time, '01:30');
  assert.equal(after.time, '01:30');
  assert.notEqual(before.zone, after.zone);
});

test('legacy Colombia fields are a display fallback and malformed values stay unavailable', () => {
  assert.equal(kickoffInstant({ date: match.date, time: match.time }).toISOString(), '2026-12-04T05:10:00.000Z');
  assert.equal(localMatchTime({ date: '2026-02-31', time: '12:00' }).time, '—');
  assert.equal(localInstant(null).time, '—');
  assert.equal(localInstant('invalid').time, '—');
});

test('the default follows the runtime device zone', () => {
  const expected = { 'America/Bogota': '00:10', 'America/Los_Angeles': '21:10', 'Asia/Tokyo': '14:10' }[process.env.TZ];
  if (expected) assert.equal(localMatchTime(match).time, expected);
  assert.deepEqual(localMatchTime(match), localMatchTime(match, Intl.DateTimeFormat().resolvedOptions().timeZone));
});
