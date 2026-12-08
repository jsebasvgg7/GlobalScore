export async function verifyAdminAccess(client, authId) {
  if (!authId) return false;
  try {
    const { data, error } = await client.auth.getUser();
    if (error || data?.user?.id !== authId) return false;
    const result = await client.from('users').select('is_admin').eq('auth_id', authId).maybeSingle();
    return !result.error && result.data?.is_admin === true;
  } catch {
    return false;
  }
}
