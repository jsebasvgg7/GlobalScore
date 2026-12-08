import test, { before } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import vm from 'node:vm';
import { paths } from '../../../shared/routing/paths.js';
import { transformWithEsbuild } from 'vite';

const sourcePath = new URL('../page/RegisterPage.jsx', import.meta.url);
let code;
before(async () => {
  const source = await readFile(sourcePath, 'utf8');
  ({ code } = await transformWithEsbuild(`${source}\nexport { RegisterForm };`, sourcePath.pathname, {
    loader: 'jsx', format: 'cjs', jsx: 'transform', jsxFactory: 'testElement', jsxFragment: 'testFragment',
  }));
});

function findForm(node) {
  if (!node || typeof node !== 'object') return null;
  if (node.type === 'form') return node;
  for (const child of node.props?.children?.flat(Infinity) || []) {
    const found = findForm(child);
    if (found) return found;
  }
  return null;
}

function formFixture({ session = null, user = { id: 'fixture-user', identities: [{ id: 'fixture-identity' }] },
  signUpError = null, insertError = null, adultConfirmed = true, failSignUp = false, password = 'Fixture-password-123' } = {}) {
  const states = [adultConfirmed, false, 'Synthetic User', 'fixture@example.invalid', password, false, '', ''];
  let stateIndex = 0;
  const calls = { signUp: [], profiles: [], signOut: 0, navigation: [], timers: [] };
  const client = {
    auth: {
      async signUp(payload) {
        calls.signUp.push(payload);
        if (failSignUp) throw new Error('Simulated network error');
        return { data: { user, session }, error: signUpError };
      },
      async signOut() { calls.signOut++; },
    },
    from(table) {
      calls.profiles.push({ table });
      return {
        insert(payload) {
          calls.profiles.at(-1).payload = payload;
          return { select: () => ({ single: async () => ({ error: insertError }) }) };
        },
      };
    },
  };
  const dependencies = {
    react: {
      useState(initial) {
        const index = stateIndex++;
        return [index in states ? states[index] : initial, (value) => { states[index] = value; }];
      },
    },
    'react-router-dom': { Link: () => null, useNavigate: () => (path) => calls.navigation.push(path) },
    'lucide-react': Object.fromEntries(['Eye', 'EyeOff', 'Lock', 'Mail', 'User'].map((name) => [name, () => null])),
    '@/shared/services/supabase/client': { supabase: client },
    './Auth.css': {},
    '@/shared/routing/paths': { paths },
  };
  const module = { exports: {} };
  vm.runInNewContext(code, {
    module, exports: module.exports,
    require(name) {
      assert.ok(Object.hasOwn(dependencies, name), `Unexpected import ${name}`);
      return dependencies[name];
    },
    testElement: (type, props, ...children) => ({ type, props: { ...props, children } }),
    testFragment: Symbol('fragment'),
    setTimeout: (callback) => calls.timers.push(callback),
  }, { filename: sourcePath.pathname });
  const form = findForm(module.exports.RegisterForm());
  assert.ok(form);
  return {
    calls, states,
    submit: () => form.props.onSubmit({ preventDefault() {} }),
    runTimers: () => calls.timers.forEach((callback) => callback()),
  };
}

test('pending email confirmation never queries users or creates an anonymous profile', async () => {
  const fixture = formFixture();
  await fixture.submit();
  assert.equal(fixture.calls.signUp.length, 1);
  assert.equal(fixture.calls.profiles.length, 0);
  assert.equal(fixture.calls.signOut, 0);
  assert.equal(fixture.states[1], false);
  assert.equal(fixture.states[4], '');
  assert.equal(fixture.states[6], '');
  assert.match(fixture.states[7], /correo.*verificar/);
  fixture.runTimers();
  assert.deepEqual(fixture.calls.navigation, []);
});

test('obfuscated existing-account response does not assume a session from identities', async () => {
  const fixture = formFixture({ user: { id: 'obfuscated-user', identities: [] } });
  await fixture.submit();
  assert.equal(fixture.calls.profiles.length, 0);
  assert.match(fixture.states[7], /Si ya tienes una cuenta, inicia sesión/);
  fixture.runTimers();
  assert.deepEqual(fixture.calls.navigation, []);
});

