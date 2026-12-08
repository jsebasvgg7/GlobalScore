import { test } from 'node:test';
import assert from 'node:assert/strict';
import { claimPlusWelcome, plusPurchaseAccessLabel } from '../activation.js';

const approved = { reference: 'purchase-a', status: 'APPROVED', environment: 'prod', fulfilled_at: '2026-12-08T00:00:00Z' };
function setup() {
  const values = new Map();
  return { payment: approved, owner: 'account-a', refresh: async () => true,
    currentOwner: async () => 'account-a', alive: () => true,
    storage: { getItem: key => values.get(key), setItem: (key, value) => values.set(key, value) } };
}

test('late fulfillment and access refresh must both complete', async () => {
  const flow = setup();
  assert.equal(await claimPlusWelcome({ ...flow, payment: { ...approved, fulfilled_at: null } }), false);
  assert.equal(await claimPlusWelcome({ ...flow, refresh: async () => false }), false);
  assert.equal(await claimPlusWelcome(flow), true);
});
test('reload and repeated old references stay handled; new purchase welcomes again', async () => {
  const flow = setup();
  assert.equal(await claimPlusWelcome(flow), true);
  assert.equal(await claimPlusWelcome({ ...flow }), false);
  assert.equal(await claimPlusWelcome({ ...flow, payment: { ...approved, reference: 'purchase-b' } }), true);
  assert.equal(await claimPlusWelcome(flow), false);
});
test('account switch or disposed page cannot claim a purchase', async () => {
  const flow = setup();
  assert.equal(await claimPlusWelcome({ ...flow, currentOwner: async () => 'account-b' }), false);
  assert.equal(await claimPlusWelcome({ ...flow, alive: () => false }), false);
  assert.equal(await claimPlusWelcome(flow), true);
  assert.equal(await claimPlusWelcome({ ...flow, owner: 'account-b', currentOwner: async () => 'account-b' }), true);
});
test('pending, failed, voided and test orders never welcome even with active access', async () => {
  for (const status of ['PENDING', 'DECLINED', 'VOIDED', 'ERROR']) {
    assert.equal(await claimPlusWelcome({ ...setup(), payment: { ...approved, status } }), false);
  }
  assert.equal(await claimPlusWelcome({ ...setup(), payment: { ...approved, environment: 'test' } }), false);
});

test('identity changes during the benefit refresh prevent the welcome', async () => {
  const flow = setup();
  let identity = 'account-a';
  let finish;
  const refresh = new Promise(resolve => { finish = resolve; });
  const result = claimPlusWelcome({ ...flow, refresh: () => refresh, currentOwner: async () => identity });
  identity = 'account-b';
  finish(true);
  assert.equal(await result, false);
  assert.equal(await claimPlusWelcome(flow), true);
});

test('purchase stays blocked for active or unverified access and unlocks after expiry', () => {
  assert.equal(plusPurchaseAccessLabel({ active: true, loaded: true, error: false }), 'Plus activo');
  assert.equal(plusPurchaseAccessLabel({ active: false, loaded: false, error: false }), 'Verificando Plus…');
  assert.equal(plusPurchaseAccessLabel({ active: false, loaded: true, error: true }), 'Acceso sin verificar');
  assert.equal(plusPurchaseAccessLabel({ active: false, loaded: true, error: false }), null);
});
