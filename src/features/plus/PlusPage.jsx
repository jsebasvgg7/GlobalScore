import { paths } from '@/shared/routing/paths';
import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useLocation } from 'react-router-dom';
import { ArrowLeft, BadgeCheck, Check, Palette, Clock, ChartNoAxesCombined, RefreshCw } from 'lucide-react';
import { useProbabilityAccess, refreshPlusBenefits } from '@/shared/hooks/useProbabilityPreference';
import './PlusPage.css';
import { claimPlusWelcome, isFulfilledPurchase, plusPurchaseAccessLabel } from './activation';
import PlusActivationModal from './components/PlusActivationModal';
import LegalLinks from '@/features/legal/LegalLinks';
import Footer from '@/shared/layout/Footer';
import '@/features/legal/LegalPage.css';
import { supabase } from '@/shared/services/supabase/client';
import { startBoldCheckout, boldRequest } from './bold';

export default function PlusPage() {
  const navigate = useNavigate();
  const location = useLocation();
  const [welcome, setWelcome] = useState(null);
  const [annual, setAnnual] = useState(false);
  const { active, loaded, error: accessError } = useProbabilityAccess();
  const accessLabel = plusPurchaseAccessLabel({ active, loaded, error: accessError });
  const [plans, setPlans] = useState(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [payment, setPayment] = useState(null);
  const [environment, setEnvironment] = useState(null);
  const [reload, setReload] = useState(0);
  useEffect(() => {
    let alive = true;
    let timer;
    let resumeNeeded = true;
    setWelcome(null);
    setPlans(null);
    setPayment(null);
    setMessage('');
    const load = async () => {
      try {
        const { data: { user } } = await supabase.auth.getUser();
        if (!user || !alive) return;
        const result = await boldRequest({ action: 'plans' });
        if (!alive) return;
        setPlans(result.plans);
        setEnvironment(result.environment);
        let reference = new URLSearchParams(window.location.search).get('payment_reference');
        let attempts = 0;
        const check = async () => {
          try {
            const current = await boldRequest({ action: 'status', reference });
            if (!alive) return;
            if (!current.reference) return;
            reference = current.reference;
            setPayment(current);
            setMessage('');
            if (isFulfilledPurchase(current)) {
              const claimed = await claimPlusWelcome({
                payment: current, owner: user.id, refresh: refreshPlusBenefits,
                currentOwner: async () => (await supabase.auth.getUser()).data.user?.id,
                storage: window.localStorage, alive: () => alive,
              });
              if (!alive) return;
              if (claimed) { resumeNeeded = false; setWelcome(user.id); return; }
            }
            resumeNeeded = !['DECLINED', 'VOIDED', 'ERROR'].includes(current.status) && !(current.status === 'APPROVED' && current.environment === 'test');
            if (!['DECLINED', 'VOIDED', 'ERROR'].includes(current.status) && !(current.status === 'APPROVED' && current.environment === 'test') && ++attempts < 30) timer = setTimeout(check, 5000);
          } catch (error) { if (alive) setMessage(error.message); }
        };
        await check();
      } catch (error) { if (alive) setMessage(error.message); }
    };
    load();
    const onIdentity = () => { alive = false; clearTimeout(timer); setWelcome(null); setPlans(null); setPayment(null); setReload(value => value + 1); };
    const onResume = () => { if (resumeNeeded && document.visibilityState === 'visible') setReload(value => value + 1); };
    window.addEventListener('focus', onResume);
    document.addEventListener('visibilitychange', onResume);
    window.addEventListener('globalscore:identity-session', onIdentity);
    return () => { alive = false; clearTimeout(timer); window.removeEventListener('focus', onResume); document.removeEventListener('visibilitychange', onResume); window.removeEventListener('globalscore:identity-session', onIdentity); };
  }, [reload, location.search]);
  const plan = plans?.find((item) => item.id === (annual ? 'annual' : 'monthly'));
  const price = new Intl.NumberFormat('es-CO').format((plan?.amount_in_cents ?? (annual ? 23999900 : 1999900)) / 100);
  const purchase = async () => {
    if (accessLabel || !plan || busy) return;
    setBusy(true);
    setMessage('');
    try { await startBoldCheckout(annual ? 'annual' : 'monthly'); }
    catch (error) { setMessage(error.message); setBusy(false); }
  };
  return (
    <main className="plus-page" aria-labelledby="plus-title">
      <PlusActivationModal open={Boolean(welcome) && active} onDismiss={() => { setWelcome(null); navigate(paths.dashboard); }} onExplore={() => { setWelcome(null); navigate(`${paths.dashboard}&view=matches`); }} />
      <div className="plus-page-inner">
        <header className="plus-page-toolbar">
          <Link to={paths.dashboard} className="plus-page-back"><ArrowLeft size={17} aria-hidden="true" /><span>VOLVER</span></Link>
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
              <div className="plus-page-status"><i aria-hidden="true" />{loaded && active ? 'PLUS ACTIVO' : environment === 'test' ? 'PAGOS DE PRUEBA' : plans ? 'ELIGE PLUS' : 'PRÓXIMAMENTE'}</div>
              <div className="plus-page-card-content">
                <h2>GlobalScore <span>plus</span></h2>
                <div className="plus-page-price" aria-live="polite"><span>${price}</span><small>COP / {annual ? 'año' : 'mes'}</small></div>
                <p className="plus-page-billing">Un pago por {annual ? '12 meses' : '1 mes'} · Sin renovación automática</p>
                <p className="plus-page-card-description">Sigue cada jornada con más información y dale un toque propio a tu cuenta.</p>
                <ul>
                  <li><Check size={16} aria-hidden="true" /><span>Predice hasta el inicio del partido · 30 minutos más que Gratis</span></li>
                  <li><Check size={16} aria-hidden="true" /><span>Desbloqueo total de pronósticos de los partidos</span></li>
                  <li><Check size={16} aria-hidden="true" /><span>Nombre personalizado y borde exclusivo de perfil</span></li>
                </ul>
                <div className="plus-page-card-footer">
                  <p>{active ? 'Tu Plus ya está activo. Podrás volver a comprar cuando venza.' : environment === 'test' ? 'Modo de prueba: no se realizan cobros reales ni se activa Plus.' : 'Pago seguro con Bold. Plus se activa después de confirmar tu pago.'}</p>
                  {payment && <p role="status">{payment.status === 'APPROVED' && payment.fulfilled_at && active ? 'Pago confirmado. Tu acceso Plus está activo.' : payment.status === 'APPROVED' ? payment.environment === 'test' ? 'Pago de prueba aprobado. No activa Plus.' : 'Pago aprobado. Esperando la activación de Plus.' : payment.status === 'PENDING' ? 'Tu pago está pendiente de confirmación. Puedes revisar su estado sin volver a pagar.' : 'El pago no se completó. Puedes intentarlo de nuevo.'}</p>}
                  {message && <p role="alert">{message}</p>}
                  <div className="plus-page-actions">
                    <button type="button" className="plus-page-purchase" disabled={Boolean(accessLabel) || !plan || busy || (payment?.status === 'PENDING' && Boolean(payment.transaction_id))} onClick={purchase}>{accessLabel || (busy ? 'Preparando pago…' : !plan ? 'Pagos no disponibles' : environment === 'test' ? 'Probar pago con Bold' : 'Pagar con Bold')}</button>
                    <button type="button" className="plus-page-refresh" aria-label="Actualizar estado" title="Actualizar estado" onClick={() => { setReload((value) => value + 1); refreshPlusBenefits(); }} disabled={busy}><RefreshCw size={18} aria-hidden="true" /></button>
                  </div>
                </div>
              </div>
            </div>
            <LegalLinks newTab />
            <p className="plus-page-note">Los porcentajes son una guía estadística y no garantizan resultados.</p>
          </section>
        </div>
        <Footer showLinks={false} />
      </div>
    </main>
  );
}
