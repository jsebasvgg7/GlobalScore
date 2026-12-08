begin;

set local lock_timeout = '5s';
set local statement_timeout = '30s';

alter policy "Admin insert moments" on public.historical_event_moments
with check ((select public.is_admin()));

alter policy "Admin insert protagonists" on public.historical_event_protagonists
with check ((select public.is_admin()));

commit;