test('signup with a session inserts the profile of the authenticated identity', async () => {
  const fixture = formFixture({ session: { access_token: 'simulated-token' } });
  await fixture.submit();
  assert.equal(fixture.calls.profiles.length, 1);
  assert.equal(fixture.calls.profiles[0].table, 'users');
  assert.equal(fixture.calls.profiles[0].payload.auth_id, 'fixture-user');
  assert.equal(fixture.calls.profiles[0].payload.points, 0);
  assert.equal(fixture.calls.signOut, 0);
  assert.match(fixture.states[7], /Redirigiendo/);
  fixture.runTimers();
  assert.deepEqual(fixture.calls.navigation, [paths.dashboard]);
});

test('a profile already created by the session controller does not fail registration', async () => {
  const fixture = formFixture({ session: { access_token: 'simulated-token' }, insertError: { code: '23505' } });
  await fixture.submit();
  assert.equal(fixture.calls.signOut, 0);
  assert.equal(fixture.states[6], '');
  fixture.runTimers();
  assert.deepEqual(fixture.calls.navigation, [paths.dashboard]);
});

test('profile permission failure ends the session without a success message or redirect', async () => {
  const fixture = formFixture({ session: { access_token: 'simulated-token' }, insertError: { code: '42501' } });
  await fixture.submit();
  assert.equal(fixture.calls.signOut, 1);
  assert.match(fixture.states[6], /No se pudo crear el perfil/);
  assert.equal(fixture.states[7], '');
  assert.equal(fixture.states[1], false);
  fixture.runTimers();
  assert.deepEqual(fixture.calls.navigation, []);
});

test('signup rejection does not attempt profile creation', async () => {
  const fixture = formFixture({ signUpError: { message: 'User already registered' } });
  await fixture.submit();
  assert.equal(fixture.calls.profiles.length, 0);
  assert.equal(fixture.states[6], 'Este correo ya está registrado');
  assert.equal(fixture.states[1], false);
});

test('age requirement still blocks submission before any authentication or database request', async () => {
  const fixture = formFixture({ adultConfirmed: false });
  await fixture.submit();
  assert.match(fixture.states[6], /18 años o más/);
  assert.equal(fixture.calls.signUp.length, 0);
  assert.equal(fixture.calls.profiles.length, 0);
});

test('invalid password and network failures restore the form without creating a profile', async () => {
  const invalid = formFixture({ password: 'short' });
  await invalid.submit();
  assert.equal(invalid.calls.signUp.length, 0);
  assert.match(invalid.states[6], /al menos 6 caracteres/);
  const network = formFixture({ failSignUp: true });
  await network.submit();
  assert.equal(network.calls.profiles.length, 0);
  assert.equal(network.states[1], false);
  assert.equal(network.states[6], 'Ocurrió un error inesperado');
});

for (const signUpError of [
  { status: 429, code: 'over_email_send_rate_limit', message: 'email rate limit exceeded' },
  { code: 'over_email_send_rate_limit', message: 'Email delivery unavailable' },
  { status: 429, message: 'email rate limit exceeded' },
]) {
  test(`email rate limit is explained in Spanish without profile writes or retries: ${JSON.stringify(signUpError)}`, async () => {
    const fixture = formFixture({ signUpError });
    await fixture.submit();
    assert.equal(fixture.states[6], 'El servicio de verificación alcanzó temporalmente su límite de envío de correos.');
    assert.equal(fixture.states[7], '');
    assert.equal(fixture.states[1], false);
    assert.equal(fixture.calls.signUp.length, 1);
    assert.equal(fixture.calls.profiles.length, 0);
    assert.equal(fixture.calls.signOut, 0);
    fixture.runTimers();
    assert.equal(fixture.calls.timers.length, 0);
    assert.deepEqual(fixture.calls.navigation, []);
  });
}

test('other HTTP 429 responses are not mislabeled as an email sending limit', async () => {
  const fixture = formFixture({ signUpError: { status: 429, code: 'over_request_rate_limit', message: 'Too many requests' } });
  await fixture.submit();
  assert.equal(fixture.states[6], 'El servicio está limitando temporalmente las solicitudes de registro.');
  assert.equal(fixture.states[7], '');
  assert.equal(fixture.states[1], false);
  assert.equal(fixture.calls.signUp.length, 1);
  assert.equal(fixture.calls.profiles.length, 0);
  assert.equal(fixture.calls.timers.length, 0);
});
