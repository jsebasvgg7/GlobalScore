alter table public.notes
    add column if not exists categories_enc text not null default '';

notify pgrst, 'reload schema';
