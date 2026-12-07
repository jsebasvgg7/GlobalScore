begin;

create table public.plus_payment_orders (
 reference uuid primary key default gen_random_uuid(),
 auth_user_id uuid not null references auth.users(id) on delete cascade,
 plan text not null check (plan in ('monthly','annual')),
 amount_in_cents bigint not null check (amount_in_cents > 0),
 currency text not null default 'COP' check (currency = 'COP'),
 environment text not null check (environment in ('test','prod')),
 status text not null default 'PENDING' check (status in ('PENDING','APPROVED','DECLINED','VOIDED','ERROR')),
 transaction_id text unique,
 created_at timestamptz not null default now(),
 checkout_expires_at timestamptz not null default now() + interval '30 minutes',
 fulfilled_at timestamptz,
 updated_at timestamptz not null default now()
);
alter table public.plus_payment_orders enable row level security;
revoke all on public.plus_payment_orders from public, anon, authenticated;
grant select on public.plus_payment_orders to authenticated;
grant all on public.plus_payment_orders to service_role;
create policy plus_payment_orders_read_self on public.plus_payment_orders for select to authenticated
 using (auth_user_id = (select auth.uid()));
create index plus_payment_orders_owner_created on public.plus_payment_orders(auth_user_id,created_at desc);

create function public.apply_wompi_transaction(p_reference uuid,p_transaction_id text,p_amount bigint,p_currency text,p_environment text,p_status text)
returns void language plpgsql security definer set search_path = '' as $$
declare payment public.plus_payment_orders; deadline timestamptz;
begin
 select * into payment from public.plus_payment_orders where reference=p_reference for update;
 if not found then raise exception 'Unknown payment order'; end if;
 if p_transaction_id is null or length(p_transaction_id) not between 1 and 200
 or p_amount is distinct from payment.amount_in_cents or p_currency is distinct from payment.currency
 or p_environment is distinct from payment.environment
 or p_status is null or p_status not in ('PENDING','APPROVED','DECLINED','VOIDED','ERROR') then
 raise exception 'Payment does not match order'; end if;
 if payment.transaction_id is not null and payment.transaction_id <> p_transaction_id then
 raise exception 'Transaction already bound'; end if;
 if payment.fulfilled_at is not null then return; end if;
 if payment.status='APPROVED' and p_status <> 'APPROVED' then return; end if;
 update public.plus_payment_orders set transaction_id=p_transaction_id,status=p_status,updated_at=now()
 where reference=p_reference;
 if p_status <> 'APPROVED' or payment.environment <> 'prod' then return; end if;
 perform pg_advisory_xact_lock(hashtextextended(payment.auth_user_id::text,0));
 select expires_at into deadline from public.plus_access
 where auth_user_id=payment.auth_user_id and not revoked;
 deadline=greatest(coalesce(deadline,now()),now());
 if deadline < '9999-01-01'::timestamptz then
 deadline=deadline+make_interval(months => case when payment.plan='annual' then 12 else 1 end);
 end if;
 insert into public.plus_access(auth_user_id,expires_at,revoked) values(payment.auth_user_id,deadline,false)
 on conflict(auth_user_id) do update set expires_at=excluded.expires_at,revoked=false;
 update public.plus_payment_orders set fulfilled_at=now() where reference=p_reference;
end; $$;
revoke all on function public.apply_wompi_transaction(uuid,text,bigint,text,text,text) from public,anon,authenticated;
grant execute on function public.apply_wompi_transaction(uuid,text,bigint,text,text,text) to service_role;

notify pgrst,'reload schema';
commit;
