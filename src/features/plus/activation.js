export const isFulfilledPurchase = payment => payment?.status === 'APPROVED'
  && payment.environment === 'prod' && Boolean(payment.fulfilled_at) && Boolean(payment.reference);

export async function claimPlusWelcome({ payment, owner, refresh, currentOwner, storage, alive }) {
  if (!isFulfilledPurchase(payment) || !await refresh() || !alive()) return false;
  if (await currentOwner() !== owner || !alive()) return false;
  const key = `globalscore.plus.welcomed.${owner}`;
  let references;
  try { references = JSON.parse(storage.getItem(key) || '[]'); } catch { references = []; }
  if (!Array.isArray(references)) references = [];
  if (references.includes(payment.reference)) return false;
  try { storage.setItem(key, JSON.stringify([...references, payment.reference])); } catch { return false; }
  return true;
}

export function plusPurchaseAccessLabel({ active, loaded, error }) {
  if (active) return 'Plus activo';
  if (error) return 'Acceso sin verificar';
  if (!loaded) return 'Verificando Plus…';
  return null;
}
