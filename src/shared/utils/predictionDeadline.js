export const FREE_PREDICTION_LEAD_MS = 30 * 60 * 1000;

export function matchKickoff(date, time) {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date || '') || !/^\d{2}:\d{2}(:\d{2})?$/.test(time || '')) return null;
  const value = new Date(`${date}T${time.length === 5 ? `${time}:00` : time}-05:00`);
  if (!Number.isFinite(value.getTime())) return null;
  const local = new Date(value.getTime() - 5 * 60 * 60 * 1000).toISOString().slice(0, 19);
  return local === `${date}T${time.length === 5 ? `${time}:00` : time}` ? value : null;
}

export function predictionDeadline(match, plusActive = false) {
  const kickoff = Date.parse(match?.kickoff_at || '');
  return Number.isFinite(kickoff) ? new Date(kickoff - (plusActive ? 0 : FREE_PREDICTION_LEAD_MS)) : null;
}

export function predictionClosed(match, plusActive = false, now = Date.now()) {
  const deadline = predictionDeadline(match, plusActive);
  return match?.status !== 'pending' || !deadline || now >= deadline.getTime();
}
