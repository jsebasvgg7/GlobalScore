import { matchKickoff } from './predictionDeadline.js';

export function kickoffInstant(match) {
  const timestamp = Date.parse(match?.kickoff_at || '');
  return Number.isFinite(timestamp) ? new Date(timestamp) : matchKickoff(match?.date, match?.time);
}

export function localInstant(value, timeZone = Intl.DateTimeFormat().resolvedOptions().timeZone) {
  const instant = value == null ? null : new Date(value);
  if (!instant || !Number.isFinite(instant.getTime())) return { date: '—', time: '—', zone: '', description: 'No disponible' };
  const parts = Object.fromEntries(new Intl.DateTimeFormat('es-CO', {
    timeZone, year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23', timeZoneName: 'shortOffset',
  }).formatToParts(instant).map(({ type, value }) => [type, value]));
  const date = `${parts.year}-${parts.month}-${parts.day}`;
  const time = `${parts.hour}:${parts.minute}`;
  return { date, time, zone: parts.timeZoneName, description: `${date} ${time} (${timeZone}, ${parts.timeZoneName})` };
}

export function localMatchTime(match, timeZone) {
  return localInstant(kickoffInstant(match), timeZone);
}
