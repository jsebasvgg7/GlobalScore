import test from 'node:test';
import assert from 'node:assert/strict';
import { verifyAdminAccess } from '../adminAccess.js';

function fixture({ id = 'account-a', authError = null, profile = { is_admin: true }, profileError = null, fail = false } = {}) {
  const queries = [];
  const client = {
    auth: { async getUser() { if (fail) throw new Error('offline'); return { data: { user: id ? { id } : null }, error: authError }; } },
    from(table) {
      queries.push({ table });
      return { select(columns) {
        queries.at(-1).columns = columns;
        return { eq(column, value) {
          queries.at(-1).filter = [column, value];
          return { async maybeSingle() { return { data: profile, error: profileError }; } };
        } };
      } };
    },
  };
  return { client, queries };
}

test('admin permission comes from the profile matching the verified identity', async () => {
  const { client, queries } = fixture();
  assert.equal(await verifyAdminAccess(client, 'account-a'), true);
  assert.deepEqual(queries, [{ table: 'users', columns: 'is_admin', filter: ['auth_id', 'account-a'] }]);
});

for (const [name, options] of Object.entries({
  'regular user': { profile: { is_admin: false } },
  'missing profile': { profile: null },
  'truthy string': { profile: { is_admin: 'true' } },
  'legacy email and metadata': { profile: { email: 'tian@admin.com', role: 'admin' } },
  'profile query fails': { profileError: { message: 'permission denied' } },
  'expired session': { authError: { message: 'expired' } },
  'different account': { id: 'account-b' },
  'signed out': { id: null },
  'network error': { fail: true },
})) {
  test(`${name} cannot authorize administration`, async () => {
    const { client } = fixture(options);
    assert.equal(await verifyAdminAccess(client, 'account-a'), false);
  });
}

test('no identity means no profile or auth request', async () => {
  assert.equal(await verifyAdminAccess({}, null), false);
});

test('mismatched identity never reads a profile', async () => {
  const { client, queries } = fixture({ id: 'account-b' });
  assert.equal(await verifyAdminAccess(client, 'account-a'), false);
  assert.deepEqual(queries, []);
});
