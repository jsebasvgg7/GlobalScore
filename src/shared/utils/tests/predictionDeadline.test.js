import test from 'node:test';
import assert from 'node:assert/strict';
import { matchKickoff, predictionDeadline, predictionClosed } from '../predictionDeadline.js';

const match = { status: 'pending', kickoff_at: '2026-12-04T05:10:00Z' };
test('Colombia kickoff and free deadline cross midnight without depending on device timezone', () => {
  assert.equal(matchKickoff('2026-12-04', '00:10').toISOString(), match.kickoff_at.replace('Z', '.000Z'));
  assert.equal(predictionDeadline(match).toISOString(), '2026-12-04T04:40:00.000Z');
  assert.equal(predictionDeadline(match, true).toISOString(), '2026-12-04T05:10:00.000Z');
});
test('free closes at the exact 30 minute boundary and Plus at the exact kickoff', () => {
  const free = Date.parse('2026-12-04T04:40:00Z');
  const kickoff = Date.parse(match.kickoff_at);
  assert.equal(predictionClosed(match, false, free - 1), false);
  assert.equal(predictionClosed(match, false, free), true);
  assert.equal(predictionClosed(match, true, free), false);
  assert.equal(predictionClosed(match, true, kickoff - 1), false);
  assert.equal(predictionClosed(match, true, kickoff), true);
  assert.equal(predictionClosed(match, false, kickoff - 1), true);
});
test('invalid dates, missing kickoff and non-pending matches fail closed', () => {
  assert.equal(matchKickoff('2026-02-31', '12:00'), null);
  assert.equal(matchKickoff('2026-12-04', '24:00'), null);
  assert.equal(predictionClosed({ status: 'pending' }, true), true);
  assert.equal(predictionClosed({ ...match, kickoff_at: 'invalid' }, true), true);
  assert.equal(predictionClosed({ ...match, status: 'live' }, true, 0), true);
  assert.equal(predictionClosed({ ...match, status: 'finished' }, true, 0), true);
});
