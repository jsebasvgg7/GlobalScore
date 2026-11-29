-- Additive mobile preparation. Does NOT remove legacy matches column access.
-- Before a paid launch, close direct API access to prob_home/prob_draw/prob_away
-- after adapting all consumers (including the web and admin).
begin;

create table public.plus_access (
    auth_user_id uuid primary key references auth.users(id) on delete cascade,
    expires_at timestamptz not null,
    revoked boolean not null default false
);
alter table public.plus_access enable row level security;
revoke all on public.plus_access from public, anon, authenticated;
grant select on public.plus_access to authenticated;
grant all on public.plus_access to service_role;
create policy plus_access_read_self on public.plus_access for select to authenticated
    using (auth_user_id = (select auth.uid()));

-- Only a trusted backend/service role may grant or revoke access.
create function public.get_my_plus_access()
returns table(expires_at timestamptz)
language sql stable security definer set search_path = '' as $$
    select p.expires_at from public.plus_access p
    where p.auth_user_id = auth.uid() and not p.revoked and p.expires_at > now();
$$;
revoke all on function public.get_my_plus_access() from public, anon;
grant execute on function public.get_my_plus_access() to authenticated;

create function public.get_my_plus_probabilities()
returns setof jsonb language plpgsql stable security definer set search_path = '' as $$
begin
    if not exists(select 1 from public.get_my_plus_access()) then
        raise exception 'Plus is required' using errcode = '42501';
    end if;
    return query select jsonb_build_object(
        'id', m.id, 'prob_home', m.prob_home, 'prob_draw', m.prob_draw, 'prob_away', m.prob_away
    ) from public.matches m where m.status = 'pending';
end;
$$;
revoke all on function public.get_my_plus_probabilities() from public, anon;
grant execute on function public.get_my_plus_probabilities() to authenticated;

commit;
