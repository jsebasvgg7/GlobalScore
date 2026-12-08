import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';
import vm from 'node:vm';
import { transformWithEsbuild } from 'vite';

async function loadModule(relative, dependencies) {
  const sourcePath = new URL(relative, import.meta.url);
  const source = await readFile(sourcePath, 'utf8');
  const { code } = await transformWithEsbuild(source, sourcePath.pathname, {
    loader: sourcePath.pathname.endsWith('.jsx') ? 'jsx' : 'js', format: 'cjs',
    jsx: 'transform', jsxFactory: 'testElement',
  });
  const module = { exports: {} };
  vm.runInNewContext(code, {
    module, exports: module.exports,
    require(name) {
      assert.ok(Object.hasOwn(dependencies, name), `Unexpected import ${name}`);
      return dependencies[name];
    },
    testElement: (type, props, ...children) => ({ type, props: { ...props, children } }),
    window: dependencies.window,
  });
  return module.exports;
}

for (const access of [{ loading: true, allowed: false }, { loading: true, allowed: true }, { loading: false, allowed: false }]) {
  test(`guard does not render administrative children for ${JSON.stringify(access)}`, async () => {
    const loading = () => null;
    const missing = () => null;
    const { default: Guard } = await loadModule('../components/RequireAdmin.jsx', {
      '@/shared/ui/GlobalLoader': { PageLoader: loading },
      '@/shared/pages/NotFoundPage': { default: missing, __esModule: true },
    });
    const privatePanel = { private: true };
    const tree = Guard({ access, children: privatePanel });
    assert.equal(tree.type, access.loading ? loading : missing);
    assert.ok(!tree.props.children.includes(privatePanel));
    assert.equal(Guard({ access: { loading: false, allowed: true }, children: privatePanel }), privatePanel);
  });
}

async function hookFixture() {
  let state = null;
  let dependencies;
  let cleanup;
  let scheduled;
  const pending = [];
  const events = new Map();
  const { useAdminAccess } = await loadModule('../useAdminAccess.js', {
    react: {
      useState: () => [state, next => { state = next; }],
      useEffect(effect, next) {
        if (!dependencies || next.some((value, index) => value !== dependencies[index])) {
          dependencies = next;
          scheduled = () => { cleanup?.(); cleanup = effect(); };
        }
      },
    },
    '@/shared/services/supabase/client': { supabase: {} },
    './adminAccess': { verifyAdminAccess: () => new Promise(resolve => pending.push(resolve)) },
    window: { addEventListener: (name, fn) => events.set(name, fn), removeEventListener: name => events.delete(name) },
  });
  return {
    pending,
    render(id = 'a', key = 'route-1') { const result = useAdminAccess(id, key); const run = scheduled; scheduled = null; run?.(); return result; },
    focus() { events.get('focus')(); },
  };
}

const flush = () => new Promise(resolve => setImmediate(resolve));

test('switching account immediately hides prior access and ignores the previous request', async () => {
  const fixture = await hookFixture();
  fixture.render();
  fixture.pending[0](true);
  await flush();
  assert.equal(fixture.render().allowed, true);
  const changed = fixture.render('b');
  assert.equal(changed.allowed, false);
  assert.equal(changed.loading, true);
  fixture.pending[1](false);
  await flush();
  assert.equal(fixture.render('b').allowed, false);
  assert.equal(fixture.render(null).allowed, false);
});

test('a late admin response from another account cannot grant access', async () => {
  const fixture = await hookFixture();
  fixture.render('a');
  fixture.render('b');
  fixture.pending[1](false);
  await flush();
  fixture.pending[0](true);
  await flush();
  assert.equal(fixture.render('b').allowed, false);
});

test('focus and route changes close access while permissions are checked again', async () => {
  const fixture = await hookFixture();
  fixture.render();
  fixture.pending[0](true);
  await flush();
  assert.equal(fixture.render().allowed, true);
  fixture.focus();
  assert.equal(fixture.render().allowed, false);
  fixture.pending[1](false);
  await flush();
  assert.equal(fixture.render().allowed, false);
  assert.equal(fixture.render('a', 'route-2').loading, true);
});
