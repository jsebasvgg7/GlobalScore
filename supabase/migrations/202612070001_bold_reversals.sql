begin;

alter table public.plus_payment_orders
 add column voided_at timestamptz,
 add column bold_granted_duration interval check (bold_granted_duration >= interval '0'),
 add column bold_expected_expires_at timestamptz,
 add column reversal_needs_review boolean not null default false;

create or replace function public.apply_bold_transaction(
 p_reference uuid,p_link_id text,p_transaction_id text,p_amount bigint,p_currency text,p_environment text,p_status text
)
returns void language plpgsql security definer set search_path = '' as $$
declare payment public.plus_payment_orders; deadline timestamptz; previous_deadline timestamptz; contribution interval; access_revoked boolean;
begin
 select * into payment from public.plus_payment_orders
 where reference=p_reference and provider='bold';
 if not found then raise exception 'Unknown Bold payment order'; end if;
 perform pg_advisory_xact_lock(hashtextextended(payment.auth_user_id::text,0));
 select * into payment from public.plus_payment_orders
 where reference=p_reference and provider='bold' for update;
 if not found then raise exception 'Unknown Bold payment order'; end if;
 if p_link_id is distinct from payment.provider_link_id or p_link_id is null
 or p_amount is distinct from payment.amount_in_cents or p_currency is distinct from payment.currency
 or p_environment is distinct from payment.environment
 or p_status is null or p_status not in ('PENDING','APPROVED','DECLINED','VOIDED','ERROR')
 or (p_transaction_id is not null and length(p_transaction_id) not between 1 and 200)
 or (p_status='APPROVED' and p_transaction_id is null) then
 raise exception 'Payment does not match Bold order'; end if;
 if payment.status='VOIDED' then return; end if;
 select expires_at,revoked into deadline,access_revoked from public.plus_access
 where auth_user_id=payment.auth_user_id;
 if p_status='VOIDED' then
 if payment.transaction_id is not null and p_transaction_id is not null
 and p_transaction_id is distinct from payment.transaction_id then
 raise exception 'Void transaction does not match fulfilled payment'; end if;
 update public.plus_payment_orders set status='VOIDED',voided_at=now(),updated_at=now()
 where reference=p_reference;
 if payment.fulfilled_at is null or payment.environment <> 'prod' then return; end if;
 if payment.bold_granted_duration is null or payment.reversal_needs_review
 or deadline is distinct from payment.bold_expected_expires_at or access_revoked is distinct from false then
 update public.plus_payment_orders set reversal_needs_review=true where reference=p_reference;
 return;
 end if;
 if deadline < '9999-01-01'::timestamptz then
 deadline=deadline-payment.bold_granted_duration;
 update public.plus_access set expires_at=deadline where auth_user_id=payment.auth_user_id;
 end if;
 update public.plus_payment_orders set bold_expected_expires_at=deadline
 where auth_user_id=payment.auth_user_id and provider='bold' and fulfilled_at is not null;
 return;
 end if;
 if payment.fulfilled_at is not null or payment.status='APPROVED' then return; end if;
 update public.plus_payment_orders set transaction_id=p_transaction_id,status=p_status,updated_at=now()
 where reference=p_reference;
 if p_status <> 'APPROVED' or payment.environment <> 'prod' then return; end if;
 select expires_at into deadline from public.plus_access
 where auth_user_id=payment.auth_user_id and not revoked;
 update public.plus_payment_orders set reversal_needs_review=true
 where auth_user_id=payment.auth_user_id and provider='bold' and fulfilled_at is not null
 and status='APPROVED' and (bold_expected_expires_at is distinct from deadline
 or access_revoked is distinct from false or deadline <= now());
 deadline=greatest(coalesce(deadline,now()),now());
 previous_deadline=deadline;
 if deadline < '9999-01-01'::timestamptz then
 deadline=deadline+make_interval(months => case when payment.plan='annual' then 12 else 1 end);
 end if;
 insert into public.plus_access(auth_user_id,expires_at,revoked) values(payment.auth_user_id,deadline,false)
 on conflict(auth_user_id) do update set expires_at=excluded.expires_at,revoked=false;
 contribution=deadline-previous_deadline;
 update public.plus_payment_orders set fulfilled_at=now(),bold_granted_duration=contribution
 where reference=p_reference;
 update public.plus_payment_orders set bold_expected_expires_at=deadline
 where auth_user_id=payment.auth_user_id and provider='bold' and fulfilled_at is not null;
end; $$;
revoke all on function public.apply_bold_transaction(uuid,text,text,bigint,text,text,text) from public,anon,authenticated;
grant execute on function public.apply_bold_transaction(uuid,text,text,bigint,text,text,text) to service_role;

notify pgrst,'reload schema';
commit;
