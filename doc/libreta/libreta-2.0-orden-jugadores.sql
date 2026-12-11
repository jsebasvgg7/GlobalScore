begin;

alter table public.libreta_teams
  add column if not exists player_order_mode text not null default 'manual'
  constraint libreta_teams_player_order_mode_check check (player_order_mode in ('manual', 'goals'));

create or replace function public.libreta_reorder_players(p_team_id text, p_ids text[])
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_team uuid;
  v_updated integer;
begin
  select id into v_team
  from public.libreta_teams
  where id::text = p_team_id
    and user_id = public.libreta_current_user_id()
  for update;

  if v_team is null then
    raise exception 'Equipo no válido';
  end if;

  perform 1 from public.libreta_players where team_id = v_team for update;

  if p_ids is null
    or cardinality(p_ids) <> (select count(*) from public.libreta_players where team_id = v_team)
    or cardinality(p_ids) <> (select count(distinct player_id) from unnest(p_ids) as supplied(player_id))
    or exists (
      select 1 from unnest(p_ids) as supplied(player_id)
      where player_id is null or not exists (
        select 1 from public.libreta_players where team_id = v_team and id::text = supplied.player_id
      )
    ) then
    raise exception 'La plantilla cambió. Actualiza e inténtalo de nuevo';
  end if;

  update public.libreta_players p
  set sort_order = supplied.position
  from unnest(p_ids) with ordinality as supplied(player_id, position)
  where p.team_id = v_team and p.id::text = supplied.player_id;

  get diagnostics v_updated = row_count;
  if v_updated <> cardinality(p_ids) then
    raise exception 'No se pudo guardar el orden completo';
  end if;

  update public.libreta_teams set player_order_mode = 'manual' where id = v_team;
  get diagnostics v_updated = row_count;
  if v_updated <> 1 then
    raise exception 'No se pudo guardar el modo de orden';
  end if;
end;
$$;

revoke all on function public.libreta_reorder_players(text, text[]) from public, anon;
grant execute on function public.libreta_reorder_players(text, text[]) to authenticated;

notify pgrst, 'reload schema';

commit;
