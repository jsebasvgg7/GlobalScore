import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { ArrowLeft, BadgeCheck, Check, Palette, Clock, ChartNoAxesCombined } from 'lucide-react';
import { useProbabilityAccess } from '@/shared/hooks/useProbabilityPreference';
import './PlusPage.css';

export default function PlusPage() {
  const [annual, setAnnual] = useState(false);
  const { active, loaded } = useProbabilityAccess();
  return (
    <main className="plus-page" aria-labelledby="plus-title">
      <div className="plus-page-inner">
        <header className="plus-page-toolbar">
          <Link to="/app" className="plus-page-back"><ArrowLeft size={17} aria-hidden="true" /><span>VOLVER</span></Link>
          <span className="plus-page-eyebrow">TU CUENTA / PLUS</span>
        </header>
        <div className="plus-page-layout">
          <section className="plus-page-intro" aria-labelledby="plus-title">
            <div className="plus-page-brand"><BadgeCheck size={22} aria-hidden="true" /> GLOBALSCORE <span>PLUS</span></div>
            <h1 id="plus-title">Tu fútbol.<br />{' '}Tu siguiente nivel.</h1>
            <p className="plus-page-description">Más tiempo para predecir, más contexto y un perfil con tu propio estilo.</p>
            <div className="plus-page-features">
              <div className="plus-page-feature"><Clock size={22} aria-hidden="true" /><div><h2>Predice hasta el inicio</h2><p>Con Plus puedes crear y editar hasta que empiece el partido. Gratis cierra 30 minutos antes.</p></div></div>
              <div className="plus-page-feature"><ChartNoAxesCombined size={22} aria-hidden="true" /><div><h2>Desbloqueo total de pronósticos de los partidos</h2><p>Consulta los porcentajes de victoria, empate y derrota.</p></div></div>
              <div className="plus-page-feature"><Palette size={22} aria-hidden="true" /><div><h2>Haz tuyo el ranking</h2><p>Color para tu nombre y un borde exclusivo para tu perfil.</p></div></div>
            </div>
          </section>
          <section className="plus-page-plan" aria-label="Planes GlobalScore Plus">
            <div className="plus-page-plan-header">
              <span className="plus-page-plan-label">ELIGE TU PLAN</span>
              <div className="plus-page-period" role="group" aria-label="Periodo de facturación">
                <button type="button" aria-pressed={!annual} onClick={() => setAnnual(false)}>Mensual</button>
                <button type="button" aria-pressed={annual} onClick={() => setAnnual(true)}>Anual</button>
              </div>
            </div>
            <div className="plus-page-card">
              <div className="plus-page-status"><i aria-hidden="true" />{loaded && active ? 'PLUS ACTIVO' : 'PRÓXIMAMENTE'}</div>
              <div className="plus-page-card-content">
                <h2>GlobalScore <span>plus</span></h2>
                <div className="plus-page-price" aria-live="polite"><span>${annual ? '49.99' : '4.99'}</span><small>USD / {annual ? 'año' : 'mes'}</small></div>
                <p className="plus-page-billing">{annual ? 'US$49.99 al año · Equivale a US$4.17 / mes' : 'Facturación mensual · US$4.99 al mes'}</p>
                {annual && <span className="plus-page-saving">AHORRA 16.5%</span>}
                <p className="plus-page-card-description">Sigue cada jornada con más información y dale un toque propio a tu cuenta.</p>
                <ul>
                  <li><Check size={16} aria-hidden="true" /><span>Predice hasta el inicio del partido · 30 minutos más que Gratis</span></li>
                  <li><Check size={16} aria-hidden="true" /><span>Desbloqueo total de pronósticos de los partidos</span></li>
                  <li><Check size={16} aria-hidden="true" /><span>Nombre personalizado y borde exclusivo de perfil</span></li>
                </ul>
                <div className="plus-page-card-footer">
                  <p>Precios previstos en US$. Las compras todavía no están disponibles.</p>
                  <button type="button" className="plus-page-purchase" disabled>Suscripciones próximamente</button>
                </div>
              </div>
            </div>
            <p className="plus-page-note">Los porcentajes son una guía estadística y no garantizan resultados.</p>
          </section>
        </div>
      </div>
    </main>
  );
}
