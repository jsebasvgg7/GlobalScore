import { useCallback, useRef, useState } from 'react';
import { ArrowUpRight, Bell, ChartNoAxesCombined, House, Plus, Settings2, Trophy } from 'lucide-react';
import PlusActivationModal from '../components/PlusActivationModal';
import './PlusActivationPreview.css';

const matches = [
  { league: 'PREMIER LEAGUE', home: 'Manchester City', away: 'Arsenal', time: '16:00', initials: ['MC', 'AR'] },
  { league: 'LA LIGA', home: 'Real Madrid', away: 'Barcelona', time: '18:00', initials: ['RM', 'FCB'] },
  { league: 'SERIE A', home: 'Inter', away: 'Juventus', time: '20:00', initials: ['INT', 'JUV'] },
];

export default function PlusActivationPreview() {
  const [open, setOpen] = useState(true);
  const [theme, setTheme] = useState(() => localStorage.getItem('app-theme') === 'dark' ? 'dark' : 'light');
  const trigger = useRef(null);
  const dismiss = useCallback(() => {
    setOpen(false);
    requestAnimationFrame(() => trigger.current?.focus());
  }, []);

  return (
    <main className="activation-preview" data-theme={theme}>
      <aside className="activation-preview-sidebar" aria-hidden="true">
        <span className="activation-preview-logo"><Trophy size={21} /></span>
        <House size={20} /><ChartNoAxesCombined size={20} /><Trophy size={20} />
        <span className="activation-preview-sidebar-plus"><Plus size={22} /></span>
        <Settings2 size={20} />
      </aside>
      <div className="activation-preview-workspace">
        <header className="activation-preview-header"><span>GlobalScore<span className="activation-preview-wordmark-plus"> / PLUS</span></span><Bell size={19} /></header>
        <section className="activation-preview-intro">
          <p>TU PRÓXIMA GRAN JUGADA</p><h1>El fútbol se vive<br /><span>un paso adelante.</span></h1>
          <div className="activation-preview-description">Cada partido, una nueva historia. Haz la tuya.</div>
        </section>
        <section className="activation-preview-matches" aria-label="Partidos de ejemplo">
          <div className="activation-preview-section-title"><h2>La jornada de hoy</h2><span>VER PARTIDOS <ArrowUpRight size={14} /></span></div>
          {matches.map(match => (
            <article className="activation-preview-match" key={match.league}>
              <div className="activation-preview-match-heading"><span>{match.league}</span><span>{match.time}</span></div>
              <div className="activation-preview-teams"><span><i>{match.initials[0]}</i>{match.home}</span><b>— : —</b><span><i>{match.initials[1]}</i>{match.away}</span></div>
            </article>
          ))}
        </section>
        <div className="activation-preview-controls">
          <span>Vista previa · bienvenida Plus</span>
          <div className="activation-preview-themes" role="group" aria-label="Tema de la vista previa">
            <button type="button" aria-pressed={theme === 'light'} onClick={() => { setTheme('light'); setOpen(true); }}>Claro</button>
            <button type="button" aria-pressed={theme === 'dark'} onClick={() => { setTheme('dark'); setOpen(true); }}>Oscuro</button>
          </div>
          <button ref={trigger} type="button" onClick={() => setOpen(true)}>Volver a ver el modal <ArrowUpRight size={15} /></button>
        </div>
      </div>
      <PlusActivationModal theme={theme} open={open} onDismiss={dismiss} onExplore={dismiss} />
    </main>
  );
}
