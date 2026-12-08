import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const source = (await readFile(new URL('../../../shared/hooks/useProbabilityPreference.js', import.meta.url), 'utf8'))
  .replace("import { useLayoutEffect, useSyncExternalStore } from 'react';", 'const { useLayoutEffect, useSyncExternalStore, supabase } = globalThis.plusFixture;')
  .replace("import { supabase } from '../services/supabase/client';", '');

test('benefits become active only after probabilities and preferences finish loading', async () => {
  const previousWindow = globalThis.window;
  const previousDocument = globalThis.document;
  globalThis.window = new EventTarget();
  globalThis.document = new EventTarget();
  let cleanup;
  let finishPreference;
  const preference = new Promise(resolve => { finishPreference = resolve; });
  const calls = [];
  globalThis.plusFixture = {
    useLayoutEffect: effect => { cleanup = effect(); },
    useSyncExternalStore: (_, snapshot) => snapshot(),
    supabase: {
      rpc: async name => {
        calls.push(name);
        return { data: name === 'get_my_plus_access' ? [{ expires_at: new Date(Date.now() + 60000).toISOString() }] : [{ id: 7, prob_home: 60 }] };
      },
      from: () => ({ select: () => ({ eq: () => ({ maybeSingle: () => preference }) }) }),
    },
  };
  try {
    const hooks = await import(`data:text/javascript;base64,${Buffer.from(source).toString('base64')}`);
    hooks.useProbabilitySession({ id: 1, auth_id: 'a' }, 'a');
    const refreshed = hooks.refreshPlusBenefits();
    await new Promise(resolve => setImmediate(resolve));
    assert.equal(hooks.useProbabilityAccess().active, false);
    finishPreference({ data: { show_probabilities: true } });
    assert.equal(await refreshed, true);
    assert.equal(hooks.useProbabilityAccess().active, true);
    assert.equal(hooks.useShowProbabilities(), true);
    assert.equal(hooks.useProbabilityMatch({ id: 7 }).prob_home, 60);
    assert.ok(calls.includes('get_my_plus_probabilities'));
    cleanup();
    cleanup = null;
    assert.equal(hooks.useProbabilityAccess().active, false);
    assert.equal(await hooks.refreshPlusBenefits(), false);
  } finally {
    cleanup?.();
    globalThis.window = previousWindow;
    globalThis.document = previousDocument;
    delete globalThis.plusFixture;
  }
});
