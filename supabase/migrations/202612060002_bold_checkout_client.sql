begin;

alter table public.plus_payment_orders
 add column checkout_client text not null default 'web'
 check (checkout_client in ('web','native'));

notify pgrst,'reload schema';

commit;
