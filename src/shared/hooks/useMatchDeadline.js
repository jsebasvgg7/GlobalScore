import { useEffect, useState } from 'react';
import { useProbabilityAccess } from './useProbabilityPreference';
import { predictionDeadline, predictionClosed } from '../utils/predictionDeadline';

export function useMatchDeadline(match) {
  const { active } = useProbabilityAccess();
  const [now, setNow] = useState(Date.now);
  useEffect(() => {
    const timer = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(timer);
  }, []);
  return { deadline: predictionDeadline(match, active), closed: predictionClosed(match, active, now), plusActive: active };
}
