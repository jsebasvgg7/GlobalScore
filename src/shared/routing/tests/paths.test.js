import test from 'node:test';
import assert from 'node:assert/strict';
import { paths, sections, roomPath, selectedSection, isSectionActive, legacySections, migrateLegacyLocation } from '../paths.js';

for (const [legacy, section] of Object.entries(legacySections)) {
  test(`legacy ${legacy} preserves query, fragment and selects ${section}`, () => {
    const target = migrateLegacyLocation({ pathname: `${legacy}/`, search: '?payment_reference=order-123&section=wrong', hash: '#details' });
    assert.equal(target.pathname, '/app');
    const query = new URLSearchParams(target.search);
    assert.equal(query.get('section'), section);
    assert.equal(query.get('payment_reference'), 'order-123');
    assert.equal(target.hash, '#details');
  });
}

test('room links encode the identifier and legacy links preserve it', () => {
  const room = 'room/?&= test';
  const url = new URL(roomPath(room), 'https://globalscore.me');
  assert.equal(url.searchParams.get('section'), sections.rooms);
  assert.equal(url.searchParams.get('room'), room);
  const target = migrateLegacyLocation({ pathname: '/libreta/salas/room', search: '?invite=abc', hash: '' }, room);
  assert.equal(new URLSearchParams(target.search).get('room'), room);
  assert.equal(new URLSearchParams(target.search).get('invite'), 'abc');
});

test('navigation distinguishes sections sharing /app and keeps rooms active', () => {
  assert.equal(isSectionActive({ pathname: '/app', search: '?section=community-ranking' }, paths.dashboard), false);
  assert.equal(isSectionActive({ pathname: '/app', search: '?section=community-ranking' }, paths.ranking), true);
  assert.equal(isSectionActive({ pathname: '/app', search: '?section=private-rooms&room=123' }, paths.rooms), true);
  assert.equal(isSectionActive({ pathname: '/', search: '' }, paths.dashboard), false);
});

test('missing sections default to dashboard; unknown and empty sections do not', () => {
  assert.equal(selectedSection('?payment_reference=123'), sections.dashboard);
  assert.equal(selectedSection('?section=unknown'), 'unknown');
  assert.equal(selectedSection('?section='), '');
  assert.equal(migrateLegacyLocation({ pathname: '/unknown', search: '', hash: '' }), null);
});
