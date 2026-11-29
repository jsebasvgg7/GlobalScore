import { PlusAvatar, PlusName, PlusProfileCustomizer } from '@/shared/ui/PlusProfileStyle';
import React, { useState, useEffect } from 'react';
import {
  X, Crown, Flame, Shield, Gem, Globe, Heart,
  Trophy, Calendar, Target, Zap, Users, TrendingUp, Award,
  Star, Lock,
  Crosshair, Hash, BarChart2, Activity, BookOpen,
  CheckCircle, Eye, Aperture, Navigation, CheckSquare, Compass, BadgeCheck,
  Repeat2, Cpu, Timer, Infinity, Rocket,
  Circle, CircleDot, Layers, Sparkles,
  Percent, LayoutDashboard, Medal,
} from 'lucide-react';
import { supabase } from '@/shared/services/supabase/client';
import { LoadingDots } from '@/shared/ui';
import { ImageViewer } from "@/shared/ui";
import '../styles/UserProfilePanel.css';

/* ── helpers ── */
const fmt = (n) => Number(n || 0).toLocaleString();
const acc = (correct, predictions) =>
  predictions > 0 ? Math.round((correct / predictions) * 100) : 0;
const levelProgress = (points) => ((points % 20) / 20) * 100;
const pointsInLevel = (points) => points % 20;
const fmtDate = (d) =>
  new Date(d).toLocaleDateString('es-ES', { year: 'numeric', month: 'short' });

/* ── Mapa icon-string → componente Lucide ── */
const ICON_MAP = {
  Crosshair, Target, Hash, TrendingUp, Star,
  BarChart2, Activity, Award, BookOpen,
  CheckCircle, Eye, Aperture, Navigation, CheckSquare, Compass,
  ShieldCheck: BadgeCheck, BadgeCheck,
  Repeat2, Flame, Zap, Calendar, Cpu,
  Timer, Infinity, Rocket, Shield, Crown,
  Circle, CircleDot, Layers, Trophy, Gem,
  Sparkles, Percent, LayoutDashboard, Medal,
  Default: Star,
};

function LucideIcon({ name, size = 14, color }) {
  const Icon = ICON_MAP[name] ?? ICON_MAP.Default;
  return <Icon size={size} color={color} />;
}

/* ── Colores y labels por categoría ── */
const CATEGORY_COLORS = {
  predictions: '#8b7fc7',
  accuracy: '#34d399',
  streaks: '#ef4444',
  points: '#f59e0b',
  crowns: '#c9a227',
  special: '#fb923c',
};

const CATEGORY_LABELS = {
  predictions: 'Predicciones',
  accuracy: 'Aciertos',
  streaks: 'Rachas',
  points: 'Puntos',
  crowns: 'Coronas',
  special: 'Especiales',
};
const ALB_META_LIST = [
  { id: 'legendary_1', label: 'Foundations',       shortLabel: 'LEG I',  req: '30 jugadores · mín. 5×⭐⭐⭐⭐', spine: '#5b4fd8', spineAlt: '#3d34a5', accent: '#a599d9' },
  { id: 'legendary_2', label: 'Rising Legends',    shortLabel: 'LEG II', req: '5×⭐⭐⭐ + 5×⭐⭐⭐⭐',           spine: '#7c3aed', spineAlt: '#5b1fbd', accent: '#c4b5fd' },
  { id: 'legendary_3', label: 'Historical Depth',  shortLabel: 'LEG III',req: '5×⭐⭐ + 5×⭐⭐⭐ + 5×⭐⭐⭐⭐',    spine: '#1D9E75', spineAlt: '#0d6e50', accent: '#34d399' },
  { id: 'legendary_4', label: 'Elite Construction',shortLabel: 'LEG IV', req: '... + 1×⭐⭐⭐⭐⭐ GOAT',         spine: '#b45309', spineAlt: '#7c3b00', accent: '#f59e0b' },
  { id: 'legendary_5', label: 'The Immortals',     shortLabel: 'LEG V',  req: '... + 5×⭐⭐⭐⭐⭐ GOAT',         spine: '#9d174d', spineAlt: '#6b1130', accent: '#f472b6' },
];
/* ── Evalúa si el usuario cumple el requisito de un logro ── */
function checkUnlocked(ach, user) {
  const val = ach.requirement_value ?? 0;
  switch (ach.requirement_type) {
    case 'points': return (user.points || 0) >= val;
    case 'predictions': return (user.predictions || 0) >= val;
    case 'correct': return (user.correct || 0) >= val;
    case 'streak': return (user.best_streak || 0) >= val;
    case 'monthly_championships': return (user.monthly_championships || 0) >= val;
    default: return false;
  }
}

