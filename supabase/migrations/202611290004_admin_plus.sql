begin;
create table public.plus_grant_history (
 id bigint generated always as identity primary key,
 user_id uuid not null references public.users(id),
 granted_by uuid references auth.users(id),
 created_at timestamptz not null default now(),
 expires_at timestamptz not null,
 amount numeric(10,2) not null default 0 check(amount=0),
 reason text not null,
 action text not null check(action in ('grant','revoke'))
);
alter table public.plus_grant_history enable row level security;
revoke all on public.plus_grant_history from public,anon,authenticated;
grant all on public.plus_grant_history to service_role;
create function public.admin_plus_accounts()
returns jsonb language plpgsql stable security definer set search_path='' as $$
begin
 if not exists(select 1 from public.users where auth_id=auth.uid() and is_admin is true) then
 raise exception 'Administrator required' using errcode='42501'; end if;
 return jsonb_build_object('accounts',coalesce((select jsonb_agg(jsonb_build_object(
 'id',u.id,'name',coalesce(to_jsonb(u)->>'display_name',to_jsonb(u)->>'username',to_jsonb(u)->>'name',u.id::text),
 'is_admin',u.is_admin,'expires_at',p.expires_at,'revoked',p.revoked)) from public.users u
 left join public.plus_access p on p.auth_user_id=u.auth_id where u.auth_id is not null),'[]'::jsonb),
 'history',coalesce((select jsonb_agg(to_jsonb(h)) from (select * from public.plus_grant_history order by id desc limit 100) h),'[]'::jsonb));
end; $$;
create function public.admin_grant_plus(p_user_id uuid,p_months integer,p_permanent boolean,p_reason text,p_revoke boolean default false)
returns void language plpgsql security definer set search_path='' as $$
declare target uuid; deadline timestamptz; admin_target boolean;
begin
 if not exists(select 1 from public.users where auth_id=auth.uid() and is_admin is true) then
 raise exception 'Administrator required' using errcode='42501'; end if;
 if p_reason is null or length(trim(p_reason)) not between 1 and 500 or p_permanent is null or p_revoke is null
 or (not p_permanent and (p_months is null or p_months not between 1 and 120)) then
 raise exception 'Invalid grant' using errcode='22023'; end if;
 select auth_id,is_admin into target,admin_target from public.users where id=p_user_id;
 if target is null then raise exception 'Account not found'; end if;
 if admin_target and (p_revoke or not p_permanent) then raise exception 'ADMIN accounts have permanent Plus'; end if;
 -- Serialize changes to the same entitlement, including simultaneous extensions.
 perform pg_advisory_xact_lock(hashtextextended(target::text,0));
 if p_revoke then deadline=now();
 elsif p_permanent then deadline='9999-12-31 00:00:00+00';
 else
 select greatest(now(),expires_at) into deadline from public.plus_access where auth_user_id=target and not revoked;
 deadline=coalesce(deadline,now())+make_interval(months=>p_months);
 if deadline>='9999-01-01'::timestamptz then raise exception 'Already permanent'; end if;
 end if;
 insert into public.plus_access values(target,deadline,p_revoke) on conflict(auth_user_id) do update
 set expires_at=excluded.expires_at,revoked=excluded.revoked;
 insert into public.plus_grant_history(user_id,granted_by,expires_at,reason,action)
 values(p_user_id,auth.uid(),deadline,trim(p_reason),case when p_revoke then 'revoke' else 'grant' end);
end; $$;
create function public.sync_admin_plus() returns trigger language plpgsql security definer set search_path='' as $$
begin
 if new.is_admin is true and new.auth_id is not null then
 insert into public.plus_access values(new.auth_id,'9999-12-31 00:00:00+00',false)
 on conflict(auth_user_id) do update set expires_at=excluded.expires_at,revoked=false;
 insert into public.plus_grant_history(user_id,expires_at,reason,action)
 values(new.id,'9999-12-31 00:00:00+00','Cuenta ADMIN: acceso de pruebas','grant');
 end if;
 return new;
end; $$;
create trigger sync_admin_plus after insert or update of is_admin,auth_id on public.users
for each row execute function public.sync_admin_plus();
insert into public.plus_access select auth_id,'9999-12-31 00:00:00+00'::timestamptz,false from public.users where is_admin is true and auth_id is not null
on conflict(auth_user_id) do update set expires_at=excluded.expires_at,revoked=false;
insert into public.plus_grant_history(user_id,expires_at,reason,action)
select id,'9999-12-31 00:00:00+00','Cuenta ADMIN: acceso de pruebas','grant' from public.users where is_admin is true and auth_id is not null;
revoke all on function public.admin_plus_accounts(),public.admin_grant_plus(uuid,integer,boolean,text,boolean),public.sync_admin_plus() from public,anon,authenticated;
grant execute on function public.admin_plus_accounts(),public.admin_grant_plus(uuid,integer,boolean,text,boolean) to authenticated;
notify pgrst,'reload schema';
commit;
