import { useMatchDeadline } from '@/shared/hooks/useMatchDeadline';
import React, { useState, useEffect, useRef } from "react";
import { CheckCircle2, Equal, TrendingDown, TrendingUp } from "lucide-react";
import { getProbabilityTrend, hasMatchProbability } from "@/shared/utils/matchProbability";
import { useShowProbabilities, useProbabilityMatch } from "@/shared/hooks/useProbabilityPreference";
import '../styles/MatchCard.css';
import { useTheme } from '@/context/ThemeContext';
import { resolveLeagueLogoUrl } from '@/shared/utils/logoHelper.js';

// ── Icono espadas knockout ────────────────────────────────────
const SwordsIcon = ({ className }) => (
  <svg className={className} xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"
    fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
    <polyline points="14.5 17.5 3 6 3 3 6 3 17.5 14.5" />
    <line x1="13" y1="19" x2="19" y2="13" />
    <line x1="16" y1="16" x2="20" y2="20" />
    <line x1="19" y1="21" x2="21" y2="19" />
    <polyline points="9.5 14.5 3 21" />
    <polyline points="14.5 9.5 21 3 21 6 18 6" />
  </svg>
);

// ── Icono reloj ───────────────────────────────────────────────
const ClockIcon = ({ className }) => (
  <svg className={className} xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24"
    fill="none" stroke="currentColor" strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
    <circle cx="12" cy="12" r="9" />
    <polyline points="12 7 12 12 15 14" />
  </svg>
);

