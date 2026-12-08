import { paths } from '@/shared/routing/paths';
import React, { useEffect, useId, useState, useSyncExternalStore } from 'react';
import { Link } from 'react-router-dom';
import { supabase } from '@/shared/services/supabase/client';
import { useProbabilityAccess } from '@/shared/hooks/useProbabilityPreference';
import './PlusProfileStyle.css';

export const PLUS_COLORS = [
 ['violet','Violeta','#6545ce','#bba6ff'],['blue','Azul','#1763bd','#81bfff'],
 ['rose','Rosa','#b32b71','#ff9dce'],['gold','Dorado','#886300','#f4d16c'],
 ['green','Verde','#14734c','#75e5af'],['coral','Coral','#b3452d','#ffad94'],
];
const defaults = { halo_color:'violet', name_color:'violet', halo_enabled:true, name_enabled:true };
let snapshot = {};
const listeners = new Set();
const ids = new Map();
let scheduled;
let timer;
let generation = 0;
const emit = () => listeners.forEach(fn=>fn());
const subscribe = fn => { listeners.add(fn); return ()=>listeners.delete(fn); };
const getSnapshot = () => snapshot;
async function refreshStyles() {
 const epoch=generation;
 const wanted=[...ids.keys()];
 for(let i=0;i<wanted.length;i+=100) {
  const batch=wanted.slice(i,i+100);
  try {
   const {data,error}=await supabase.rpc('get_plus_profile_styles',{p_user_ids:batch});
   if(epoch!==generation) return;
   const next={...snapshot}; batch.forEach(id=>delete next[id]);
   if(!error) (data||[]).forEach(style=>{ if(ids.has(style.user_id)) next[style.user_id]=style; });
   snapshot=next; emit();
  } catch { if(epoch===generation) { const next={...snapshot};batch.forEach(id=>delete next[id]);snapshot=next;emit(); } }
 }
}
function schedule() { clearTimeout(scheduled); scheduled=setTimeout(refreshStyles,30); }
const onFocus=()=>schedule();
export function clearPlusProfileStyles() { generation++;snapshot={};emit();schedule(); }
if(typeof window!=='undefined') window.addEventListener('globalscore:identity-session',clearPlusProfileStyles);
export function usePlusProfileStyle(userId) {
 const all=useSyncExternalStore(subscribe,getSnapshot,getSnapshot);
 useEffect(()=>{
  if(!userId) return;
  ids.set(userId,(ids.get(userId)||0)+1); schedule();
  if(!timer) { timer=setInterval(refreshStyles,60000);window.addEventListener('focus',onFocus); }
  return ()=>{
   const count=(ids.get(userId)||1)-1;
   if(count) ids.set(userId,count);else ids.delete(userId);
   if(!ids.size) {clearInterval(timer);timer=null;clearTimeout(scheduled);window.removeEventListener('focus',onFocus);generation++;snapshot={};}
  };
 },[userId]);
 return all[userId]||null;
}
function vars(style,key) {
 const color=PLUS_COLORS.find(c=>c[0]===style?.[key]);
 return color?{'--plus-identity-light':color[2],'--plus-identity-dark':color[3]}:{};
}
export function PlusName({userId,children,style:preview}) {
 const saved=usePlusProfileStyle(userId);
 const style=preview===undefined?saved:preview;
 return <span className={style?.name_enabled?'plus-identity-name':''} style={{...vars(style,'name_color'),...(style?.name_enabled?{color:'var(--identity-color)'}:{})}}>{children}</span>;
}
export function PlusAvatar({userId,children,style:preview}) {
 const saved=usePlusProfileStyle(userId);
 const style=preview===undefined?saved:preview;
 return <span data-halo={style?.halo_enabled?style.halo_color:undefined} className={style?.halo_enabled?'plus-identity-avatar':'plus-identity-plain'} style={vars(style,'halo_color')}>{children}</span>;
}
export function PlusProfileCustomizer({userId,name,avatar}) {
 const {active,loaded}=useProbabilityAccess();
 const groupId=useId();
 const [draft,setDraft]=useState(defaults);
 const [ready,setReady]=useState(false);
 const [saving,setSaving]=useState(false);
 const [message,setMessage]=useState('');
 const [failed,setFailed]=useState(false);
 const [revision,setRevision]=useState(0);
 useEffect(()=>{
  let alive=true;setReady(false);setFailed(false);setMessage('');
  supabase.rpc('get_my_plus_profile_style').then(({data,error})=>{
   if(!alive)return;
   if(error){setFailed(true);setMessage('No se pudo cargar el estilo.');}
   else {setDraft(data?.[0]||defaults);setReady(true);}
  }).catch(()=>{if(alive){setFailed(true);setMessage('No se pudo cargar el estilo.');}});
  return ()=>{alive=false;};
 },[userId,revision]);
 const save=async()=>{
  setSaving(true);setMessage('');
  try {
   const {error}=await supabase.rpc('set_my_plus_profile_style',{
    p_halo_color:draft.halo_color,p_name_color:draft.name_color,p_halo_enabled:draft.halo_enabled,p_name_enabled:draft.name_enabled,
   });
   if(error)throw error;
   clearPlusProfileStyles();setMessage('Estilo Plus guardado.');
  }catch{setMessage('No se pudo guardar. Comprueba tu acceso Plus e inténtalo de nuevo.');}
  finally{setSaving(false);}
 };
 const disabled=!active||!ready||saving;
 const preview=active&&ready?draft:null;
 return <section className="plus-customizer" aria-label="Personalización Plus">
  <h3>Tu estilo <span>PLUS</span></h3>
  <p>Elige el color de tu aureola y el brillo de tu nombre.</p>
  <div className="plus-custom-preview">
   <PlusAvatar style={preview}><span className="plus-custom-photo">{avatar?<img src={avatar} alt=""/>:(name||'U').slice(0,2).toUpperCase()}</span></PlusAvatar>
   <strong><PlusName style={preview}>{name||'Tu nombre'}</PlusName></strong>
  </div>
  {!loaded?<p>Verificando acceso Plus…</p>:!active?<p>Personaliza tu perfil con <Link to={paths.plus}>GlobalScore Plus</Link>.</p>:null}
  {[['halo','Aureola del perfil'],['name','Brillo del nombre']].map(([key,label])=><fieldset key={key} disabled={disabled}>
   <legend>{label}</legend>
   <label className="plus-custom-switch"><input type="checkbox" checked={draft[`${key}_enabled`]} onChange={e=>setDraft({...draft,[`${key}_enabled`]:e.target.checked})}/>Activar {key==='halo'?'aureola':'brillo'}</label>
   <div className="plus-custom-colors">{PLUS_COLORS.map(([id,title,light,dark])=><label key={id} title={title}>
    <input type="radio" name={`plus-${key}-${groupId}`} value={id} checked={draft[`${key}_color`]===id} onChange={()=>setDraft({...draft,[`${key}_color`]:id})}/>
    <span style={{'--swatch':light,'--swatch-dark':dark}}/><small>{title}</small>
   </label>)}</div>
  </fieldset>)}
  <p role="status">{message}</p>
  {failed&&<button type="button" onClick={()=>setRevision(x=>x+1)}>Reintentar</button>}
  <button type="button" disabled={disabled} onClick={save}>{saving?'Guardando…':'Guardar estilo Plus'}</button>
 </section>;
}
