import { useState, useCallback, useMemo, useRef, useEffect } from 'react';
import * as service from '../services';
import { compareRoom, roomErrorMessage } from '../utils/room.utils';

const COMPARABLE_STATUSES = ['active', 'finished'];

const messageOf = roomErrorMessage;

export function useRoom(currentUser) {
  const userId = currentUser?.id;
  const [roomId, setRoomId] = useState(null);
  const [room, setRoom] = useState(null);
  const [rooms, setRooms] = useState([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState(null);
  const requestRef = useRef(0);
  const listedRef = useRef(false);
  const busyRef = useRef(false);

  const fetchRoom = useCallback(async (id) => {
    const request = ++requestRef.current;
    busyRef.current = true;
    setLoading(true);
    setError(null);
    try {
      const data = await service.getRoom(id);
      if (request === requestRef.current) setRoom(data);
      return data;
    } catch (e) {
      console.error(e);
      if (request === requestRef.current) setError(messageOf(e, 'No se pudo cargar la sala'));
      return null;
    } finally {
      if (request === requestRef.current) { busyRef.current = false; setLoading(false); }
    }
  }, []);

  const act = useCallback(async (request, fallback) => {
    busyRef.current = true;
    requestRef.current += 1;
    setLoading(true);
    setError(null);
    try {
      return await request();
    } catch (e) {
      console.error(e);
      setError(messageOf(e, fallback));
      return null;
    } finally {
      busyRef.current = false;
      setLoading(false);
    }
  }, []);

  const open = useCallback(
    (id) => {
      setRoomId(id);
      return fetchRoom(id);
    },
    [fetchRoom]
  );

  const close = useCallback(() => {
    requestRef.current += 1;
    setRoomId(null);
    setRoom(null);
    setError(null);
  }, []);

  const refresh = useCallback(
    () => (roomId ? fetchRoom(roomId) : Promise.resolve(null)),
    [roomId, fetchRoom]
  );

  useEffect(() => {
    if (!roomId || !['waiting', 'active'].includes(room?.status)) return;
    let stopped = false;
    let timer;
    const sync = async () => {
      if (!document.hidden && !busyRef.current) {
        const version = requestRef.current;
        try {
          const fresh = await service.getRoom(roomId);
          if (!stopped && !busyRef.current && version === requestRef.current) {
            setRoom(fresh);
            setError((value) => value === 'No se pudo sincronizar la sala.' ? null : value);
          }
        } catch {
          if (!stopped && !busyRef.current && version === requestRef.current) {
            setError((value) => value ?? 'No se pudo sincronizar la sala.');
          }
        }
      }
      if (!stopped) timer = setTimeout(sync, 2500);
    };
    timer = setTimeout(sync, 2500);
    return () => { stopped = true; clearTimeout(timer); };
  }, [roomId, room?.status]);

  const refreshList = useCallback(async () => {
    try {
      setRooms(await service.listRooms());
    } catch (e) {
      console.error(e);
    }
  }, []);

  const loadList = useCallback(async () => {
    listedRef.current = true;
    const data = await act(() => service.listRooms(), 'No se pudieron cargar las salas');
    if (data) setRooms(data);
    return data;
  }, [act]);

  const create = useCallback(
    (teamId, fromZero = false) =>
      act(() => service.createRoom(teamId, fromZero), 'No se pudo crear la sala'),
    [act]
  );

  const join = useCallback(
    (code, teamId) => act(() => service.joinRoom(code, teamId), 'No se pudo entrar a la sala'),
    [act]
  );

  const cancel = useCallback(async () => {
    if (!roomId) return false;
    const done = await act(async () => {
      await service.cancelRoom(roomId);
      return true;
    }, 'No se pudo cancelar la sala');
    if (!done) return false;
    await fetchRoom(roomId);
    return true;
  }, [roomId, act, fetchRoom]);

  const finish = useCallback(async () => {
    if (!roomId) return false;
    const done = await act(async () => {
      await service.finishRoom(roomId);
      return true;
    }, 'No se pudo finalizar la sala');
    if (!done) return false;
    await fetchRoom(roomId);
    return true;
  }, [roomId, act, fetchRoom]);

  const pin = useCallback(
    async (pinned, targetId = roomId) => {
      if (!targetId) return false;
      const fallback = pinned ? 'No se pudo marcar la sala' : 'No se pudo quitar la estrella';
      const done = await act(async () => {
        await service.pinRoom(targetId, pinned);
        return true;
      }, fallback);
      if (done && roomId) await fetchRoom(roomId);
      if (listedRef.current) await refreshList();
      return Boolean(done);
    },
    [roomId, act, fetchRoom, refreshList]
  );

  const vote = useCallback(async (playerId, revision) => {
    if (!roomId) return false;
    const done = await act(async () => {
      await service.voteBallonDor(roomId, playerId, revision);
      return true;
    }, 'No se pudo confirmar el voto');
    if (done) await fetchRoom(roomId);
    return Boolean(done);
  }, [roomId, act, fetchRoom]);

  const members = room?.members ?? [];
  const me = members.find((member) => member.userId === userId) ?? null;
  const rival = members.find((member) => member.userId !== userId) ?? null;

  const comparison = useMemo(() => {
    if (!room || !COMPARABLE_STATUSES.includes(room.status)) return null;
    const [first, second] = room.members;
    if (!first?.team || !second?.team) return null;
    return compareRoom(room);
  }, [room]);

  const standings = useMemo(() => {
    if (!comparison) return [];
    const entries = [
      { side: 'a', member: room.members[0], points: comparison.points.a },
      { side: 'b', member: room.members[1], points: comparison.points.b },
    ];
    return comparison.points.b > comparison.points.a ? [entries[1], entries[0]] : entries;
  }, [room, comparison]);

  return {
    room,
    rooms,
    me,
    rival,
    comparison,
    standings,
    loading,
    error,
    open,
    close,
    refresh,
    loadList,
    create,
    join,
    cancel,
    finish,
    pin,
    vote,
    clearError: () => setError(null),
  };
}
