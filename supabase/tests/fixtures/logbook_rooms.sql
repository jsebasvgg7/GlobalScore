create role authenticated;
create role anon;
create schema auth;
create function auth.uid() returns uuid language sql stable as $$ select nullif(current_setting('request.auth_id', true), '')::uuid $$;
create table public.users(id uuid primary key, auth_id uuid not null, name text not null);
CREATE TABLE public.libreta_teams (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    user_id uuid NOT NULL,
    name text DEFAULT 'Mi equipo'::text NOT NULL,
    game text DEFAULT 'FIFA'::text NOT NULL,
    formation text DEFAULT '4-3-3'::text NOT NULL,
    gan integer DEFAULT 0 NOT NULL,
    emp integer DEFAULT 0 NOT NULL,
    per integer DEFAULT 0 NOT NULL,
    gc integer DEFAULT 0 NOT NULL,
    rival integer DEFAULT 0 NOT NULL,
    archived integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT libreta_teams_counters_check CHECK (((gan >= 0) AND (emp >= 0) AND (per >= 0) AND (gc >= 0) AND (rival >= 0) AND (archived >= 0))),
    CONSTRAINT libreta_teams_formation_check CHECK ((formation = ANY (ARRAY['4-3-3'::text, '4-4-2'::text, '4-2-3-1'::text, '3-5-2'::text, '5-3-2'::text, '4-1-4-1'::text, '3-4-3'::text, '4-5-1'::text]))),
    CONSTRAINT libreta_teams_game_check CHECK ((game = ANY (ARRAY['FIFA'::text, 'EA FC'::text, 'PES'::text, 'eFootball'::text, 'Otro'::text]))),
    CONSTRAINT libreta_teams_name_check CHECK (((char_length(btrim(name)) >= 1) AND (char_length(btrim(name)) <= 30)))
);
CREATE TABLE public.libreta_players (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    team_id uuid NOT NULL,
    name text NOT NULL,
    pos text DEFAULT 'Delantero'::text NOT NULL,
    g integer DEFAULT 0 NOT NULL,
    a integer DEFAULT 0 NOT NULL,
    mvp integer DEFAULT 0 NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    sort_order integer DEFAULT 0 NOT NULL,
    CONSTRAINT libreta_players_counters_check CHECK (((g >= 0) AND (a >= 0) AND (mvp >= 0))),
    CONSTRAINT libreta_players_name_check CHECK (((char_length(btrim(name)) >= 1) AND (char_length(btrim(name)) <= 24))),
    CONSTRAINT libreta_players_pos_check CHECK ((pos = ANY (ARRAY['Portero'::text, 'Defensa'::text, 'Mediocampista'::text, 'Delantero'::text])))
);
CREATE TABLE public.libreta_rooms (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    code text NOT NULL,
    from_zero boolean DEFAULT false NOT NULL,
    status text DEFAULT 'waiting'::text NOT NULL,
    created_by uuid NOT NULL,
    winner_user_id uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    started_at timestamp with time zone,
    finished_at timestamp with time zone,
    final_snapshot jsonb,
    final_points jsonb,
    CONSTRAINT libreta_rooms_status_check CHECK ((status = ANY (ARRAY['waiting'::text, 'active'::text, 'finished'::text, 'cancelled'::text])))
);
CREATE TABLE public.libreta_room_members (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    room_id uuid NOT NULL,
    user_id uuid NOT NULL,
    team_id uuid,
    joined_at timestamp with time zone DEFAULT now() NOT NULL,
    pinned boolean DEFAULT false NOT NULL
);
alter table public.libreta_players add column shirt_number integer;
CREATE FUNCTION public.libreta_current_user_id() RETURNS uuid
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public'
    AS $$
  select id from public.users where auth_id = auth.uid() limit 1
$$;
CREATE FUNCTION public.libreta_is_room_member(p_room_id uuid) RETURNS boolean
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public'
    AS $$
  select exists (
    select 1
    from public.libreta_room_members m
    join public.users u on u.id = m.user_id
    where m.room_id = p_room_id
      and u.auth_id = auth.uid()
  )
$$;
CREATE FUNCTION public.libreta_team_metrics(p_team json) RETURNS jsonb
    LANGUAGE plpgsql IMMUTABLE
    SET search_path TO 'public'
    AS $$
declare
  v_wins integer := coalesce((p_team->>'gan')::integer, 0);
  v_draws integer := coalesce((p_team->>'emp')::integer, 0);
  v_losses integer := coalesce((p_team->>'per')::integer, 0);
  v_against integer := coalesce((p_team->>'gc')::integer, 0);
  v_own integer := coalesce((p_team->>'rival')::integer, 0);
  v_archived integer := coalesce((p_team->>'archived')::integer, 0);
  v_played integer;
  v_goals integer;
  v_scorer integer;
  v_assister integer;
  v_mvp integer;
  v_goals_for integer;
