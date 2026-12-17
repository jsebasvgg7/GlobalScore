begin;

alter table public.libreta_rooms add column if not exists ballon_dor jsonb not null
  default '{"candidates":{},"votes":{},"revision":0,"winner":null}'::jsonb;

create or replace function public.libreta_ballot_nominate(p_room_id uuid, p_player_id uuid, p_selected boolean)
returns void language plpgsql security definer set search_path = public as $$
declare
  v_room public.libreta_rooms%rowtype;
  v_user uuid := public.libreta_current_user_id();
  v_team uuid;
  v_candidates jsonb;
  v_player jsonb;
  v_ballot jsonb;
begin
  if not public.libreta_is_room_member(p_room_id) then raise exception 'Sin acceso a la sala'; end if;
  select * into v_room from public.libreta_rooms where id = p_room_id for update;
  if v_room.status not in ('waiting', 'active') then raise exception 'La sala ya terminó'; end if;
  if v_room.ballon_dor->'winner' <> 'null'::jsonb then raise exception 'El Balón de Oro ya fue coronado'; end if;
  if p_selected is null then raise exception 'Selección no válida'; end if;
  select team_id into v_team from public.libreta_room_members where room_id = p_room_id and user_id = v_user;
  v_candidates := coalesce(v_room.ballon_dor->'candidates'->v_user::text, '[]'::jsonb);
  if p_selected then
    if exists (select 1 from jsonb_array_elements(v_candidates) c where c->>'id' = p_player_id::text) then return; end if;
    if jsonb_array_length(v_candidates) >= 5 then raise exception 'Ya tienes cinco candidatos'; end if;
    select to_jsonb(p) || jsonb_build_object('user_id', v_user) into v_player
      from public.libreta_players p where p.id = p_player_id and p.team_id = v_team;
    if v_player is null then raise exception 'Jugador no válido'; end if;
    v_candidates := v_candidates || jsonb_build_array(v_player);
  else
    if not exists (select 1 from jsonb_array_elements(v_candidates) c where c->>'id' = p_player_id::text) then return; end if;
    select coalesce(jsonb_agg(c order by n), '[]'::jsonb) into v_candidates
      from jsonb_array_elements(v_candidates) with ordinality as entry(c, n) where c->>'id' <> p_player_id::text;
  end if;
  v_ballot := jsonb_set(v_room.ballon_dor, array['candidates', v_user::text], v_candidates);
  v_ballot := jsonb_set(v_ballot, '{votes}', '{}'::jsonb);
  v_ballot := jsonb_set(v_ballot, '{revision}', to_jsonb((v_ballot->>'revision')::integer + 1));
  update public.libreta_rooms set ballon_dor = v_ballot where id = p_room_id;
end;
$$;

create or replace function public.libreta_ballot_vote(p_room_id uuid, p_player_id uuid, p_revision integer)
returns void language plpgsql security definer set search_path = public as $$
declare
  v_room public.libreta_rooms%rowtype;
  v_user uuid := public.libreta_current_user_id();
  v_ballot jsonb;
  v_player jsonb;
begin
  if not public.libreta_is_room_member(p_room_id) then raise exception 'Sin acceso a la sala'; end if;
  select * into v_room from public.libreta_rooms where id = p_room_id for update;
  if v_room.status <> 'active' then raise exception 'La sala no está en juego'; end if;
  v_ballot := v_room.ballon_dor;
  if v_ballot->'winner' <> 'null'::jsonb then raise exception 'El Balón de Oro ya fue coronado'; end if;
  if p_revision is distinct from (v_ballot->>'revision')::integer then raise exception 'Los candidatos cambiaron. Actualiza la sala'; end if;
  if (select count(*) from public.libreta_room_members where room_id = p_room_id) <> 2
    or exists (select 1 from public.libreta_room_members m where m.room_id = p_room_id
      and jsonb_array_length(coalesce(v_ballot->'candidates'->m.user_id::text, '[]'::jsonb)) <> 5)
    then raise exception 'Ambos deben elegir cinco candidatos'; end if;
  select c into v_player from jsonb_each(v_ballot->'candidates') owner,
    lateral jsonb_array_elements(owner.value) c where c->>'id' = p_player_id::text;
  if v_player is null then raise exception 'Jugador no válido'; end if;
  v_ballot := jsonb_set(v_ballot, array['votes', v_user::text], to_jsonb(p_player_id::text));
  if not exists (select 1 from public.libreta_room_members m where m.room_id = p_room_id
    and (v_ballot->'votes'->>m.user_id::text) is distinct from p_player_id::text) then
    v_ballot := jsonb_set(v_ballot, '{winner}', v_player || jsonb_build_object('crowned_at', now()));
  end if;
  update public.libreta_rooms set ballon_dor = v_ballot where id = p_room_id;
end;
$$;

create or replace function public.libreta_ballot_player_deleted()
returns trigger language plpgsql security definer set search_path = public as $$
declare
  v_room public.libreta_rooms%rowtype;
  v_user text;
  v_candidates jsonb;
  v_ballot jsonb;
begin
  for v_room in select r.* from public.libreta_rooms r
    where r.status in ('waiting', 'active') and r.ballon_dor->'winner' = 'null'::jsonb
      and exists (select 1 from jsonb_each(r.ballon_dor->'candidates') owner,
        lateral jsonb_array_elements(owner.value) c where c->>'id' = old.id::text)
    order by r.id for update
  loop
    v_ballot := v_room.ballon_dor;
    for v_user in select key from jsonb_each(v_ballot->'candidates') loop
      select coalesce(jsonb_agg(c order by n), '[]'::jsonb) into v_candidates
        from jsonb_array_elements(v_ballot->'candidates'->v_user) with ordinality as entry(c, n)
        where c->>'id' <> old.id::text;
      v_ballot := jsonb_set(v_ballot, array['candidates', v_user], v_candidates);
    end loop;
    v_ballot := jsonb_set(v_ballot, '{votes}', '{}'::jsonb);
    v_ballot := jsonb_set(v_ballot, '{revision}', to_jsonb((v_ballot->>'revision')::integer + 1));
    update public.libreta_rooms set ballon_dor = v_ballot where id = v_room.id;
  end loop;
  return old;
