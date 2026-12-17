import test from 'node:test';
import assert from 'node:assert/strict';
import { compareRoom } from '../room.utils.js';

const team = { wins: 0, draws: 0, losses: 0, goalsAgainst: 0, opponentOwnGoals: 0, archivedGoals: 0, players: [] };
const room = (winner = null, status = 'active', finalPoints = null) => ({
  members: [{ userId: 'a', team }, { userId: 'b', team }],
  status, finalPoints, ballonDor: { winner },
});

test('a room without a crowned player keeps its original score', () => {
  const result = compareRoom(room());
  assert.deepEqual(result.points, { a: 0, b: 0 });
  assert.equal(result.winner, 'tie');
});

test('the crowned player awards one point to the owning team', () => {
  for (const user_id of ['a', 'b']) {
    const result = compareRoom(room({ user_id }));
    assert.equal(result.points[user_id], 1);
    assert.equal(result.winner, user_id);
    assert.equal(result.points.a + result.points.b, 1);
  }
});

test('finished rooms use saved points without adding the award again', () => {
  const result = compareRoom(room({ user_id: 'a' }, 'finished', { a: 1, b: 0 }));
  assert.deepEqual(result.points, { a: 1, b: 0 });
  assert.equal(result.winner, 'a');
});