export default function MatchCard({ match, userPred, onPredict, isActive = false }) {
  const { theme } = useTheme();
  const leagueLogoUrl = resolveLeagueLogoUrl(match.league, theme, match.league_logo_url);
  const [homeScore, setHomeScore] = useState(userPred?.home_score ?? "");
  const [awayScore, setAwayScore] = useState(userPred?.away_score ?? "");
  const [advancingTeam, setAdvancingTeam] = useState(userPred?.predicted_advancing_team ?? null);
  const [isSaved, setIsSaved] = useState(userPred !== undefined);
  const [isSaving, setIsSaving] = useState(false);
  const saveTimeoutRef = useRef(null);
  const onPredictRef = useRef(onPredict);
  const savedHome = userPred?.home_score;
  const savedAway = userPred?.away_score;
  const savedAdvancing = userPred?.predicted_advancing_team ?? null;

  useEffect(() => { onPredictRef.current = onPredict; }, [onPredict]);

  useEffect(() => {
    setHomeScore(userPred?.home_score ?? "");
    setAwayScore(userPred?.away_score ?? "");
    setAdvancingTeam(userPred?.predicted_advancing_team ?? null);
    setIsSaved(userPred !== undefined);
  }, [userPred]);

  const { deadline, closed: isPastDeadline } = useMatchDeadline(match);
  const isLive = match.status === "live";
  const isDisabled = isPastDeadline || match.status !== "pending";

  useEffect(() => {
    if (isDisabled) return;
    if (saveTimeoutRef.current) clearTimeout(saveTimeoutRef.current);

    const home = parseInt(homeScore);
    const away = parseInt(awayScore);
    const isValid = !isNaN(home) && !isNaN(away) && homeScore !== "" && awayScore !== "";
    const isDiff =
      home !== savedHome ||
      away !== savedAway ||
      advancingTeam !== savedAdvancing;

    if (isValid && isDiff) {
      setIsSaved(false);
      saveTimeoutRef.current = setTimeout(async () => {
        setIsSaving(true);
        try {
          await onPredictRef.current(match.id, home, away, advancingTeam);
          setTimeout(() => { setIsSaved(true); setIsSaving(false); }, 300);
        } catch (err) {
          console.error("❌ Error guardando:", err);
          setIsSaving(false);
        }
      }, 1000);
    }
    return () => { if (saveTimeoutRef.current) clearTimeout(saveTimeoutRef.current); };
  }, [homeScore, awayScore, advancingTeam, isDisabled, match.id, savedHome, savedAway, savedAdvancing]);

  const handleScoreChange = (team, value) => {
    if (isDisabled) return;
    const n = parseInt(value, 10);
    const score = isNaN(n) || n < 0 ? value : Math.min(n, 20);
    team === "home" ? setHomeScore(score) : setAwayScore(score);
    setIsSaved(false);
  };

  const handleAdvancingTeamClick = (team) => {
    if (isDisabled || !match.is_knockout) return;
    setAdvancingTeam((prev) => (prev === team ? null : team));
    setIsSaved(false);
  };

  // ── Pill de estado ────────────────────────────────────────
  const pillConfig = isLive
    ? { label: "En vivo", mod: "live" }
    : isPastDeadline
      ? { label: "Cerrado", mod: "expired" }
      : isSaving
        ? { label: "Guardando…", mod: "saving" }
        : isSaved
          ? { label: "Guardado", mod: "saved" }
          : { label: "Pendiente", mod: "pending" };

  match = useProbabilityMatch(match);
  const probabilitiesEnabled = useShowProbabilities();
  const showProb = probabilitiesEnabled && hasMatchProbability(match);
  const trend = showProb ? getProbabilityTrend(match) : null;

  // ── Clases raíz ───────────────────────────────────────────
  const cardClasses = [
    "mc-card",
    isActive ? "mc-card--active" : "",
    isLive ? "mc-card--live" : "",
    isPastDeadline ? "mc-card--expired" : "",
  ].filter(Boolean).join(" ");

  // ── Bloque reutilizable por equipo ────────────────────────
  const TeamBlock = ({ side }) => {
    const isHome = side === "home";
    const teamName = isHome ? match.home_team : match.away_team;
    const logoUrl = isHome ? match.home_team_logo_url : match.away_team_logo_url;
    const logoEmoji = isHome ? match.home_team_logo : match.away_team_logo;
    const score = isHome ? homeScore : awayScore;
    const isAdv = advancingTeam === side;

    // ← sin mc-team-block--tap, sin onClick en el bloque
    const blockClasses = [
      "mc-team-block",
      isAdv ? "mc-team-block--on" : "",
    ].filter(Boolean).join(" ");

    // ← cursor pointer solo en el escudo cuando es knockout
    const shieldClasses = [
      "mc-shield-wrap",
      match.is_knockout && !isDisabled ? "mc-shield-wrap--tap" : "",
    ].filter(Boolean).join(" ");

    const scoreBoxClasses = [
      "mc-score-box",
      (isSaved || isDisabled) ? "mc-score-box--done" : "",
    ].filter(Boolean).join(" ");

    const sideTrend = trend ? trend[side] : null;
    const TrendIcon = sideTrend === "up" ? TrendingUp : TrendingDown;

    const nameText = (
      <span className={`mc-team-name mc-team-name--${isHome ? "top" : "bottom"}`}>
        {teamName}
      </span>
    );

    const nameEl = showProb ? (
      <div className={`mc-team-head mc-team-head--${isHome ? "top" : "bottom"}`}>
        {nameText}
        <span className={`mc-prob mc-prob--${sideTrend}`}>
          <TrendIcon size={13} aria-hidden="true" />
          {isHome ? match.prob_home : match.prob_away}%
        </span>
      </div>
    ) : nameText;

    const rowEl = (
      <div className="mc-team-row">
        {/* ← onClick y clase --tap solo en el escudo */}
        <div
          className={shieldClasses}
          onClick={() => handleAdvancingTeamClick(side)}
        >
          {logoUrl ? (
            <img
              src={logoUrl}
              alt={teamName}
              className="mc-shield-img"
              onError={(e) => (e.target.style.display = "none")}
            />
          ) : (
            <span className="mc-shield-emoji">{logoEmoji || "⚽"}</span>
          )}
          {isAdv && !isDisabled && (
            <div className="mc-adv-badge">
              <CheckCircle2 size={7} />
            </div>
          )}
        </div>
        <div className={scoreBoxClasses}>
          <input
            type="number" min="0" max="20"
            className="mc-score-input"
            value={score}
            onChange={(e) => handleScoreChange(side, e.target.value)}
            placeholder="—"
            disabled={isDisabled}
          />
        </div>
      </div>
    );

    return (
      <div className={blockClasses}>
        {isHome ? <>{nameEl}{rowEl}</> : <>{rowEl}{nameEl}</>}
      </div>
    );
  };

  return (
    <div className="mc-wrap">
      <div className={cardClasses}>

        {/* ══════════════════════════════
            HEADER: liga + pill
        ══════════════════════════════ */}
        <div className="mc-header">
          <div className="mc-header-left">
            <div className="mc-league-icon">
              {leagueLogoUrl ? (
                <img
                  key={leagueLogoUrl}
                  src={leagueLogoUrl}
                  alt={match.league}
                  className="mc-league-logo"
                  onError={(e) => (e.target.style.display = "none")}
                />
              ) : (
                <span className="mc-league-emoji">🏆</span>
              )}
            </div>
            <span className="mc-league-name">{match.league || "Liga"}</span>
          </div>

          <span className={`mc-pill mc-pill--${pillConfig.mod}`}>
            {pillConfig.mod === "live" && <span className="mc-live-dot" />}
            {pillConfig.mod === "saving" && <span className="mc-saving-ring" />}
            {pillConfig.label}
          </span>
        </div>

        {/* ══════════════════════════════
            BODY: local / divisor / visitante
        ══════════════════════════════ */}
        <div className="mc-body">
          <TeamBlock side="home" />

          <div className="mc-divider">
            <div className="mc-divider-line" />
            {showProb ? (
              <span className="mc-prob mc-prob--draw">
                <Equal size={13} aria-hidden="true" />
                {match.prob_draw}%
              </span>
            ) : match.is_knockout && !isDisabled
              ? <SwordsIcon className="mc-swords-icon" />
              : <span className="mc-vs-label">VS</span>
            }
            <div className="mc-divider-line" />
          </div>

          <TeamBlock side="away" />
        </div>

        {/* ══════════════════════════════
            FOOTER: hora | fecha
        ══════════════════════════════ */}
        <div className="mc-footer">
          <div className="mc-metric" role="group" aria-label={`Cierre de pronósticos: ${deadline?.toLocaleString('es-CO', { timeZone: 'America/Bogota' }) || 'No disponible'}`}>
            <ClockIcon className="mc-metric-icon" />
            <span className="mc-metric-val">{deadline?.toLocaleTimeString('es-CO', { timeZone: 'America/Bogota', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }) || '—'}</span>
          </div>
          <div className="mc-footer-divider" />
          <div className="mc-metric" role="group" aria-label={`Inicio del partido: ${match.time || 'No disponible'}`}>
            <span className="mc-metric-val">{match.time?.slice(0, 5) || '—'}</span>
          </div>
          <div className="mc-footer-divider" />
          <div className="mc-metric" role="group" aria-label={`Fecha del partido: ${match.date || 'No disponible'}`}>
            <span className="mc-metric-val">{match.date || '—'}</span>
          </div>
        </div>

      </div>
    </div>
  );
}