/* ── Sub-components básicos ── */
function SectionDivider({ icon: Icon, label, color = '#5b4fd8' }) {
  return (
    <div className="upp-divider">
      <div className="upp-divider-line" />
      <div className="upp-divider-center" style={{ color }}>
        <Icon size={13} />
        {label && <span>{label}</span>}
      </div>
      <div className="upp-divider-line" />
    </div>
  );
}

function StatCard({ icon: Icon, label, value, accent = '#5b4fd8' }) {
  return (
    <div className="upp-stat-card" style={{ '--card-accent': accent }}>
      <div className="upp-stat-card-icon">
        <Icon size={16} />
      </div>
      <div className="upp-stat-card-body">
        <span className="upp-stat-card-val">{value}</span>
        <span className="upp-stat-card-lbl">{label}</span>
      </div>
    </div>
  );
}

function CrownEntry({ crown, index }) {
  return (
    <div className="upp-crown-entry" style={{ animationDelay: `${index * 70}ms` }}>
      <Crown size={14} fill="#c9a227" color="#b8920e" />
      <div className="upp-crown-info">
        <span className="upp-crown-month">{crown.month_year}</span>
        <span className="upp-crown-pts">{fmt(crown.points)} pts</span>
      </div>
      <div className="upp-crown-pos">#{index + 1}</div>
    </div>
  );
}

function TrophyEntry({ trophy, index }) {
  return (
    <div className="upp-trophy-entry" style={{ animationDelay: `${index * 70}ms` }}>
      <Trophy size={14} fill="#0ea5a8" color="#078a8c" />
      <div className="upp-trophy-info">
        <span className="upp-trophy-period">{trophy.edition_label}</span>
        <span className="upp-trophy-pts">{fmt(trophy.points)} pts</span>
      </div>
      <div className="upp-trophy-pos">#{index + 1}</div>
    </div>
  );
}

/* ── Fila individual de logro ── */
function AchievementRow({ ach, unlocked }) {
  const color = unlocked
    ? (CATEGORY_COLORS[ach.category] || '#5b4fd8')
    : 'transparent';

  return (
    <div
      className={`upp-ach-row${unlocked ? ' upp-ach-row--on' : ' upp-ach-row--off'}`}
      style={{ '--ach-color': CATEGORY_COLORS[ach.category] || '#5b4fd8' }}
    >
      {/* Icono cuadrado */}
      <div
        className="upp-ach-icon"
        style={{ background: unlocked ? (CATEGORY_COLORS[ach.category] || '#5b4fd8') : undefined }}
      >
        {unlocked
          ? <LucideIcon name={ach.icon} size={13} color="#fff" />
          : <Lock size={11} />
        }
      </div>

      {/* Texto */}
      <div className="upp-ach-text">
        <span className="upp-ach-name">{ach.name}</span>
        <span className="upp-ach-desc">{ach.description}</span>
      </div>

      {/* Badge categoría solo si desbloqueado */}
      {unlocked && (
        <span
          className="upp-ach-cat"
          style={{
            color: CATEGORY_COLORS[ach.category] || '#5b4fd8',
            borderColor: CATEGORY_COLORS[ach.category] || '#5b4fd8',
            background: `${CATEGORY_COLORS[ach.category] || '#5b4fd8'}14`,
          }}
        >
          {CATEGORY_LABELS[ach.category] || ach.category}
        </span>
      )}
    </div>
  );
}

