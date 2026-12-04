begin;
alter table public.matches add column kickoff_at timestamptz;

create function public.sync_match_prediction_deadlines() returns trigger
language plpgsql set search_path = '' as $$
begin
    if new.date is null or new.time is null then
        raise exception 'La fecha y hora de inicio son obligatorias';
    end if;
    new.kickoff_at := (left(new.date::text, 10) || ' ' || new.time::text)::timestamp at time zone 'America/Bogota';
    new.deadline := new.kickoff_at - interval '30 minutes';
    return new;
end;
$$;
create trigger sync_match_prediction_deadlines before insert or update of date, time, kickoff_at, deadline
on public.matches for each row execute function public.sync_match_prediction_deadlines();
update public.matches set kickoff_at = (left(date::text, 10) || ' ' || time::text)::timestamp at time zone 'America/Bogota'
where date is not null and time is not null;
do $$ begin
    if exists(select 1 from public.matches where status = 'pending' and kickoff_at is null) then
        raise exception 'Hay partidos pendientes sin inicio válido; corrígelos antes de aplicar la migración';
    end if;
end $$;

grant select(kickoff_at) on public.matches to authenticated;
do $$
declare columns_list text;
begin
    select string_agg(format('%I', attname), ', ' order by attnum) into columns_list
    from pg_attribute where attrelid = 'public.matches'::regclass and attnum > 0 and not attisdropped
    and attname not in ('prob_home', 'prob_draw', 'prob_away');
    execute format('create or replace view public.matches_public with (security_invoker = true) as select %s from public.matches', columns_list);
end $$;
grant select on public.matches_public to authenticated;

create function public.check_match_prediction_window(p_match_id text, p_user_id text) returns void
language plpgsql security definer set search_path = '' as $$
declare
    match_row public.matches%rowtype;
    access_row public.plus_access%rowtype;
    checked_at timestamptz;
    closes_at timestamptz;
begin
    if auth.uid() is null or not exists(
        select 1 from public.users where id::text = p_user_id and auth_id = auth.uid()
    ) then
        raise exception 'No puedes modificar pronósticos de otra cuenta' using errcode = '42501';
    end if;
    select * into match_row from public.matches where id::text = p_match_id for share;
    if not found or match_row.status is distinct from 'pending' or match_row.kickoff_at is null then
        raise exception 'El partido no está disponible para pronósticos' using errcode = '42501';
    end if;
    select * into access_row from public.plus_access where auth_user_id = auth.uid() for share;
    checked_at := clock_timestamp();
    closes_at := case when access_row.expires_at > checked_at and not access_row.revoked
        then match_row.kickoff_at else match_row.kickoff_at - interval '30 minutes' end;
    if checked_at >= closes_at then
        raise exception 'El plazo para pronosticar terminó' using errcode = '42501';
    end if;
end;
$$;
revoke all on function public.check_match_prediction_window(text,text) from public, anon, authenticated;

create function public.guard_match_prediction_window() returns trigger
language plpgsql security definer set search_path = '' as $$
begin
    if current_setting('request.jwt.claim.role', true) = 'service_role'
        or coalesce(nullif(current_setting('request.jwt.claims', true), '')::jsonb->>'role', '') = 'service_role' then
        if tg_op = 'DELETE' then return old; else return new; end if;
    end if;
    if tg_op = 'DELETE' then
        perform public.check_match_prediction_window(old.match_id::text, old.user_id::text);
        return old;
    end if;
    if tg_op = 'UPDATE' and (new.match_id is distinct from old.match_id or new.user_id is distinct from old.user_id) then
        raise exception 'No se puede cambiar la cuenta ni el partido del pronóstico' using errcode = '42501';
    end if;
    perform public.check_match_prediction_window(new.match_id::text, new.user_id::text);
    return new;
end;
$$;
create trigger guard_match_prediction_window before insert or delete or update of home_score, away_score, predicted_advancing_team, match_id, user_id
on public.predictions for each row execute function public.guard_match_prediction_window();

create function public.save_match_prediction(p_match_id text, p_home_score integer, p_away_score integer, p_advancing text default null, p_user_id text default null, p_insert_only boolean default false)
returns setof public.predictions language plpgsql security definer set search_path = '' as $$
declare
    user_row public.users%rowtype;
    match_row public.matches%rowtype;
begin
    select * into user_row from public.users where auth_id = auth.uid();
    if not found or p_user_id is distinct from user_row.id::text then
        raise exception 'La sesión no corresponde a la cuenta del pronóstico' using errcode = '42501';
    end if;
    perform public.check_match_prediction_window(p_match_id, user_row.id::text);
    if p_home_score is null or p_away_score is null or p_home_score < 0 or p_away_score < 0 then
        raise exception 'Marcador inválido' using errcode = '22023';
    end if;
    select * into match_row from public.matches where id::text = p_match_id;
    if p_advancing is not null and (match_row.is_knockout is not true or p_advancing not in ('home', 'away')) then
        raise exception 'Equipo clasificado inválido' using errcode = '22023';
    end if;
    return query insert into public.predictions(match_id, user_id, home_score, away_score, predicted_advancing_team)
    values(match_row.id, user_row.id, p_home_score, p_away_score, p_advancing)
    on conflict(match_id,user_id) do update set home_score = excluded.home_score,
        away_score = excluded.away_score, predicted_advancing_team = excluded.predicted_advancing_team
    where not p_insert_only
    returning *;
    if not found then
        raise exception 'Ya existe un pronóstico para este partido; no se reemplazará con una copia offline' using errcode = '23505';
    end if;
end;
$$;
revoke all on function public.save_match_prediction(text,integer,integer,text,text,boolean) from public, anon;
grant execute on function public.save_match_prediction(text,integer,integer,text,text,boolean) to authenticated;
notify pgrst, 'reload schema';
commit;
