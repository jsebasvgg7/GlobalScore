begin;

set local lock_timeout = '5s';
set local statement_timeout = '30s';

alter policy banners_admin_insert on public.available_banners
with check ((select public.is_admin()));

alter policy banners_admin_update on public.available_banners
using ((select public.is_admin()))
with check ((select public.is_admin()));

alter policy banners_admin_delete on public.available_banners
using ((select public.is_admin()));

alter policy "Admin update moments" on public.historical_event_moments
using ((select public.is_admin()))
with check ((select public.is_admin()));

alter policy "Admin delete moments" on public.historical_event_moments
using ((select public.is_admin()));

alter policy "Admin update protagonists" on public.historical_event_protagonists
using ((select public.is_admin()))
with check ((select public.is_admin()));

alter policy "Admin delete protagonists" on public.historical_event_protagonists
using ((select public.is_admin()));

commit;
