import '../../styles/BallonDor.css';

export function LogbookBallIcon({ size = 18 }) {
  return <svg width={size} height={size} viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true">
    <circle cx="12" cy="12" r="10" />
    <path d="m12 9 3 2-1 4h-4l-1-4 3-2Zm0 0V5m3 6 4-1.5M14 15l2 3m-6-3-2 3m1-7L5 9.5M9 2.5 12 5l3-2.5M2 13l3-3.5L3.5 7m16 12L16 18l-2 4m6-16-1 3.5 3 2M8 21.5V18l-4 1" />
  </svg>;
}

export default function BallotNomination({ ballot, player }) {
  if (!ballot?.room) return null;
  const selected = ballot.selected.some((p) => p.id === player.id);
  return <button type="button" className="lgr-nominate" aria-pressed={selected}
    title={`${selected ? 'Quitar' : 'Nominar'} a ${player.name} · ${ballot.selected.length}/5`}
    aria-label={`${selected ? 'Quitar candidato' : 'Nominar al Balón de Oro'}: ${player.name}, ${ballot.selected.length} de 5`}
    disabled={ballot.busy || Boolean(ballot.room.ballonDor.winner) || (!selected && ballot.selected.length >= 5)}
    onClick={() => ballot.toggle(player.id)}>
    <LogbookBallIcon /><span>{ballot.selected.length}/5</span>
  </button>;
}
