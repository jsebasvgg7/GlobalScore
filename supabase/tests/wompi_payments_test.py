import pathlib
import shutil
import subprocess
import tempfile

root = pathlib.Path(tempfile.mkdtemp(prefix='globalscore-wompi-test-'))
started = False

def run(args, **kwargs):
    return subprocess.run(args, text=True, capture_output=True, **kwargs)

def sql(statement, fail=False):
    result = run(['psql', '-h', str(root), '-p', '55440', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At'], input=statement)
    assert bool(result.returncode) == fail, result.stderr or result.stdout
    return result.stdout.strip()

owner = '00000000-0000-0000-0000-000000000001'
other = '00000000-0000-0000-0000-000000000002'
references = [f'10000000-0000-0000-0000-{number:012d}' for number in range(1, 9)]

def apply(index, transaction, status='APPROVED', amount=1999900, environment='prod', currency='COP', role='service_role'):
    return f"set role {role}; select public.apply_wompi_transaction('{references[index]}','{transaction}',{amount},'{currency}','{environment}','{status}');"

try:
    result = run(['initdb', '-D', str(root / 'data'), '-A', 'trust', '--no-locale'])
    assert result.returncode == 0, result.stderr
    result = run(['pg_ctl', '-D', str(root / 'data'), '-l', str(root / 'log'), '-o', f'-k {root} -p 55440 -h ""', 'start'])
    assert result.returncode == 0, result.stderr
    started = True
    sql(f"""create role anon; create role authenticated; create role service_role;
    create schema auth; create table auth.users(id uuid primary key);
    create function auth.uid() returns uuid language sql stable as $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
    grant usage on schema auth to authenticated;
    insert into auth.users values ('{owner}'),('{other}');
    create table public.matches(id uuid,status text,prob_home numeric,prob_draw numeric,prob_away numeric);""")
    sql(pathlib.Path('supabase/migrations/202611290001_plus_access.sql').read_text())
    sql(pathlib.Path('supabase/migrations/202612040001_wompi_payments.sql').read_text())
    for index, reference in enumerate(references):
        environment = 'test' if index == 2 else 'prod'
        target = other if index == 2 else owner
        plan = 'annual' if index == 7 else 'monthly'
        amount = 23999900 if index == 7 else 1999900
        sql(f"insert into public.plus_payment_orders(reference,auth_user_id,plan,amount_in_cents,environment) values('{reference}','{target}','{plan}',{amount},'{environment}');")
    identity = f"set role authenticated; set request.jwt.claim.sub='{owner}'; "
    assert sql(identity + 'select count(*) from public.plus_payment_orders;').endswith('7')
    sql(identity + 'update public.plus_payment_orders set status=\'APPROVED\';', fail=True)
    sql(apply(0, 'tx-1', role='authenticated'), fail=True)
    sql(apply(0, 'tx-1', role='anon'), fail=True)
    for kwargs in [{'amount': 1}, {'currency': 'USD'}, {'environment': 'test'}, {'status': 'BOGUS'}]:
        sql(apply(0, 'tx-1', **kwargs), fail=True)
    assert sql('select count(*) from public.plus_access;') == '0'
    sql(apply(0, 'tx-1', status='PENDING'))
    assert sql('select count(*) from public.plus_access;') == '0'
    sql(apply(0, 'different'), fail=True)
    sql(apply(0, 'tx-1'))
    first = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(0, 'tx-1'))
    sql(apply(0, 'tx-1', status='PENDING'))
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == first
    sql(apply(1, 'tx-1'), fail=True)
    sql(apply(1, 'tx-2'))
    assert sql(f"select expires_at='{first}'::timestamptz+interval '1 month' from public.plus_access where auth_user_id='{owner}';") == 't'
    sql(apply(2, 'test-tx', environment='test'))
    assert sql(f"select count(*) from public.plus_access where auth_user_id='{other}';") == '0'
    sql(apply(3, 'declined', status='DECLINED'))
    assert sql(f"select count(*) from public.plus_payment_orders where fulfilled_at is not null;") == '2'
    before = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    statements = [apply(4, 'concurrent-1'), apply(5, 'concurrent-2')]
    processes = [subprocess.Popen(['psql', '-h', str(root), '-p', '55440', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At'],
        stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.PIPE, text=True) for _ in statements]
    for process, statement in zip(processes, statements):
        process.stdin.write(statement)
        process.stdin.close()
    for process in processes:
        process.wait(timeout=20)
        assert process.returncode == 0, process.stderr.read()
    assert sql(f"select expires_at='{before}'::timestamptz+interval '2 months' from public.plus_access where auth_user_id='{owner}';") == 't'
    before = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(7, 'annual', amount=23999900))
    assert sql(f"select expires_at='{before}'::timestamptz+interval '12 months' from public.plus_access where auth_user_id='{owner}';") == 't'
    sql(f"update public.plus_access set expires_at='9999-12-31' where auth_user_id='{owner}';")
    sql(apply(6, 'permanent'))
    assert sql(f"select expires_at='9999-12-31' from public.plus_access where auth_user_id='{owner}';") == 't'
    print('Wompi SQL: permissions, ownership, mismatched payments, idempotency, concurrency, sandbox and permanent access passed.')
finally:
    if started:
        run(['pg_ctl', '-D', str(root / 'data'), '-m', 'immediate', 'stop'])
    shutil.rmtree(root)
