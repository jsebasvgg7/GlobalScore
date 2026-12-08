import { useLayoutEffect, useSyncExternalStore } from 'react';
import { supabase } from '../services/supabase/client';

const empty = () => ({ owner: null, loaded: false, expires: 0, requested: false, matches: {}, error: false });
let state = empty();
let refreshCurrent;
export const refreshPlusBenefits = async () => refreshCurrent ? refreshCurrent() : false;
const listeners = new Set();
const publish = (next) => { state = next; listeners.forEach((listener) => listener()); };
const subscribe = (listener) => { listeners.add(listener); return () => listeners.delete(listener); };
const getSnapshot = () => state;
const valid = (s) => s.loaded && s.expires > Date.now();

export const setProbabilityStore = (show) => publish({ ...state, requested: Boolean(show) });
export const useProbabilityAccess = () => {
  const snapshot = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);
  return { active: valid(snapshot), loaded: snapshot.loaded, error: snapshot.error };
};
export const useShowProbabilities = () => {
  const snapshot = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);
  return valid(snapshot) && snapshot.requested;
};
export const useProbabilityMatch = (match) => {
  const snapshot = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);
  const percentages = valid(snapshot) ? snapshot.matches[match.id] : null;
  return { ...match, prob_home: percentages?.prob_home ?? null,
    prob_draw: percentages?.prob_draw ?? null, prob_away: percentages?.prob_away ?? null };
};

// One session controller, mounted by App. Cards and controls only subscribe.
export const useProbabilitySession = (currentUser, authenticatedId) => {
  const userId = currentUser?.id;
  const profileAuthId = currentUser?.auth_id;
  useLayoutEffect(() => {
    let alive = true;
    let inFlight;
    let expiryTimer;
    window.dispatchEvent(new Event('globalscore:identity-session'));
    publish(empty());
    if (!userId || !authenticatedId || profileAuthId !== authenticatedId) return;
    const load = async () => {
      try {
        const { data: access, error } = await supabase.rpc('get_my_plus_access');
        if (error) throw error;
        const expires = Date.parse(access?.[0]?.expires_at || '') || 0;
        let matches = {};
        let requested = false;
        if (expires > Date.now()) {
          const [{ data: rows, error: probabilityError }, { data: preference, error: preferenceError }] = await Promise.all([
            supabase.rpc('get_my_plus_probabilities'),
            supabase.from('user_preferences').select('show_probabilities').eq('user_id', userId).maybeSingle(),
          ]);
          if (probabilityError || preferenceError) throw probabilityError || preferenceError;
          matches = Object.fromEntries((rows || []).map((row) => [row.id, row]));
          requested = preference?.show_probabilities ?? true;
        }
        if (!alive) return;
        clearTimeout(expiryTimer);
        publish({ owner: userId, loaded: true, expires, matches, requested, error: false });
        // A short rolling timeout avoids browser overflow for long subscriptions.
        const checkExpiry = () => {
          if (!alive) return;
          if (expires <= Date.now()) publish({ ...state, expires: 0, requested: false, matches: {} });
          else expiryTimer = setTimeout(checkExpiry, Math.min(expires - Date.now(), 60_000));
        };
        if (expires > Date.now()) checkExpiry();
      } catch {
        if (alive) publish({ ...empty(), owner: userId, loaded: true, error: true });
      }
      return alive && valid(state);
    };
    const refresh = async () => {
      if (inFlight) await inFlight;
      if (!alive) return false;
      const request = load();
      inFlight = request;
      try { return await request; } finally { if (inFlight === request) inFlight = null; }
    };
    refreshCurrent = refresh;
    refresh();
    const timer = setInterval(refresh, 60_000);
    const onVisible = () => { if (document.visibilityState === 'visible') refresh(); };
    window.addEventListener('focus', refresh);
    window.addEventListener('globalscore:plus-updated', refresh);
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      alive = false;
      if (refreshCurrent === refresh) refreshCurrent = null;
      clearInterval(timer);
      clearTimeout(expiryTimer);
      window.removeEventListener('focus', refresh);
      window.removeEventListener('globalscore:plus-updated', refresh);
      document.removeEventListener('visibilitychange', onVisible);
      publish(empty());
    };
  }, [userId, profileAuthId, authenticatedId]);
};

export const useProbabilityToggle = (currentUser) => {
  const snapshot = useSyncExternalStore(subscribe, getSnapshot, getSnapshot);
  const active = valid(snapshot);
  const show = active && snapshot.requested;
  const toggle = async () => {
    const owner = state.owner;
    if (!valid(state) || !owner || (currentUser && currentUser.id !== owner)) return;
    const previous = state.requested;
    const next = !previous;
    setProbabilityStore(next);
    const { error } = await supabase.from('user_preferences').upsert(
      { user_id: owner, show_probabilities: next, updated_at: new Date().toISOString() }, { onConflict: 'user_id' }
    );
    if (error && state.owner === owner) setProbabilityStore(previous);
  };
  return { show, toggle, active, loaded: snapshot.loaded, error: snapshot.error };
};
