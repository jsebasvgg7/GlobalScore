import { useEffect, useState } from 'react';
import { supabase } from '@/shared/services/supabase/client';
import { verifyAdminAccess } from './adminAccess';

export function useAdminAccess(authId, locationKey) {
  const [result, setResult] = useState(null);
  useEffect(() => {
    let active = true;
    let request = 0;
    const check = async () => {
      const current = ++request;
      setResult(null);
      const allowed = await verifyAdminAccess(supabase, authId);
      if (active && current === request) setResult({ authId, locationKey, allowed });
    };
    check();
    window.addEventListener('focus', check);
    return () => {
      active = false;
      window.removeEventListener('focus', check);
    };
  }, [authId, locationKey]);
  const resolved = result?.authId === authId && result?.locationKey === locationKey;
  return { loading: Boolean(authId) && !resolved, allowed: Boolean(authId) && resolved && result.allowed };
}
