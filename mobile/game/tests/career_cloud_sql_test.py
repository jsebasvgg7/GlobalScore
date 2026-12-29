import concurrent.futures
import json
import pathlib
import subprocess
import tempfile

migration = (pathlib.Path(__file__).resolve().parents[1] / 'database/test/001_career_cloud.sql').read_text()
A = '11111111-1111-4111-8111-111111111111'
B = '22222222-2222-4222-8222-222222222222'
payload = json.dumps({'schema': 1, 'engine': 2, 'selected': None, 'seasons': []})

with tempfile.TemporaryDirectory(prefix='game-cloud-sql-') as directory:
    root = pathlib.Path(directory)
    def run(args, **kwargs):
        return subprocess.run(args, capture_output=True, text=True, **kwargs)
    def sql(statement, fail=False):
        result = run(['psql', '-h', str(root), '-p', '55451', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-Atq'], input=statement)
        assert (result.returncode != 0) == fail, result.stderr or result.stdout
        return result.stdout.strip()
    def owner(uid):
        return f"set role authenticated; set request.jwt.claim.sub='{uid}'; "
    def save(revision, value=payload):
        return f"select public.save_game_careers({revision}, '{value}'::jsonb);"
    initialized = run(['initdb', '-D', str(root / 'data'), '-A', 'trust', '--no-locale', '--encoding=UTF8'])
    assert initialized.returncode == 0, initialized.stderr
    started = run(['pg_ctl', '-D', str(root / 'data'), '-l', str(root / 'log'), '-o', f'-k {root} -p 55451 -h ""', 'start'])
    assert started.returncode == 0, started.stderr
    try:
        sql(f"""
          create role authenticated; create role anon;
          create schema auth;
          create table auth.users(id uuid primary key);
          insert into auth.users values ('{A}'), ('{B}');
          create function auth.uid() returns uuid language sql stable as
          'select nullif(current_setting(''request.jwt.claim.sub'', true), '''')::uuid';
          grant usage on schema auth to authenticated, anon;
          grant execute on function auth.uid() to authenticated, anon;
        """)
        sql(migration)
        sql(migration)
        sql('set role anon; select * from public.game_career_saves;', fail=True)
        sql('set role anon; ' + save(0), fail=True)
        sql('set role authenticated; ' + save(0), fail=True)
        assert json.loads(sql(owner(A) + save(0))) == {'status': 'saved', 'revision': 1}
        assert sql(owner(A) + 'select count(*) from public.game_career_saves;') == '1'
        assert sql(owner(B) + 'select count(*) from public.game_career_saves;') == '0'
        assert json.loads(sql(owner(A) + save(0)))['status'] == 'conflict'
        sql(owner(A) + f"insert into public.game_career_saves values ('{B}',1,'{{}}',now());", fail=True)
        sql(owner(A) + f"update public.game_career_saves set owner_id='{B}';", fail=True)
        sql(owner(A) + 'delete from public.game_career_saves;', fail=True)
        with concurrent.futures.ThreadPoolExecutor(max_workers=2) as pool:
            outcomes = list(pool.map(lambda _: json.loads(sql(owner(A) + save(1))), range(2)))
        assert sorted(o['status'] for o in outcomes) == ['conflict', 'saved'], outcomes
        assert sql(owner(A) + 'select revision from public.game_career_saves;') == '2'
        assert json.loads(sql(owner(A) + save(1)))['status'] == 'conflict'
        assert json.loads(sql(owner(B) + save(0)))['revision'] == 1
        assert sql(owner(A) + f"select count(*) from public.game_career_saves where owner_id='{B}';") == '0'
        sql(owner(A) + save(-1), fail=True)
        sql(owner(A) + "select public.save_game_careers(2, null);", fail=True)
        sql(owner(A) + "select public.save_game_careers(2, '[]'::jsonb);", fail=True)
        sql(owner(A) + save(2, payload.replace('"engine": 2', '"engine": 999')), fail=True)
        sql(owner(A) + "select public.save_game_careers(2,jsonb_build_object('schema',1,'engine',2,'selected',null,'seasons','[]'::jsonb,'padding',repeat('x',8500001)));", fail=True)
        assert sql(owner(A) + 'select revision from public.game_career_saves;') == '2'
        for engine, revision in enumerate(range(2, 6), start=2):
            snapshot = json.dumps({'schema': 1, 'engine': engine, 'selected': None, 'seasons': []})
            assert json.loads(sql(owner(A) + save(revision, snapshot)))['status'] == 'saved'
        print('PASS: idempotent SQL, RLS ownership, anon denial, immutable owner, RPC-only writes, stale revision, concurrent CAS, invalid payload and size limits')
    finally:
        run(['pg_ctl', '-D', str(root / 'data'), '-m', 'immediate', 'stop'])
