import { supabase } from '@/shared/services/supabase/client';

export async function boldRequest(body) {
  const { data, error } = await supabase.functions.invoke('bold-checkout', { body });
  if (error) {
    let message = 'No pudimos conectar con los pagos. Inténtalo de nuevo.';
    try { message = (await error.context.json()).error || message; } catch { message = 'Los pagos no están disponibles. Inténtalo más tarde.'; }
    throw new Error(message);
  }
  return data;
}

export async function startBoldCheckout(plan) {
  const { data: { user }, error } = await supabase.auth.getUser();
  if (error || !user) throw new Error('Inicia sesión para comprar Plus.');
  const data = await boldRequest({ action: 'create', plan });
  const { data: { session } } = await supabase.auth.getSession();
  if (session?.user?.id !== user.id) throw new Error('Tu sesión cambió. Vuelve a iniciar el pago.');
  const url = new URL(data.checkout_url);
  if (url.origin !== 'https://checkout.bold.co' || !/^\/(?:payment\/)?LNK_[A-Za-z0-9_-]+$/.test(url.pathname) || url.search || url.hash || url.username || url.password) throw new Error('El enlace de pago no es válido.');
  window.location.assign(url.toString());
}
