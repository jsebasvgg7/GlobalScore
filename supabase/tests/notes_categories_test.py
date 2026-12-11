import pathlib
import subprocess
import tempfile

migration = pathlib.Path('supabase/migrations/202612110001_notes_categories.sql').read_text()

with tempfile.TemporaryDirectory(prefix='globalscore-notes-categories-') as directory:
    root = pathlib.Path(directory)

    def run(arguments, **kwargs):
        return subprocess.run(arguments, text=True, capture_output=True, **kwargs)

    def sql(statement, fail=False):
        result = run(['psql', '-h', str(root), '-p', '55448', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At'], input=statement)
        assert bool(result.returncode) == fail, result.stderr or result.stdout
        return result.stdout.strip()

    initialized = run(['initdb', '-D', str(root / 'data'), '-A', 'trust', '--no-locale'])
    assert initialized.returncode == 0, initialized.stderr
    started = run(['pg_ctl', '-D', str(root / 'data'), '-l', str(root / 'log'), '-o', f'-k {root} -p 55448 -h ""', 'start'])
    assert started.returncode == 0, started.stderr
    try:
        sql('''
            create role authenticated;
            create role anon;
            create table public.notes(id int primary key, user_id int not null, title_enc text not null, content_enc text not null);
            insert into public.notes values (1, 10, 'legacy-title', 'legacy-content'), (2, 20, 'other-title', 'other-content');
            grant select, insert, update on public.notes to authenticated;
            alter table public.notes enable row level security;
            create policy notes_own on public.notes for all to authenticated
              using (user_id = current_setting('request.user_id', true)::int)
              with check (user_id = current_setting('request.user_id', true)::int);
        ''')
        sql(migration)
        sql(migration)
        assert sql("select count(*) from public.notes where categories_enc = '';") == '2'
        owner = "set role authenticated; set request.user_id='10'; "
        assert sql(owner + 'select count(*) from public.notes;').endswith('1')
        sql(owner + "update public.notes set categories_enc='iv.encrypted-payload' where id=1;")
        assert sql(owner + "select title_enc || ':' || content_enc || ':' || categories_enc from public.notes where id=1;").endswith('legacy-title:legacy-content:iv.encrypted-payload')
        sql(owner + "update public.notes set categories_enc='forbidden' where id=2;")
        assert sql("select categories_enc = '' from public.notes where id=2;") == 't'
        sql(owner + "insert into public.notes(id,user_id,title_enc,content_enc) values (3,10,'new-title','new-content');")
        assert sql(owner + "select categories_enc = '' from public.notes where id=3;").endswith('t')
        sql('set role anon; select categories_enc from public.notes;', fail=True)
        print('PASS: idempotent migration, legacy data, defaults, ownership and access policies')
    finally:
        run(['pg_ctl', '-D', str(root / 'data'), '-m', 'immediate', 'stop'])
