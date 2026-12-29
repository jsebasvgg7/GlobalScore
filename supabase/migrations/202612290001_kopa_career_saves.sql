begin;
create table if not exists public.game_career_saves (
    owner_id uuid primary key references auth.users(id) on delete cascade,
    revision bigint not null check (revision > 0),
    payload jsonb not null check (jsonb_typeof(payload) = 'object' and octet_length(payload::text) <= 8500000),
    updated_at timestamptz not null default now()
);
alter table public.game_career_saves enable row level security;
revoke all on public.game_career_saves from public, anon, authenticated;
grant select on public.game_career_saves to authenticated;
drop policy if exists game_careers_read_own on public.game_career_saves;
create policy game_careers_read_own on public.game_career_saves for select to authenticated
using (owner_id = (select auth.uid()));

create or replace function public.save_game_careers(expected_revision bigint, snapshot jsonb)
returns jsonb language plpgsql security definer set search_path = '' as $$
declare
    account_id uuid := auth.uid();
    new_revision bigint;
begin
    if account_id is null then raise exception 'Authentication required' using errcode = '42501'; end if;
    if expected_revision is null or expected_revision < 0 or expected_revision >= 9223372036854775807 then
        raise exception 'Invalid revision' using errcode = '22023';
    end if;
    if snapshot is null or jsonb_typeof(snapshot) is distinct from 'object'
       or coalesce(snapshot->>'schema', '') not in ('1', '2', '3') or coalesce(snapshot->>'engine', '') not in ('2', '3', '4', '5', '6')
       or (snapshot->>'schema' in ('2', '3') and jsonb_typeof(snapshot->'markets') is distinct from 'object')
       or jsonb_typeof(snapshot->'seasons') is distinct from 'array'
       or not (snapshot ? 'selected')
       or jsonb_typeof(snapshot->'selected') not in ('null', 'string')
       or octet_length(snapshot::text) > 8500000 then
        raise exception 'Invalid career snapshot' using errcode = '22023';
    end if;
    if expected_revision = 0 then
        insert into public.game_career_saves(owner_id, revision, payload)
        values (account_id, 1, snapshot)
        on conflict (owner_id) do nothing
        returning revision into new_revision;
    else
        update public.game_career_saves
        set revision = revision + 1, payload = snapshot, updated_at = now()
        where owner_id = account_id and revision = expected_revision
          and payload->>'schema' <= snapshot->>'schema'
        returning revision into new_revision;
    end if;
    if new_revision is null then return jsonb_build_object('status', 'conflict'); end if;
    return jsonb_build_object('status', 'saved', 'revision', new_revision);
end;
$$;
revoke all on function public.save_game_careers(bigint, jsonb) from public, anon;
grant execute on function public.save_game_careers(bigint, jsonb) to authenticated;
create or replace function public.save_hosted_game_careers(
    expected_owner uuid, expected_revision bigint, snapshot jsonb
)
returns jsonb language plpgsql security invoker set search_path = '' as $$
begin
    if auth.uid() is null or expected_owner is distinct from auth.uid() then
        raise exception 'Career owner does not match the session' using errcode = '42501';
    end if;
    return public.save_game_careers(expected_revision, snapshot);
end;
$$;
revoke all on function public.save_hosted_game_careers(uuid, bigint, jsonb) from public, anon;
grant execute on function public.save_hosted_game_careers(uuid, bigint, jsonb) to authenticated;
notify pgrst, 'reload schema';
commit;
