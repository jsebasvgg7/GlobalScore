begin;
create table public.plus_profile_styles (
 auth_user_id uuid primary key references auth.users(id) on delete cascade,
 halo_color text not null default 'violet' check(halo_color in ('violet','blue','rose','gold','green','coral')),
 name_color text not null default 'violet' check(name_color in ('violet','blue','rose','gold','green','coral')),
 halo_enabled boolean not null default true,
 name_enabled boolean not null default true
);
alter table public.plus_profile_styles enable row level security;
revoke all on public.plus_profile_styles from public,anon,authenticated;
grant all on public.plus_profile_styles to service_role;

create function public.get_my_plus_profile_style()
returns table(halo_color text,name_color text,halo_enabled boolean,name_enabled boolean)
language sql stable security definer set search_path='' as $$
 select coalesce(s.halo_color,'violet'),coalesce(s.name_color,'violet'),coalesce(s.halo_enabled,true),coalesce(s.name_enabled,true)
 from (select auth.uid() as id) a left join public.plus_profile_styles s on s.auth_user_id=a.id where a.id is not null;
$$;
create function public.set_my_plus_profile_style(p_halo_color text,p_name_color text,p_halo_enabled boolean,p_name_enabled boolean)
returns void language plpgsql security definer set search_path='' as $$
begin
 if not exists(select 1 from public.get_my_plus_access()) then
  raise exception 'Plus is required' using errcode='42501';
 end if;
 if p_halo_color is null or p_name_color is null or p_halo_enabled is null or p_name_enabled is null
  or p_halo_color not in ('violet','blue','rose','gold','green','coral')
  or p_name_color not in ('violet','blue','rose','gold','green','coral') then
  raise exception 'Invalid profile style' using errcode='22023';
 end if;
 insert into public.plus_profile_styles values(auth.uid(),p_halo_color,p_name_color,p_halo_enabled,p_name_enabled)
 on conflict(auth_user_id) do update set halo_color=excluded.halo_color,name_color=excluded.name_color,
 halo_enabled=excluded.halo_enabled,name_enabled=excluded.name_enabled;
end;
$$;
create function public.get_plus_profile_styles(p_user_ids uuid[])
returns table(user_id uuid,halo_color text,name_color text,halo_enabled boolean,name_enabled boolean)
language sql stable security definer set search_path='' as $$
 select u.id,coalesce(s.halo_color,'violet'),coalesce(s.name_color,'violet'),coalesce(s.halo_enabled,true),coalesce(s.name_enabled,true)
 from public.users u join public.plus_access p on p.auth_user_id=u.auth_id
 left join public.plus_profile_styles s on s.auth_user_id=u.auth_id
 where auth.uid() is not null and u.id=any(p_user_ids) and not p.revoked and p.expires_at>now();
$$;
revoke all on function public.get_my_plus_profile_style() from public,anon;
revoke all on function public.set_my_plus_profile_style(text,text,boolean,boolean) from public,anon;
revoke all on function public.get_plus_profile_styles(uuid[]) from public,anon;
grant execute on function public.get_my_plus_profile_style() to authenticated;
grant execute on function public.set_my_plus_profile_style(text,text,boolean,boolean) to authenticated;
grant execute on function public.get_plus_profile_styles(uuid[]) to authenticated;
notify pgrst,'reload schema';
commit;