end;
$$;

revoke all on function public.libreta_ballot_player_deleted() from public, anon, authenticated;
drop trigger if exists libreta_ballot_player_deleted on public.libreta_players;
create trigger libreta_ballot_player_deleted after delete on public.libreta_players
  for each row execute function public.libreta_ballot_player_deleted();

create or replace function public.libreta_room_get(p_room_id uuid) RETURNS json
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public'
    AS $$
declare
  v_room public.libreta_rooms%rowtype;
  v_members json;
  v_pinned boolean;
begin
  if not public.libreta_is_room_member(p_room_id) then
    raise exception 'Sin acceso a la sala';
  end if;

  select * into v_room from public.libreta_rooms where id = p_room_id;

  select m.pinned into v_pinned
  from public.libreta_room_members m
  where m.room_id = p_room_id
    and m.user_id = public.libreta_current_user_id();

  if v_room.status = 'finished' and v_room.final_snapshot is not null then
    v_members := v_room.final_snapshot::json;
  else
    v_members := public.libreta_room_members_json(p_room_id);
  end if;

  return json_build_object(
    'id', v_room.id,
    'code', v_room.code,
    'from_zero', v_room.from_zero,
    'status', v_room.status,
    'created_by', v_room.created_by,
    'winner_user_id', v_room.winner_user_id,
    'created_at', v_room.created_at,
    'started_at', v_room.started_at,
    'finished_at', v_room.finished_at,
    'final_points', v_room.final_points,
    'my_pinned', coalesce(v_pinned, false),
    'ballon_dor', v_room.ballon_dor,
    'members', v_members
  );
end;
$$;

create or replace function public.libreta_room_finish(p_room_id uuid) RETURNS json
    LANGUAGE plpgsql SECURITY DEFINER
    SET search_path TO 'public'
    AS $$
declare
  v_room public.libreta_rooms%rowtype;
  v_members json;
  v_points jsonb;
  v_user_a uuid;
  v_user_b uuid;
  v_winner uuid;
begin
  if not public.libreta_is_room_member(p_room_id) then
    raise exception 'Sin acceso a la sala';
  end if;

  select * into v_room
  from public.libreta_rooms
  where id = p_room_id
  for update;

  if v_room.status <> 'active' then
    raise exception 'La sala no está en juego';
  end if;

  v_members := public.libreta_room_members_json(p_room_id);

  if json_array_length(v_members) <> 2
     or json_typeof(v_members->0->'team') = 'null'
     or json_typeof(v_members->1->'team') = 'null' then
    raise exception 'Faltan equipos en la sala';
  end if;

  v_points := public.libreta_compare_points(v_members->0->'team', v_members->1->'team');
  v_user_a := (v_members->0->>'user_id')::uuid;
  v_user_b := (v_members->1->>'user_id')::uuid;

  if v_room.ballon_dor->'winner'->>'user_id' = v_user_a::text then
    v_points := jsonb_set(v_points, '{a}', to_jsonb((v_points->>'a')::integer + 1));
  elsif v_room.ballon_dor->'winner'->>'user_id' = v_user_b::text then
    v_points := jsonb_set(v_points, '{b}', to_jsonb((v_points->>'b')::integer + 1));
  end if;

  v_winner := case
    when (v_points->>'a')::integer > (v_points->>'b')::integer then v_user_a
    when (v_points->>'b')::integer > (v_points->>'a')::integer then v_user_b
    else null
  end;

  update public.libreta_rooms
  set status = 'finished',
      finished_at = now(),
      winner_user_id = v_winner,
      final_snapshot = v_members::jsonb,
      final_points = jsonb_build_object(
        v_user_a::text, (v_points->>'a')::integer,
        v_user_b::text, (v_points->>'b')::integer
      )
  where id = p_room_id;

  return json_build_object(
    'winner_user_id', v_winner,
    'points', json_build_object(
      v_user_a::text, (v_points->>'a')::integer,
      v_user_b::text, (v_points->>'b')::integer
    )
  );
end;
$$;

create or replace function public.libreta_ballot_for_team(p_team_id uuid)
returns json language plpgsql stable security definer set search_path = public as $$
declare v_room uuid;
begin
  select m.room_id into v_room from public.libreta_room_members m
    join public.libreta_rooms r on r.id = m.room_id
    where m.team_id = p_team_id and m.user_id = public.libreta_current_user_id()
      and r.status in ('waiting', 'active') order by r.created_at desc limit 1;
  if v_room is null then return null; end if;
  return public.libreta_room_get(v_room);
end;
$$;

revoke all on function public.libreta_ballot_nominate(uuid, uuid, boolean) from public, anon;
revoke all on function public.libreta_ballot_vote(uuid, uuid, integer) from public, anon;
revoke all on function public.libreta_ballot_for_team(uuid) from public, anon;
grant execute on function public.libreta_ballot_nominate(uuid, uuid, boolean) to authenticated;
grant execute on function public.libreta_ballot_vote(uuid, uuid, integer) to authenticated;
grant execute on function public.libreta_ballot_for_team(uuid) to authenticated;

commit;
