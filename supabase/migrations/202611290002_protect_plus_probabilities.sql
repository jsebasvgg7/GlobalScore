-- Deploy the updated web together with this migration (after 202611290001).
-- Basic match data keeps its existing RLS. Probability reads require the Plus RPC.
begin;
do $$
declare
    public_columns text;
    all_columns text;
begin
    select string_agg(format('%I', attname), ', ' order by attnum)
    into public_columns from pg_attribute
    where attrelid = 'public.matches'::regclass and attnum > 0 and not attisdropped
      and attname not in ('prob_home', 'prob_draw', 'prob_away');
    select string_agg(format('%I', attname), ', ' order by attnum)
    into all_columns from pg_attribute
    where attrelid = 'public.matches'::regclass and attnum > 0 and not attisdropped;

    execute format('create view public.matches_public with (security_invoker = true) as select %s from public.matches', public_columns);
    -- Remove both table-wide and any explicit column SELECT grants.
    revoke select on public.matches from public, anon, authenticated;
    execute format('revoke select (%s) on public.matches from public, anon, authenticated', all_columns);
    execute format('grant select (%s) on public.matches to authenticated', public_columns);
end;
$$;
revoke all on public.matches_public from public, anon, authenticated;
grant select on public.matches_public to authenticated;
notify pgrst, 'reload schema';
commit;
