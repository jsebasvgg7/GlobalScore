import { useCallback, useEffect, useRef, useState } from 'react';
import { getBallotForTeam, nominateCandidate } from '../services/room.service';
import { roomErrorMessage } from '../utils/room.utils';

export function useBallotCandidates(team) {
  const [room, setRoom] = useState(null);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(null);
  const request = useRef(0);
  const saving = useRef(false);
  const teamId = team?.id;
  const reload = useCallback(async () => {
    const version = ++request.current;
    setBusy(true);
    try {
      const data = teamId ? await getBallotForTeam(teamId) : null;
      if (version === request.current) { setRoom(data); setError(null); }
    } catch (failure) {
      if (version === request.current) setError(roomErrorMessage(failure, 'No se pudo cargar el Balón de Oro'));
    } finally {
      if (version === request.current) setBusy(false);
    }
  }, [teamId]);
  useEffect(() => {
    setRoom(null);
    reload();
    const refresh = () => { if (!saving.current) reload(); };
    window.addEventListener('focus', refresh);
    return () => { request.current += 1; window.removeEventListener('focus', refresh); };
  }, [reload]);
  const selected = room?.ballonDor.candidates[team?.userId] ?? [];
  const toggle = async (playerId) => {
    if (!room || saving.current || busy) return;
    saving.current = true;
    setBusy(true);
    const version = request.current;
    try {
      await nominateCandidate(room.id, playerId, !selected.some((p) => p.id === playerId));
      if (version === request.current) await reload();
    } catch (failure) {
      if (version === request.current) setError(roomErrorMessage(failure, 'No se pudo guardar el candidato'));
    } finally {
      saving.current = false;
      if (version === request.current) setBusy(false);
    }
  };
  return { room, busy, error, selected, toggle, reload };
}
