import { paths } from '@/shared/routing/paths';
import { useEffect, useRef, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useLogbook } from '../hooks/useLogbook';
import { useCurrentRoom } from '../hooks/useCurrentRoom';
import { useIsMobile } from '../hooks/useIsMobile';
import { getTopScorer } from '../utils/logbook.utils';
import { useBallotCandidates } from '../hooks/useBallotCandidates';
import TeamSelector from '../components/TeamSelector';
import TeamForm from '../components/TeamForm';
import SeasonSummary from '../components/SeasonSummary';
import PlayerCard from '../components/PlayerCard';
import RivalCard from '../components/RivalCard';
import PlayerSortList from '../components/PlayerSortList';
import AddPlayerForm from '../components/AddPlayerForm';
import RoomSplitButton from '../components/room/RoomSplitButton';
import LogbookDesktop from './LogbookDesktop';
import './LogbookPage.css';

const CONFIRM_WINDOW_MS = 3000;

export default function LogbookPage({ currentUser }) {
  const {
    teams,
    activeTeam,
    stats,
    loading,
    loaded,
    error,
    reload,
    selectTeam,
    createTeam,
    removeTeam,
    updateTeamInfo,
    adjustTeamCounter,
    adjustPlayerCounter,
    addPlayer,
    removePlayer,
    reorderPlayers,
  } = useLogbook(currentUser);

  const ballot = useBallotCandidates(activeTeam);
  const isMobile = useIsMobile();
  const navigate = useNavigate();
  const { path: currentRoomPath } = useCurrentRoom();
  const [confirming, setConfirming] = useState(false);
  const [sorting, setSorting] = useState(false);
  const timer = useRef(null);
  const activeId = activeTeam?.id ?? null;

  useEffect(() => {
    setConfirming(false);
    setSorting(false);
    clearTimeout(timer.current);
  }, [activeId]);

  useEffect(() => () => clearTimeout(timer.current), []);

  const handleCreate = () => createTeam();

  const handleRooms = () => navigate(currentRoomPath);

  const handleNewRoom = () => navigate(paths.rooms);

  const handleDelete = async () => {
    if (!confirming) {
      setConfirming(true);
      timer.current = setTimeout(() => setConfirming(false), CONFIRM_WINDOW_MS);
      return;
    }
    clearTimeout(timer.current);
    setConfirming(false);
    const wasLast = teams.length === 1;
    const removed = await removeTeam(activeId);
    if (removed && wasLast) await createTeam();
  };

  const showEmpty = loaded && !loading && !activeTeam;
  const showLoading = loading && !activeTeam;
  const topScorer = activeTeam ? getTopScorer(activeTeam) : null;

  if (!isMobile) {
    return (
      <LogbookDesktop
        ballot={ballot}
        teams={teams}
        activeTeam={activeTeam}
        stats={stats}
        showEmpty={showEmpty}
        showLoading={showLoading}
        error={error}
        reload={reload}
        confirming={confirming}
        onSelect={selectTeam}
        onCreate={handleCreate}
        onRooms={handleRooms}
        onNewRoom={handleNewRoom}
        onDelete={handleDelete}
        onUpdateTeam={updateTeamInfo}
        onAdjustTeam={adjustTeamCounter}
        onAdjustPlayer={adjustPlayerCounter}
        onAddPlayer={addPlayer}
        onRemovePlayer={removePlayer}
      />
    );
  }

  return (
    <main className="lg-page">
      <header className="lg-header">
        <RoomSplitButton prefix="lg" onRooms={handleRooms} onNewRoom={handleNewRoom} />
        <h1 className="lg-header__title">Mi Libreta Fútbolera</h1>
        {activeTeam && (
          <p className="lg-header__subtitle">
            {activeTeam.name} · {activeTeam.game}
          </p>
        )}
      </header>

      {ballot.error && <p role="alert">{ballot.error} <button type="button" onClick={ballot.reload}>Reintentar</button></p>}
      {error && (
        <div className="lg-banner" role="alert">
          <span>{error}</span>
          <button type="button" className="lg-banner__retry" onClick={reload}>
            Reintentar
          </button>
        </div>
      )}

      {showLoading && <p className="lg-status">Cargando libreta…</p>}

      {showEmpty && (
        <section className="lg-card lg-empty">
          <h2 className="lg-section-title">Crea tu primer equipo</h2>
          <p className="lg-hint">Lleva tus partidos, goles y jugadores destacados en un solo lugar.</p>
          <button type="button" className="lg-btn lg-btn--primary" onClick={handleCreate}>
            Crear equipo
          </button>
        </section>
      )}

      {activeTeam && (
        <>
          <TeamSelector
            teams={teams}
            activeId={activeId}
            onSelect={selectTeam}
            onCreate={handleCreate}
          />
          <TeamForm team={activeTeam} onChange={updateTeamInfo} />
          <SeasonSummary team={activeTeam} stats={stats} onAdjust={adjustTeamCounter} />
          {activeTeam.archivedGoals > 0 && (
            <p className="lg-history">
              Incluye {activeTeam.archivedGoals}{' '}
              {activeTeam.archivedGoals === 1 ? 'gol' : 'goles'} de jugadores eliminados
            </p>
          )}

          <section className="lg-card lg-players" aria-label="Jugadores destacados">
            <div className="lg-players__head">
              <h2 className="lg-section-title">Jugadores destacados</h2>
              {activeTeam.players.length > 1 && (
                <button
                  type="button"
                  className={`lg-btn lg-players__sort${sorting ? ' lg-btn--primary' : ''}`}
                  onClick={() => setSorting((value) => !value)}
                  aria-pressed={sorting}
                >
                  {sorting ? 'Listo' : 'Ordenar'}
                </button>
              )}
            </div>
            <p className="lg-hint">
              Un gol aquí sube GA automáticamente.
              {topScorer && ` Máximo goleador: ${topScorer.name} (${topScorer.goals}).`}
            </p>
            <div className="lg-players__list">
              {sorting ? (
                <PlayerSortList players={activeTeam.players} onReorder={reorderPlayers} />
              ) : (
                activeTeam.players.map((player) => (
                  <PlayerCard
                    key={player.id}
                    player={player}
                    ballot={ballot}
                    onAdjust={adjustPlayerCounter}
                    onRemove={removePlayer}
                  />
                ))
              )}
              <RivalCard
                value={activeTeam.opponentOwnGoals}
                onAdjust={(delta) => adjustTeamCounter('opponentOwnGoals', delta)}
              />
            </div>
            <AddPlayerForm onAdd={addPlayer} />
          </section>

          <button
            type="button"
            className={`lg-btn lg-delete${confirming ? ' lg-delete--confirm' : ''}`}
            onClick={handleDelete}
          >
            {confirming ? 'Toca otra vez para borrar' : 'Borrar este equipo'}
          </button>
        </>
      )}
    </main>
  );
}
