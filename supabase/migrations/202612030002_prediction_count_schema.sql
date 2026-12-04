begin;

create or replace function public.update_user_predictions_count()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
    update public.users u
    set predictions = (
        select count(*)
        from public.predictions p
        where p.user_id = u.id
    )
    where u.id = coalesce(new.user_id, old.user_id);

    return coalesce(new, old);
end;
$$;

commit;
