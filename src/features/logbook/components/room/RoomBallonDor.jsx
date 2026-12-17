import { useState } from 'react';
import { Crown, Footprints, Shield, Hand, ChevronsLeft, ChevronsRight, CircleCheck } from 'lucide-react';
import { LogbookBallIcon } from './BallotNomination';
import '../../styles/BallonDor.css';

export default function RoomBallonDor({ room, userId, busy, onVote }) {
  const ballot = room.ballonDor;
  const [selection, setSelection] = useState(null);
  const selected = selection?.revision === ballot.revision ? selection.id : null;
  const members = [...room.members].sort((a, b) => Number(b.userId === userId) - Number(a.userId === userId));
  const ready = members.length === 2 && members.every((m) => ballot.candidates[m.userId]?.length === 5);
  const player = members.flatMap((m) => ballot.candidates[m.userId] ?? []).find((p) => p.id === selected);
  const canVote = ready && !busy && !ballot.winner && room.status === 'active';
  return <section className="lgr-ballot" aria-label="Balón de Oro de la sala">
    <article className="lgr-ballot__card">
      <span className="lgr-ballot__badge"><Crown size={12} aria-hidden="true" /><b>1</b></span>
      <h2>BALLON D’OR</h2><small>D’Or</small>
      <img src="/images/logbook-ballon-dor.png" alt="Jugador levantando el Balón de Oro" width="126" height="126" />
      <div className="lgr-ballot__icons" aria-hidden="true">
        <ChevronsLeft size={16} />
        <span className="lgr-ballot__icon--active"><LogbookBallIcon size={12} /></span>
        <span><Footprints size={12} /></span><span><Shield size={12} /></span><span><Hand size={12} /></span>
        <ChevronsRight size={16} />
      </div>
      <strong>{ballot.winner?.name.toUpperCase() ?? 'Significado'}</strong>
      <p>{ballot.winner ? 'El jugador fue galardonado por su asombrosa temporada y grandes cifras.' : 'Premio otorgado al jugador con mejor rendimiento dentro del campo.'}</p>
    </article>
    <div className="lgr-ballot__rows">
      {members.map((member) => <div key={member.userId}
        className={`lgr-ballot__candidates${member.userId === userId ? '' : ' lgr-ballot__rival'}`}
        role="group" aria-label={member.userId === userId ? 'Mis candidatos' : `Candidatos de ${member.userName}`}>
        {Array.from({ length: 5 }, (_, i) => {
          const p = ballot.candidates[member.userId]?.[i];
          const mine = p && ballot.votes[userId] === p.id;
          return <button type="button" key={p?.id ?? i} disabled={!canVote || !p}
            aria-label={p ? `${p.name}, dorsal ${p.shirt_number ?? '?'}${mine ? ', mi voto' : ''}` : 'Sin candidato'}
            aria-pressed={Boolean(p && p.id === selected)}
            onClick={() => setSelection({ id: p.id, revision: ballot.revision })}>
            {mine ? <><span className="lgr-ballot__my-vote">MI<br />VOTO</span><CircleCheck size={10} aria-hidden="true" /></> : <strong>{p?.shirt_number ?? '?'}</strong>}
          </button>;
        })}
      </div>)}
    </div>
    {!ballot.winner && room.status === 'active' &&
      <button type="button" className="lgr-ballot__confirm" disabled={!canVote || !player}
        onClick={() => onVote(player.id, ballot.revision)}>Confirmar voto</button>}
    <p className="lgr-ballot__code">1 vs 1. Código: {room.code}</p>
  </section>;
}
