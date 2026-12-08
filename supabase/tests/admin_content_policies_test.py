import pathlib
import shutil
import subprocess
import tempfile

root = pathlib.Path(tempfile.mkdtemp(prefix='globalscore-admin-policies-'))
started = False
migration = pathlib.Path('supabase/migrations/202612080001_admin_content_policies.sql').read_text()
insert_migration = pathlib.Path('supabase/migrations/202612080002_admin_historical_insert_policies.sql').read_text()
admin = '00000000-0000-0000-0000-000000000001'
regular = '00000000-0000-0000-0000-000000000002'
tables = ['available_banners', 'historical_event_moments', 'historical_event_protagonists']
checks = 0


def run(args, **kwargs):
    return subprocess.run(args, text=True, capture_output=True, **kwargs)


def sql(statement, denied=False):
    result = run(['psql', '-h', str(root), '-p', '55443', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-Atq'], input=statement)
    if denied:
        assert result.returncode != 0 and 'row-level security' in result.stderr, result.stderr or result.stdout
    else:
        assert result.returncode == 0, result.stderr or result.stdout
    return result.stdout.strip()


def identity(role, user=''):
    return f"set role {role}; set request.jwt.claim.sub='{user}'; set request.jwt.claim.role='{role}'; "


try:
    result = run(['initdb', '-D', str(root / 'data'), '-A', 'trust', '--no-locale'])
    assert result.returncode == 0, result.stderr
    result = run(['pg_ctl', '-D', str(root / 'data'), '-l', str(root / 'log'), '-o', f'-k {root} -p 55443 -h ""', 'start'])
    assert result.returncode == 0, result.stderr
    started = True
    sql(f"""create role anon; create role authenticated; create role service_role bypassrls;
    create schema auth;
    create function auth.uid() returns uuid language sql stable as $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
    create function auth.role() returns text language sql stable as $$select current_setting('request.jwt.claim.role',true)$$;
    grant usage on schema auth to anon, authenticated, service_role;
    create table public.users(auth_id uuid primary key,is_admin boolean);
    insert into public.users values ('{admin}',true),('{regular}',false);
    create function public.is_admin() returns boolean language sql stable security definer set search_path='public'
    as $$select exists(select 1 from public.users where auth_id=auth.uid() and is_admin=true)$$;""")
    for table in tables:
        sql(f"""create table public.{table}(id integer primary key, title text not null);
        insert into public.{table} values (1,'original');
        alter table public.{table} enable row level security;
        grant select,insert,update,delete on public.{table} to anon,authenticated,service_role;
        create policy public_read on public.{table} for select using(true);""")
    sql("""create policy banners_admin_insert on public.available_banners for insert to authenticated with check(true);
    create policy banners_admin_update on public.available_banners for update to authenticated using(true);
    create policy banners_admin_delete on public.available_banners for delete to authenticated using(true);
    create policy globalscore_admin_insert on public.available_banners as restrictive for insert to anon,authenticated with check((select public.is_admin()));
    create policy globalscore_admin_update on public.available_banners as restrictive for update to anon,authenticated using((select public.is_admin())) with check((select public.is_admin()));
    create policy globalscore_admin_delete on public.available_banners as restrictive for delete to anon,authenticated using((select public.is_admin()));""")
    for table, label in [('historical_event_moments', 'moments'), ('historical_event_protagonists', 'protagonists')]:
        sql(f"""create policy "Admin insert {label}" on public.{table} for insert with check(auth.role()='authenticated');
        create policy "Admin update {label}" on public.{table} for update using(auth.role()='authenticated');
        create policy "Admin delete {label}" on public.{table} for delete using(auth.role()='authenticated');""")
    for table in tables[1:]:
        assert sql('begin; ' + identity('authenticated', regular) + f"with changed as(update public.{table} set title='before' where id=1 returning id) select count(*) from changed; rollback;") == '1'
        checks += 1
    before_select = sql("select string_agg(tablename||policyname||qual,',' order by tablename,policyname) from pg_policies where schemaname='public' and cmd='SELECT';")
    sql(migration)
    sql(migration)
    checks += 1
    for table in tables[1:]:
        assert sql('begin; ' + identity('authenticated', regular) + f"with inserted as(insert into public.{table} values(3,'before insert correction') returning id) select count(*) from inserted; rollback;") == '1'
        checks += 1
    sql(insert_migration)
    sql(insert_migration)
    checks += 1
    after_select = sql("select string_agg(tablename||policyname||qual,',' order by tablename,policyname) from pg_policies where schemaname='public' and cmd='SELECT';")
    assert before_select == after_select
    checks += 1
    for table in tables:
        for role, user in [('anon', ''), ('authenticated', regular), ('authenticated', '')]:
            prefix = identity(role, user)
            assert sql(prefix + f'select count(*) from public.{table};') == '1'
            for operation in [f"update public.{table} set title='denied' where id=1 returning id", f'delete from public.{table} where id=1 returning id']:
                assert sql(prefix + f'with changed as ({operation}) select count(*) from changed;') == '0'
                checks += 1
            assert sql(f'select title from public.{table} where id=1;') == 'original'
            checks += 2
        for role, user in [('authenticated', admin), ('service_role', '')]:
            prefix = identity(role, user)
            assert sql(prefix + f"with changed as (insert into public.{table} values(2,'allowed') returning id) select count(*) from changed;") == '1'
            assert sql(prefix + f"with changed as (update public.{table} set title='updated' where id=2 returning id) select count(*) from changed;") == '1'
            assert sql(prefix + f'with changed as (delete from public.{table} where id=2 returning id) select count(*) from changed;') == '1'
            checks += 3
    for table in tables:
        for role, user in [('anon',''), ('authenticated', regular), ('authenticated','')]:
            sql(identity(role,user) + f"insert into public.{table} values(3,'denied');", denied=True)
            assert sql(f'select count(*) from public.{table};') == '1'
            checks += 2
    sql(f"update public.users set is_admin=false where auth_id='{admin}';")
    for table in tables:
        assert sql(identity('authenticated', admin) + f"with changed as(update public.{table} set title='revoked' where id=1 returning id) select count(*) from changed;") == '0'
        sql(identity('authenticated', admin) + f"insert into public.{table} values(3,'revoked');", denied=True)
        checks += 2
    sql(migration)
    sql(insert_migration)
    assert sql('select count(*) from public.available_banners;') == '1'
    checks += 1
    print(f'PASS: {checks} checks; nine policies; INSERT/UPDATE/DELETE blocked for regular and anonymous identities; admin/service writes, unchanged reads, role revocation and repeat application verified.')
finally:
    if started:
        run(['pg_ctl', '-D', str(root / 'data'), 'stop', '-m', 'fast'])
    shutil.rmtree(root, ignore_errors=True)