begin
  select
    coalesce(sum((x->>'g')::integer), 0),
    coalesce(max((x->>'g')::integer), 0),
    coalesce(max((x->>'a')::integer), 0),
    coalesce(max((x->>'mvp')::integer), 0)
  into v_goals, v_scorer, v_assister, v_mvp
  from json_array_elements(coalesce(p_team->'libreta_players', '[]'::json)) x;

  v_played := v_wins + v_draws + v_losses;
  v_goals_for := v_goals + v_own + v_archived;

  return jsonb_build_object(
    'wins', v_wins,
    'losses', v_losses,
    'win_rate', case when v_played > 0 then round(v_wins::numeric * 100 / v_played) else 0 end,
    'goals_for', v_goals_for,
    'goals_against', v_against,
    'goal_diff', v_goals_for - v_against,
    'scorer', v_scorer,
    'assister', v_assister,
    'mvp', v_mvp
  );
end;
$$;
CREATE FUNCTION public.libreta_compare_points(p_a json, p_b json) RETURNS jsonb
    LANGUAGE plpgsql IMMUTABLE
    SET search_path TO 'public'
    AS $$
declare
  v_a jsonb := public.libreta_team_metrics(p_a);
  v_b jsonb := public.libreta_team_metrics(p_b);
  v_key text;
  v_points_a integer := 0;
  v_points_b integer := 0;
begin
  foreach v_key in array array['wins', 'win_rate', 'goals_for', 'goal_diff', 'scorer', 'assister', 'mvp'] loop
    if (v_a->>v_key)::integer > (v_b->>v_key)::integer then
      v_points_a := v_points_a + 1;
    elsif (v_a->>v_key)::integer < (v_b->>v_key)::integer then
      v_points_b := v_points_b + 1;
    end if;
  end loop;

  foreach v_key in array array['losses', 'goals_against'] loop
    if (v_a->>v_key)::integer < (v_b->>v_key)::integer then
      v_points_a := v_points_a + 1;
    elsif (v_a->>v_key)::integer > (v_b->>v_key)::integer then
      v_points_b := v_points_b + 1;
    end if;
  end loop;

  return jsonb_build_object('a', v_points_a, 'b', v_points_b);
end;
$$;
CREATE FUNCTION public.libreta_room_members_json(p_room_id uuid) RETURNS json
    LANGUAGE sql STABLE SECURITY DEFINER
    SET search_path TO 'public'
    AS $$
  select coalesce((
    select json_agg(
      json_build_object(
        'user_id', m.user_id,
        'user_name', u.name,
        'team', case when t.id is null then null else json_build_object(
          'id', t.id,
          'user_id', t.user_id,
          'name', t.name,
          'game', t.game,
          'formation', t.formation,
          'gan', t.gan,
          'emp', t.emp,
          'per', t.per,
          'gc', t.gc,
          'rival', t.rival,
          'archived', t.archived,
          'created_at', t.created_at,
          'libreta_players', coalesce((
            select json_agg(
              json_build_object(
                'id', p.id,
                'team_id', p.team_id,
                'name', p.name,
                'pos', p.pos,
                'g', p.g,
                'a', p.a,
                'mvp', p.mvp,
                'created_at', p.created_at
              )
              order by p.created_at
            )
            from public.libreta_players p
            where p.team_id = t.id
          ), '[]'::json)
        ) end
      )
      order by m.joined_at
    )
    from public.libreta_room_members m
    join public.users u on u.id = m.user_id
    left join public.libreta_teams t on t.id = m.team_id
    where m.room_id = p_room_id
  ), '[]'::json)
$$;
CREATE FUNCTION public.libreta_room_list() RETURNS json
    LANGUAGE plpgsql STABLE SECURITY DEFINER
    SET search_path TO 'public'
    AS $$
declare
  v_user uuid;
begin
  v_user := public.libreta_current_user_id();
  if v_user is null then
    raise exception 'Usuario no encontrado';
  end if;

  return coalesce((
    select json_agg(row_to_json(q) order by q.created_at desc)
    from (
      select
        r.id,
        r.code,
        r.from_zero,
        r.status,
        r.created_at,
        r.winner_user_id,
        mt.name as my_team_name,
        ou.name as rival_name,
        (r.final_points->>(v_user::text))::integer as my_points,
        (r.final_points->>(om.user_id::text))::integer as rival_points,
        me.pinned as pinned
      from public.libreta_rooms r
      join public.libreta_room_members me on me.room_id = r.id and me.user_id = v_user
      left join public.libreta_teams mt on mt.id = me.team_id
      left join public.libreta_room_members om on om.room_id = r.id and om.user_id <> v_user
      left join public.users ou on ou.id = om.user_id
    ) q
  ), '[]'::json);
end;
$$;
alter table public.libreta_rooms enable row level security;
alter table public.libreta_room_members enable row level security;
create policy member_read on public.libreta_rooms for select to authenticated using (public.libreta_is_room_member(id));
create policy member_read on public.libreta_room_members for select to authenticated using (public.libreta_is_room_member(room_id));
grant select on public.libreta_rooms, public.libreta_room_members to authenticated;
