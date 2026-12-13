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
    and user_id in (select u.id from public.users u where u.auth_id = auth.uid())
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


alter table public.libreta_players
  add column if not exists shirt_number integer check (shirt_number between 1 and 99),
  add column if not exists avatar_style text not null default 'light' check (avatar_style in ('light', 'dark')),
  add column if not exists maradona_avatar boolean not null default false,
  add column if not exists is_captain boolean not null default false,
  add column if not exists is_favorite boolean not null default false;

with players as (
  select id, team_id, row_number() over (partition by team_id order by sort_order, created_at, id) as slot
  from public.libreta_players where shirt_number is null
), slots as (
  select t.id as team_id, n, row_number() over (partition by t.id order by n) as slot
  from public.libreta_teams t cross join generate_series(1, 99) n
  where not exists (
    select 1 from public.libreta_players p where p.team_id = t.id and p.shirt_number = n
  )
)
update public.libreta_players p set shirt_number = s.n
from players q join slots s on s.team_id = q.team_id and s.slot = q.slot
where p.id = q.id;

create unique index if not exists libreta_players_unique_shirt on public.libreta_players(team_id, shirt_number);
create unique index if not exists libreta_players_unique_captain on public.libreta_players(team_id) where is_captain;
create unique index if not exists libreta_players_unique_favorite on public.libreta_players(team_id) where is_favorite;

create or replace function public.libreta_assign_shirt()
returns trigger
language plpgsql
security invoker
set search_path = public
as $$
begin
  if new.shirt_number is null then
    perform 1 from public.libreta_teams where id = new.team_id for update;
    select n into new.shirt_number from generate_series(1, 99) n
    where not exists (
      select 1 from public.libreta_players where team_id = new.team_id and shirt_number = n
    ) order by n limit 1;
    if new.shirt_number is null then
      raise exception 'No quedan dorsales disponibles';
    end if;
  end if;
  return new;
end;
$$;

drop trigger if exists libreta_assign_shirt on public.libreta_players;
create trigger libreta_assign_shirt before insert on public.libreta_players
for each row execute function public.libreta_assign_shirt();

create or replace function public.libreta_save_roster_player(
  p_team_id text, p_player_id text, p_name text, p_position text, p_shirt integer,
  p_avatar text, p_maradona boolean, p_captain boolean, p_favorite boolean
)
returns void
language plpgsql
security invoker
set search_path = public
as $$
declare
  v_team uuid;
  v_player uuid;
begin
  if p_name is null or char_length(btrim(p_name)) not between 1 and 24
    or p_position is null or p_position not in ('Delantero', 'Mediocampista', 'Defensa', 'Portero')
    or p_shirt is null or p_shirt not between 1 and 99
    or p_avatar is null or p_avatar not in ('light', 'dark')
    or p_maradona is null or p_captain is null or p_favorite is null then
    raise exception 'Datos del jugador no válidos';
  end if;

  select id into v_team from public.libreta_teams
  where id::text = p_team_id and user_id in (select u.id from public.users u where u.auth_id = auth.uid()) for update;
  if v_team is null then raise exception 'Equipo no válido'; end if;

  if p_player_id is not null then
    select id into v_player from public.libreta_players
    where team_id = v_team and id::text = p_player_id for update;
    if v_player is null then raise exception 'Jugador no válido'; end if;
  end if;

  if exists (select 1 from public.libreta_players
    where team_id = v_team and shirt_number = p_shirt and id is distinct from v_player) then
    raise exception 'Dorsal en uso';
  end if;

  if p_captain then
    update public.libreta_players set is_captain = false
    where team_id = v_team and is_captain and id is distinct from v_player;
  end if;
  if p_favorite then
    update public.libreta_players set is_favorite = false
    where team_id = v_team and is_favorite and id is distinct from v_player;
  end if;

  if v_player is null then
    insert into public.libreta_players(team_id, name, pos, shirt_number, avatar_style, maradona_avatar, is_captain, is_favorite, sort_order)
    values (v_team, btrim(p_name), p_position, p_shirt, p_avatar, p_maradona, p_captain, p_favorite,
      (select coalesce(max(sort_order), 0) + 1 from public.libreta_players where team_id = v_team));
  else
    update public.libreta_players set name = btrim(p_name), pos = p_position, shirt_number = p_shirt,
      avatar_style = p_avatar, maradona_avatar = p_maradona, is_captain = p_captain, is_favorite = p_favorite
    where id = v_player and team_id = v_team;
    if not found then raise exception 'No se pudo guardar el jugador'; end if;
  end if;
end;
$$;

revoke all on function public.libreta_save_roster_player(text, text, text, text, integer, text, boolean, boolean, boolean) from public, anon;
grant execute on function public.libreta_save_roster_player(text, text, text, text, integer, text, boolean, boolean, boolean) to authenticated;

notify pgrst, 'reload schema';
commit;