/* ════════════════════════════════════════════
   MAIN COMPONENT
════════════════════════════════════════════ */
export default function UserProfilePanel({ userId, onClose }) {
  const [userData, setUserData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [activeTab, setActiveTab] = useState('stats');
  const [showImage, setShowImage] = useState(false);
  const [userRanking, setUserRanking] = useState({ position: 0, totalUsers: 0 });
  const [crowns, setCrowns] = useState([]);
  const [trophies, setTrophies] = useState([]);
  const [streakData, setStreakData] = useState({ current_streak: 0, best_streak: 0 });
  const [allAch, setAllAch] = useState([]);
  const [titles, setTitles] = useState([]);
  const [mounted, setMounted] = useState(false);
  const [albumsCompleted, setAlbumsCompleted] = useState([]);

  useEffect(() => { loadData(); }, [userId]);
  useEffect(() => {
    if (!loading) setTimeout(() => setMounted(true), 30);
  }, [loading]);

  const loadData = async () => {
    try {
      setLoading(true);
      const [
        { data: user },
        { data: allUsers },
        { data: history },
        { data: trophyHistory },
        { data: available },
        { data: availTitles },
        { data: albumProg },
      ] = await Promise.all([
        supabase.from('users').select('*').eq('id', userId).single(),
        supabase.from('users').select('id, points').order('points', { ascending: false }),
        supabase.from('monthly_championship_history').select('*').eq('user_id', userId).order('awarded_at', { ascending: false }),
        supabase.from('global_championship_history').select('*').eq('user_id', userId).order('awarded_at', { ascending: false }),
        supabase.from('available_achievements').select('*').order('requirement_value', { ascending: true }),
        supabase.from('available_titles').select('*'),
        supabase.from('album_progress')
          .select('album_id, is_completed')
          .eq('user_id', userId)
          .in('album_id', ['legendary_1','legendary_2','legendary_3','legendary_4','legendary_5'])
          .eq('is_completed', true),
      ]);

      setUserData(user);
      setStreakData({ current_streak: user?.current_streak || 0, best_streak: user?.best_streak || 0 });
      setCrowns(history || []);
      setTrophies(trophyHistory || []);
      setAllAch(available || []);

      if (allUsers) {
        const idx = allUsers.findIndex(u => u.id === userId);
        setUserRanking({ position: idx + 1, totalUsers: allUsers.length });
      }

      if (availTitles && available && user) {
        const unlocked = available.filter(a => checkUnlocked(a, user));
        setTitles(availTitles.filter(t =>
          unlocked.some(a => a.id === t.requirement_achievement_id)
        ));
      }
      setAlbumsCompleted(albumProg || []);
    } catch (err) {
      console.error('Error loading profile:', err);
    } finally {
      setLoading(false);
    }
  };

  const getActiveTitle = () => {
    if (!titles.length) return null;
    return [...titles].sort((a, b) => {
      const ra = allAch.find(x => x.id === a.requirement_achievement_id);
      const rb = allAch.find(x => x.id === b.requirement_achievement_id);
      return (rb?.requirement_value || 0) - (ra?.requirement_value || 0);
    })[0];
  };

  /* ── Loading ── */
  if (loading) {
    return (
      <div className="upp-backdrop" onClick={onClose}>
        <div className="upp-panel" onClick={e => e.stopPropagation()}>
          <div className="upp-loading">
            <Users size={36} opacity={0.3} />
            <p>Cargando perfil</p>
            <LoadingDots />
          </div>
        </div>
      </div>
    );
  }

  if (!userData) return null;

  const accuracy = acc(userData.season_correct, userData.season_predictions);
  const totalAccuracy = acc(userData.correct, userData.predictions);
  const lvlProg = levelProgress(userData.points || 0);
  const lvlPts = pointsInLevel(userData.points || 0);
  const activeTitle = getActiveTitle();
  const totalCrowns = userData.monthly_championships || 0;
  const totalTrophies = userData.global_championships || 0;
  const firstName = userData.name?.split(' ')[0] || 'Jugador';
  const initials = (userData.name || 'U').slice(0, 2).toUpperCase();

  /* Separar logros desbloqueados / bloqueados */
  const unlocked = allAch.filter(a => checkUnlocked(a, userData));
  const locked = allAch.filter(a => !checkUnlocked(a, userData));

  /* Agrupar desbloqueados por categoría */
  const grouped = unlocked.reduce((acc, a) => {
    const cat = a.category || 'special';
    if (!acc[cat]) acc[cat] = [];
    acc[cat].push(a);
    return acc;
  }, {});

  const tabs = [
  { id: 'stats', label: 'Stats', icon: TrendingUp },
  { id: 'logros', label: 'Logros', icon: Star },
  { id: 'titulos', label: 'Títulos', icon: Medal },
  { id: 'albums', label: 'Álbumes', icon: BookOpen },
];

  return (
    <>
      <div
        className={`upp-backdrop${mounted ? ' upp-backdrop--in' : ''}`}
        onClick={onClose}
      />

      <div
        className={`upp-panel${mounted ? ' upp-panel--in' : ''}`}
        role="dialog"
        aria-modal="true"
        aria-label={`Perfil de ${userData.name}`}
      >
        <button className="upp-close" onClick={onClose} aria-label="Cerrar">
          <X size={14} />
        </button>

        {/* ── HEADER ── */}
        <div className="upp-header">
          <div className="upp-banner">
            {userData.equipped_banner_url ? (
              <>
                <img src={userData.equipped_banner_url} alt="Banner" className="upp-banner-img" />
                <div className="upp-banner-overlay" />
              </>
            ) : (
              <>
                <div className="upp-banner-grid" />
                <div className="upp-banner-orb upp-banner-orb--1" />
                <div className="upp-banner-orb upp-banner-orb--2" />
              </>
            )}
          </div>

          <div className="upp-avatar-row">
            <PlusAvatar userId={userId}><div
              className={`upp-av${userData.avatar_url ? ' upp-av--clickable' : ''}`}
              onClick={() => userData.avatar_url && setShowImage(true)}
            >
              {userData.avatar_url
                ? <img src={userData.avatar_url} alt={firstName} />
                : <span>{initials}</span>
              }
              <div className="upp-lv-ring">
                <Shield size={9} />
                <span>{userData.level || 1}</span>
              </div>
            </div></PlusAvatar>

            <div className="upp-name-block">
              <h2 className="upp-name"><PlusName userId={userId}>{userData.name || 'Usuario'}</PlusName></h2>
              {activeTitle && (
                <div className="upp-title-badge" style={{ '--title-color': activeTitle.color || '#5b4fd8' }}>
                  <Gem size={10} />
                  {activeTitle.name}
                </div>
              )}
              <div className="upp-rank-pill">
                <Trophy size={10} fill="#c9a227" color="#b8920e" />
                <span>#{userRanking.position}</span>
                <span className="upp-rank-of">de {userRanking.totalUsers}</span>
              </div>
            </div>
          </div>

          {(userData.nationality || userData.favorite_team || userData.favorite_player || userData.created_at) && (
            <div className="upp-info-tags">
              {userData.nationality && <span className="upp-tag"><Globe size={10} />{userData.nationality}</span>}
              {userData.favorite_team && <span className="upp-tag upp-tag--red"><Trophy size={10} />{userData.favorite_team}</span>}
              {userData.favorite_player && <span className="upp-tag upp-tag--green"><Heart size={10} />{userData.favorite_player}</span>}
              {userData.created_at && <span className="upp-tag upp-tag--gold"><Calendar size={10} />Desde {fmtDate(userData.created_at)}</span>}
            </div>
          )}

          {userData.bio && <p className="upp-bio">{userData.bio}</p>}
        </div>

        {/* ── TABS ── */}
        <div className="upp-tabs">
          {tabs.map(tab => {
            const Icon = tab.icon;
            return (
              <button
                key={tab.id}
                className={`upp-tab${activeTab === tab.id ? ' upp-tab--active' : ''}`}
                onClick={() => setActiveTab(tab.id)}
              >
                <Icon size={13} />
                <span>{tab.label}</span>
              </button>
            );
          })}
        </div>

        {/* ── CONTENIDO ── */}
        <div className="upp-content">

          {/* ════ STATS ════ */}
          {activeTab === 'stats' && (
            <div className="upp-tab-panel">
              <SectionDivider icon={Zap} label={`Nivel ${userData.level}`} color="#c9a227" />
              <div className="upp-lvl-block">
                <div className="upp-lvl-bar-wrap">
                  <div className="upp-lvl-bar">
                    <div className="upp-lvl-fill" style={{ width: `${lvlProg}%` }} />
                  </div>
                  <span className="upp-lvl-pts">{lvlPts}/20 pts</span>
                </div>
              </div>

              <SectionDivider icon={TrendingUp} label="Estadísticas de temporada" color="#5b4fd8" />
              <div className="upp-stats-grid">
                <StatCard icon={Zap} label="Puntos" value={fmt(userData.season_points)} accent="#5b4fd8" />
                <StatCard icon={Target} label="Predicciones" value={fmt(userData.season_predictions)} accent="#3B82F6" />
                <StatCard icon={Star} label="Precisión" value={`${accuracy}%`} accent="#10B981" />
                <StatCard icon={Trophy} label="Correctas" value={fmt(userData.season_correct)} accent="#F59E0B" />
                <StatCard icon={Crown} label="Coronas" value={totalCrowns} accent="#c9a227" />
                <StatCard icon={Award} label="Posición" value={`#${userRanking.position}`} accent="#EC4899" />
              </div>

              <SectionDivider icon={TrendingUp} label="Histórico total" color="#8b7fc7" />
              <div className="upp-stats-grid">
                <StatCard icon={Zap} label="Puntos" value={fmt(userData.points)} accent="#8b7fc7" />
                <StatCard icon={Target} label="Predicciones" value={fmt(userData.predictions)} accent="#6366F1" />
                <StatCard icon={Star} label="Precisión" value={`${totalAccuracy}%`} accent="#10B981" />
                <StatCard icon={Trophy} label="Correctas" value={fmt(userData.correct)} accent="#F59E0B" />
              </div>

              <SectionDivider icon={Flame} label="Rachas" color="#EF4444" />
              <div className="upp-streaks-row">
                <div className="upp-streak upp-streak--fire">
                  <Flame size={26} fill="#EF4444" color="#DC2626" />
                  <span className="upp-streak-val">{streakData.current_streak}</span>
                  <span className="upp-streak-lbl">Racha actual</span>
                </div>
                <div className="upp-streak-sep" />
                <div className="upp-streak upp-streak--gold">
                  <Star size={26} fill="#c9a227" color="#b8920e" />
                  <span className="upp-streak-val">{streakData.best_streak}</span>
                  <span className="upp-streak-lbl">Mejor racha</span>
                </div>
              </div>

              <SectionDivider icon={TrendingUp} label="Este mes" color="#8b7fc7" />
              <div className="upp-stats-grid">
                <StatCard icon={Zap} label="Pts mes" value={fmt(userData.monthly_points)} accent="#8b7fc7" />
                <StatCard icon={Target} label="Preds mes" value={fmt(userData.monthly_predictions)} accent="#6366F1" />
                <StatCard icon={Star} label="Correctas" value={fmt(userData.monthly_correct)} accent="#10B981" />
              </div>
            </div>
          )}

          {/* ════ LOGROS ════ */}
          {activeTab === 'logros' && (
            <div className="upp-tab-panel">

              {/* Título activo */}
              {activeTitle && (
                <>
                  <SectionDivider icon={Gem} label="Título activo" color={activeTitle.color || '#5b4fd8'} />
                  <div className="upp-active-title" style={{ '--title-color': activeTitle.color || '#5b4fd8' }}>
                    <div className="upp-active-title-icon"><Gem size={22} /></div>
                    <div className="upp-active-title-info">
                      <strong style={{ color: activeTitle.color || '#5b4fd8' }}>{activeTitle.name}</strong>
                      <p>{activeTitle.description}</p>
                    </div>
                    <div className="upp-equipped-tag"><Star size={9} />Equipado</div>
                  </div>
                </>
              )}

              {/* Resumen de progreso */}
              <div className="upp-ach-summary">
                <span className="upp-ach-summary-nums">
                  <strong>{unlocked.length}</strong>/{allAch.length}
                </span>
                <span className="upp-ach-summary-lbl">logros desbloqueados</span>
                <div className="upp-ach-summary-bar">
                  <div
                    className="upp-ach-summary-fill"
                    style={{ width: `${allAch.length > 0 ? Math.round((unlocked.length / allAch.length) * 100) : 0}%` }}
                  />
                </div>
              </div>

              {/* Desbloqueados agrupados por categoría */}
              {unlocked.length === 0 ? (
                <div className="upp-empty">
                  <Star size={36} opacity={0.25} />
                  <p>Haz predicciones para desbloquear logros</p>
                </div>
              ) : (
                Object.entries(CATEGORY_LABELS).map(([catKey, catLabel]) => {
                  const items = grouped[catKey];
                  if (!items || items.length === 0) return null;
                  const color = CATEGORY_COLORS[catKey];
                  return (
                    <React.Fragment key={catKey}>
                      <div className="upp-ach-cat-hdr">
                        <div className="upp-ach-cat-line" style={{ background: color }} />
                        <span className="upp-ach-cat-lbl">{catLabel}</span>
                        <span className="upp-ach-cat-count" style={{ color }}>{items.length}</span>
                      </div>
                      <div className="upp-ach-list">
                        {items.map(a => <AchievementRow key={a.id} ach={a} unlocked />)}
                      </div>
                    </React.Fragment>
                  );
                })
              )}

              {/* Bloqueados */}
              {locked.length > 0 && (
                <>
                  <div className="upp-ach-cat-hdr">
                    <div className="upp-ach-cat-line" style={{ background: 'var(--sb-border-light, #d4cfc8)', opacity: 0.5 }} />
                    <span className="upp-ach-cat-lbl" style={{ opacity: 0.45 }}>Bloqueados</span>
                    <span className="upp-ach-cat-count" style={{ opacity: 0.35 }}>{locked.length}</span>
                  </div>
                  <div className="upp-ach-list">
                    {locked.map(a => <AchievementRow key={a.id} ach={a} unlocked={false} />)}
                  </div>
                </>
              )}
            </div>
          )}

          {/* ════ TÍTULOS (Coronas + Trofeos) ════ */}
          {activeTab === 'titulos' && (
            <div className="upp-tab-panel">

              {/* ── CORONAS (Mensual) ── */}
              <SectionDivider icon={Crown} label="Coronas · Mensual" color="#c9a227" />

              {totalCrowns === 0 ? (
                <div className="upp-empty">
                  <Crown size={40} opacity={0.2} />
                  <p>¡Aún no ha ganado ningún campeonato mensual!</p>
                  <span>Acumula puntos este mes para ganar</span>
                </div>
              ) : (
                <div className="upp-crowns-showcase">
                  <Crown size={40} fill="#c9a227" color="#b8920e" />
                  <div>
                    <span className="upp-crowns-num">{totalCrowns}</span>
                    <span className="upp-crowns-lbl">
                      {totalCrowns === 1 ? 'Corona' : 'Coronas'} ganadas
                    </span>
                  </div>
                  <div className="upp-crowns-icons">
                    {Array.from({ length: Math.min(totalCrowns, 6) }).map((_, i) => (
                      <Crown
                        key={i}
                        size={20}
                        fill="#c9a227"
                        color="#b8920e"
                        style={{ opacity: 1 - i * 0.06, transform: `rotate(${(i % 2 === 0 ? -1 : 1) * 5}deg)` }}
                      />
                    ))}
                    {totalCrowns > 6 && <span className="upp-crowns-more">+{totalCrowns - 6}</span>}
                  </div>
                </div>
              )}

              {crowns.length > 0 && (
                <div className="upp-crown-history">
                  {crowns.map((c, i) => <CrownEntry key={c.id} crown={c} index={i} />)}
                </div>
              )}

              {/* ── TROFEOS (Global) ── */}
              <SectionDivider icon={Trophy} label="Trofeos · Global" color="#0ea5a8" />

              {totalTrophies === 0 ? (
                <div className="upp-empty">
                  <Trophy size={40} opacity={0.2} />
                  <p>¡Aún no ha ganado el Ranking Global!</p>
                  <span>Domina la temporada completa para ganar</span>
                </div>
              ) : (
                <div className="upp-trophies-showcase">
                  <Trophy size={40} fill="#0ea5a8" color="#078a8c" />
                  <div>
                    <span className="upp-trophies-num">{totalTrophies}</span>
                    <span className="upp-trophies-lbl">
                      {totalTrophies === 1 ? 'Trofeo' : 'Trofeos'} ganados
                    </span>
                  </div>
                  <div className="upp-trophies-icons">
                    {Array.from({ length: Math.min(totalTrophies, 6) }).map((_, i) => (
                      <Trophy
                        key={i}
                        size={20}
                        fill="#0ea5a8"
                        color="#078a8c"
                        style={{ opacity: 1 - i * 0.06, transform: `rotate(${(i % 2 === 0 ? -1 : 1) * 5}deg)` }}
                      />
                    ))}
                    {totalTrophies > 6 && <span className="upp-trophies-more">+{totalTrophies - 6}</span>}
                  </div>
                </div>
              )}

              {trophies.length > 0 && (
                <div className="upp-trophy-history">
                  {trophies.map((t, i) => <TrophyEntry key={t.id} trophy={t} index={i} />)}
                </div>
              )}
            </div>
          )}
          {/* ════ ÁLBUMES LEGENDARIOS ════ */}
          {activeTab === 'albums' && (
            <div className="upp-tab-panel">
              <SectionDivider icon={BookOpen} label="Álbumes Legendarios" color="#5b4fd8" />

              <div className="upp-albums-summary">
                <BookOpen size={32} strokeWidth={1.5} style={{ color: '#5b4fd8', opacity: 0.7 }} />
                <div>
                  <span className="upp-albums-count">{albumsCompleted.length}</span>
                  <span className="upp-albums-count-sep">/5</span>
                  <span className="upp-albums-count-lbl">álbumes completados</span>
                </div>
                <div className="upp-albums-bar-wrap">
                  <div className="upp-albums-bar">
                    <div className="upp-albums-bar-fill" style={{ width: `${(albumsCompleted.length / 5) * 100}%` }} />
                  </div>
                </div>
              </div>

              {ALB_META_LIST.map((alb) => {
                const done = albumsCompleted.some(p => p.album_id === alb.id);
                return (
                  <div
                    key={alb.id}
                    className={`upp-alb-row${done ? ' upp-alb-row--done' : ' upp-alb-row--locked'}`}
                    style={{ '--alb-accent': alb.accent }}
                  >
                    <div className="upp-alb-spine" style={{ background: `linear-gradient(180deg, ${alb.spine}, ${alb.spineAlt})` }}>
                      <span className="upp-alb-spine-label">{alb.shortLabel}</span>
                    </div>
                    <div className="upp-alb-icon">
                      {done
                        ? <BookOpen size={16} strokeWidth={2} />
                        : <Lock size={14} strokeWidth={2} />
                      }
                    </div>
                    <div className="upp-alb-info">
                      <span className="upp-alb-name">{alb.label}</span>
                      <span className="upp-alb-req">{alb.req}</span>
                    </div>
                    {done
                      ? <span className="upp-alb-badge upp-alb-badge--done"><Trophy size={10} /> Completado</span>
                      : <span className="upp-alb-badge upp-alb-badge--pending"><Lock size={9} /> Pendiente</span>
                    }
                  </div>
                );
              })}

              {albumsCompleted.length === 5 && (
                <div className="upp-alb-immortal">
                  <Crown size={22} fill="#f472b6" color="#ec4899" />
                  <div>
                    <strong>THE IMMORTALS</strong>
                    <p>Ha completado los 5 álbumes legendarios</p>
                  </div>
                </div>
              )}
            </div>
          )}

          <div style={{ height: 20 }} />
        </div>
      </div>

      {showImage && userData.avatar_url && (
        <ImageViewer
          imageUrl={userData.avatar_url}
          userName={userData.name || 'Usuario'}
          onClose={() => setShowImage(false)}
        />
      )}
    </>
  );
}