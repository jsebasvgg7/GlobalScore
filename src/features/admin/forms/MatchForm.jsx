import { matchKickoff, predictionDeadline } from '@/shared/utils/predictionDeadline';
import React, { useState } from 'react';
import { Plus } from 'lucide-react';
import { getLogoUrlByTeamName, getLeagueLogoUrlDirect } from '@/shared/utils/logoHelper.js';
import { supabase } from '@/shared/services/supabase/client';
import LeagueCombobox, { rememberLeague } from './LeagueCombobox';

export default function MatchForm({ onAdd, onClose, styles: s }) {
    const [form, setForm] = useState({
        id: '', league: '', home_team: '', away_team: '',
        home_team_logo: '🏠', away_team_logo: '✈️',
        date: '', time: '',
        is_knockout: false,
        prob_home: '', prob_draw: '', prob_away: '',
    });
    const [sending, setSending] = useState(false);
    const kickoff = matchKickoff(form.date, form.time);
    const freeClose = kickoff ? predictionDeadline({ kickoff_at: kickoff.toISOString() }) : null;
    const formatClose = (value) => value?.toLocaleString('es-CO', { timeZone: 'America/Bogota', dateStyle: 'short', timeStyle: 'short' }) || 'Selecciona fecha y hora';
    const set = (k, v) => setForm(p => ({ ...p, [k]: v }));

    const probValues = [form.prob_home, form.prob_draw, form.prob_away];
    const probSum = probValues.reduce((total, v) => total + (parseInt(v, 10) || 0), 0);
    const probReady = probValues.every(v => v !== '') && probSum === 100;

    const handleChange = async (e) => {
        const { name, value, type, checked } = e.target;

        if (name === 'id' && value.length === 12) {
            const day = value.slice(0, 2);
            const month = value.slice(2, 4);
            const year = `20${value.slice(4, 6)}`;
            const home = value.slice(6, 9).toUpperCase();
            const away = value.slice(9, 12).toUpperCase();
            const dateStr = `${year}-${month}-${day}`;
            const homeLogoUrl = await getLogoUrlByTeamName(supabase, home, form.league);
            const awayLogoUrl = await getLogoUrlByTeamName(supabase, away, form.league);
            setForm(p => ({
                ...p, id: value,
                home_team: home, away_team: away,
                date: dateStr,
                home_team_logo_url: homeLogoUrl,
                away_team_logo_url: awayLogoUrl,
            }));
            return;
        }
        if (name === 'date') {
            setForm(p => ({ ...p, date: value }));
            return;
        }
        if (name === 'time') {
            setForm(p => ({ ...p, time: value }));
            return;
        }

        if (name.startsWith('prob_')) {
            const n = parseInt(value, 10);
            set(name, Number.isNaN(n) ? '' : Math.min(100, Math.max(0, n)));
            return;
        }

        set(name, type === 'checkbox' ? checked : value);

        if (name === 'home_team' && value && form.league) {
            const url = await getLogoUrlByTeamName(supabase, value, form.league);
            if (url) set('home_team_logo_url', url);
        }
        if (name === 'away_team' && value && form.league) {
            const url = await getLogoUrlByTeamName(supabase, value, form.league);
            if (url) set('away_team_logo_url', url);
        }
        if (name === 'league' && value) {
            const ll = getLeagueLogoUrlDirect(value);
            if (ll) set('league_logo_url', ll);
        }
    };

    const submit = async () => {
        if (!form.id || !form.home_team || !form.away_team ||
            !form.date || !form.time || !kickoff || !probReady) return;
        setSending(true);
        try {
            const homeLogoUrl = await getLogoUrlByTeamName(supabase, form.home_team, form.league);
            const awayLogoUrl = await getLogoUrlByTeamName(supabase, form.away_team, form.league);
            await onAdd({
                id: form.id, league: form.league,
                home_team: form.home_team, away_team: form.away_team,
                home_team_logo: form.home_team_logo, away_team_logo: form.away_team_logo,
                home_team_logo_url: homeLogoUrl,
                away_team_logo_url: awayLogoUrl,
                league_logo_url: getLeagueLogoUrlDirect(form.league),
                date: form.date, time: form.time,
                kickoff_at: kickoff.toISOString(),
                deadline: freeClose.toISOString(),
                status: 'pending', is_knockout: form.is_knockout,
                prob_home: Number(form.prob_home),
                prob_draw: Number(form.prob_draw),
                prob_away: Number(form.prob_away),
            });
            rememberLeague(form.league);
            setForm({
                id: '', league: '', home_team: '', away_team: '',
                home_team_logo: '🏠', away_team_logo: '✈️',
                date: '', time: '', is_knockout: false,
                prob_home: '', prob_draw: '', prob_away: '',
            });
            onClose?.();
        } finally { setSending(false); }
    };

    return (
        <div className={s.form}>
            <div className={s.row2}>
                <div className={s.field}>
                    <label className={s.label}>ID Partido<span className={s.req}>*</span></label>
                    <input className={s.input} name="id" placeholder="match-001" value={form.id} onChange={handleChange} />
                    <span className={s.hint}>Sin espacios, usar guiones</span>
                </div>
                <div className={s.field}>
                    <label className={s.label}>Liga</label>
                    <LeagueCombobox name="league" placeholder="Premier League" value={form.league} onChange={handleChange} styles={s} />
                    <span className={s.hint}>Elige de la lista o escribe otra</span>
                </div>
            </div>

            <label className={s.toggle}>
                <input type="checkbox" name="is_knockout" checked={form.is_knockout} onChange={handleChange} className={s.toggleCheck} />
                <span className={s.toggleTrack}><span className={s.toggleThumb} /></span>
                <div className={s.toggleLabel}>
                    <span>⚡ Eliminatoria</span>
                    <span className={s.toggleSub}>+2 pts por clasificado</span>
                </div>
            </label>

            <div className={s.row2}>
                <div className={s.field}>
                    <label className={s.label}>Equipo Local<span className={s.req}>*</span></label>
                    <input className={s.input} name="home_team" placeholder="MUN" value={form.home_team} onChange={handleChange} />
                    <span className={s.hint}>Código 3 letras</span>
                </div>
                <div className={s.field}>
                    <label className={s.label}>Equipo Visitante<span className={s.req}>*</span></label>
                    <input className={s.input} name="away_team" placeholder="LIV" value={form.away_team} onChange={handleChange} />
                    <span className={s.hint}>Código 3 letras</span>
                </div>
            </div>

            {form.home_team && form.away_team && (
                <div className={s.logoPreview}>
                    <div className={s.logoItem}>
                        {form.home_team_logo_url
                            ? <img src={form.home_team_logo_url} alt="" className={s.logoImg} />
                            : <span className={s.logoEmoji}>{form.home_team_logo}</span>}
                        <span>{form.home_team}</span>
                    </div>
                    <span className={s.logoVs}>VS</span>
                    <div className={s.logoItem}>
                        {form.away_team_logo_url
                            ? <img src={form.away_team_logo_url} alt="" className={s.logoImg} />
                            : <span className={s.logoEmoji}>{form.away_team_logo}</span>}
                        <span>{form.away_team}</span>
                    </div>
                </div>
            )}

            <div className={s.sectionSep}>Probabilidades</div>
            <div className={s.row3}>
                {[
                    { name: 'prob_home', label: 'Local' },
                    { name: 'prob_draw', label: 'Empate' },
                    { name: 'prob_away', label: 'Visitante' },
                ].map(({ name, label }) => (
                    <div className={s.field} key={name}>
                        <label className={s.label}>{label}<span className={s.req}>*</span></label>
                        <div className={s.probWrap}>
                            <input className={s.input} type="number" min="0" max="100" name={name} placeholder="0" value={form[name]} onChange={handleChange} />
                            <span className={s.probSuffix}>%</span>
                        </div>
                    </div>
                ))}
            </div>
            <span className={s.hint}>Suma: {probSum} / 100</span>

            <div className={s.sectionSep}>Inicio del partido · hora de Colombia (UTC−5)</div>
            <div className={s.row2}>
                <div className={s.field}>
                    <label className={s.label}>Fecha<span className={s.req}>*</span></label>
                    <input className={s.input} type="date" name="date" value={form.date} onChange={handleChange} />
                </div>
                <div className={s.field}>
                    <label className={s.label}>Hora<span className={s.req}>*</span></label>
                    <input className={s.input} type="time" name="time" value={form.time} onChange={handleChange} />
                </div>
            </div>

            <div className={s.sectionSep}>Cierres automáticos · hora de Colombia (UTC−5)</div>
            <div className={s.row2}>
                <div className={s.field}><label className={s.label}>Gratis · 30 minutos antes</label><output className={s.hint}>{formatClose(freeClose)}</output></div>
                <div className={s.field}><label className={s.label}>Plus · al inicio</label><output className={s.hint}>{formatClose(kickoff)}</output></div>
            </div>

            <button className={s.submitBtn} onClick={submit} disabled={sending || !probReady}>
                {sending ? <span className={s.spinner} /> : <Plus size={14} />}
                <span>{sending ? 'Agregando...' : 'Agregar Partido'}</span>
            </button>
        </div>
    );
}