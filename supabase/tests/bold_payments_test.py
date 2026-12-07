import pathlib
import shutil
import subprocess
import tempfile

root = pathlib.Path(tempfile.mkdtemp(prefix='globalscore-bold-test-'))
started = False

def run(args, **kwargs):
    return subprocess.run(args, text=True, capture_output=True, **kwargs)

def sql(statement, fail=False):
    result = run(['psql', '-h', str(root), '-p', '55441', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At'], input=statement)
    assert bool(result.returncode) == fail, result.stderr or result.stdout
    return result.stdout.strip()

owner = '00000000-0000-0000-0000-000000000001'
other = '00000000-0000-0000-0000-000000000002'
references = [f'10000000-0000-0000-0000-{number:012d}' for number in range(1, 9)]

def apply(index, transaction, status='APPROVED', amount=1999900, environment='prod', currency='COP', role='service_role'):
    return f"set role {role}; select public.apply_bold_transaction('{references[index]}','LNK_test{index}','{transaction}',{amount},'{currency}','{environment}','{status}');"

try:
    result = run(['initdb', '-D', str(root / 'data'), '-A', 'trust', '--no-locale'])
    assert result.returncode == 0, result.stderr
    result = run(['pg_ctl', '-D', str(root / 'data'), '-l', str(root / 'log'), '-o', f'-k {root} -p 55441 -h ""', 'start'])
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
    sql(pathlib.Path('supabase/migrations/202612060001_bold_payments.sql').read_text())
    sql(pathlib.Path('supabase/migrations/202612060002_bold_checkout_client.sql').read_text())
    sql(pathlib.Path('supabase/migrations/202612070001_bold_reversals.sql').read_text())
    for index, reference in enumerate(references):
        environment = 'test' if index == 2 else 'prod'
        target = other if index == 2 else owner
        plan = 'annual' if index == 7 else 'monthly'
        amount = 23999900 if index == 7 else 1999900
        sql(f"insert into public.plus_payment_orders(reference,auth_user_id,plan,amount_in_cents,environment,provider,provider_link_id) values('{reference}','{target}','{plan}',{amount},'{environment}','bold','LNK_test{index}');")
    assert sql("select count(*) from public.plus_payment_orders where checkout_client='web';") == '8'
    sql(f"update public.plus_payment_orders set checkout_client='native' where reference='{references[2]}';")
    sql("update public.plus_payment_orders set checkout_client='other';", fail=True)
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
    sql(apply(0, 'different').replace('LNK_test0', 'LNK_wrong'), fail=True)
    sql(apply(0, 'tx-1'))
    first = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    assert sql(identity + 'select count(*) from public.get_my_plus_access();').endswith('1')
    assert sql(identity + 'select count(*) from public.get_my_plus_probabilities();').endswith('0')
    other_identity = f"set role authenticated; set request.jwt.claim.sub='{other}'; "
    assert sql(other_identity + 'select count(*) from public.get_my_plus_access();').endswith('0')
    sql(other_identity + 'select * from public.get_my_plus_probabilities();', fail=True)
    for change in ["expires_at=now()-interval '1 second'", 'revoked=true']:
        temporary_access = f"begin; update public.plus_access set {change} where auth_user_id='{owner}'; "
        assert sql(temporary_access + identity + 'select count(*) from public.get_my_plus_access(); rollback;').splitlines()[-2] == '0'
        sql(temporary_access + identity + 'select * from public.get_my_plus_probabilities();', fail=True)
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == first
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
    processes = [subprocess.Popen(['psql', '-h', str(root), '-p', '55441', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At'],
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
    sql(f"set role service_role; select public.apply_wompi_transaction('{references[0]}','tx-1',1999900,'COP','prod','APPROVED');", fail=True)
    sql(f"update public.plus_payment_orders set provider='wompi' where reference='{references[3]}';")
    sql(apply(3, 'wrong-provider'), fail=True)
    sql(f"insert into public.plus_payment_orders(reference,auth_user_id,plan,amount_in_cents,environment,provider,provider_link_id) values('20000000-0000-0000-0000-000000000001','{owner}','monthly',1999900,'prod','bold','LNK_retry');")
    retry = "set role service_role; select public.apply_bold_transaction('20000000-0000-0000-0000-000000000001','LNK_retry',%s,1999900,'COP','prod','%s');"
    sql(retry % ("'old-declined-attempt'", 'DECLINED'))
    sql(retry % ('null', 'APPROVED'), fail=True)
    sql(retry % ("'new-approved-attempt'", 'APPROVED'))
    sql(apply(6, 'permanent', status='VOIDED'))
    assert sql(f"select expires_at='9999-12-31' from public.plus_access where auth_user_id='{owner}';") == 't'
    assert sql(f"select status from public.plus_payment_orders where reference='{references[6]}';") == 'VOIDED'
    sql(apply(6, 'permanent'))
    assert sql(f"select status from public.plus_payment_orders where reference='{references[6]}';") == 'VOIDED'
    sql(apply(0, 'wrong-transaction', status='VOIDED'), fail=True)
    sql(apply(0, 'tx-1', status='VOIDED'))
    assert sql(f"select reversal_needs_review from public.plus_payment_orders where reference='{references[0]}';") == 't'
    sql(apply(2, 'test-tx', status='VOIDED', environment='test'))
    assert sql(f"select count(*) from public.plus_access where auth_user_id='{other}';") == '0'
    sql(f"delete from public.plus_payment_orders; delete from public.plus_access;")
    for index in range(3):
        sql(f"insert into public.plus_payment_orders(reference,auth_user_id,plan,amount_in_cents,environment,provider,provider_link_id) values('{references[index]}','{owner}','monthly',1999900,'prod','bold','LNK_test{index}');")
    sql(apply(0, 'new-0'))
    sql(apply(1, 'new-1'))
    before = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    duration = sql(f"select bold_granted_duration from public.plus_payment_orders where reference='{references[0]}';")
    sql(apply(0, 'new-0', status='VOIDED'))
    assert sql(f"select expires_at='{before}'::timestamptz-'{duration}'::interval from public.plus_access where auth_user_id='{owner}';") == 't'
    after = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(0, 'new-0', status='VOIDED'))
    sql(apply(0, 'new-0'))
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == after
    sql(apply(1, 'new-1', status='VOIDED').replace("'new-1'", 'null'))
    assert sql(f"select expires_at<=now() from public.plus_access where auth_user_id='{owner}';") == 't'
    sql(apply(2, 'new-2', status='VOIDED'))
    sql(apply(2, 'new-2'))
    assert sql(f"select fulfilled_at is null from public.plus_payment_orders where reference='{references[2]}';") == 't'
    sql("delete from public.plus_payment_orders; delete from public.plus_access;")
    for index in range(3):
        sql(f"insert into public.plus_payment_orders(reference,auth_user_id,plan,amount_in_cents,environment,provider,provider_link_id) values('{references[index]}','{owner}','monthly',1999900,'prod','bold','LNK_test{index}');")
    sql(f"insert into public.plus_access values('{owner}',now()+interval '10 days',false);")
    baseline = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(0, 'base-0'))
    sql(apply(0, 'base-0', status='VOIDED'))
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == baseline
    sql(apply(1, 'external-1'))
    sql(f"update public.plus_access set expires_at=expires_at+interval '5 days' where auth_user_id='{owner}';")
    external = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(1, 'external-1', status='VOIDED'))
    assert sql(f"select reversal_needs_review from public.plus_payment_orders where reference='{references[1]}';") == 't'
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == external
    sql(apply(2, 'legacy-2'))
    sql(f"update public.plus_payment_orders set bold_granted_duration=null where reference='{references[2]}';")
    legacy = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(2, 'legacy-2', status='VOIDED'))
    assert sql(f"select reversal_needs_review from public.plus_payment_orders where reference='{references[2]}';") == 't'
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == legacy
    sql("delete from public.plus_payment_orders; delete from public.plus_access;")
    for index in range(2):
        sql(f"insert into public.plus_payment_orders(reference,auth_user_id,plan,amount_in_cents,environment,provider,provider_link_id) values('{references[index]}','{owner}','monthly',1999900,'prod','bold','LNK_test{index}');")
    sql(apply(0, 'expired-0'))
    sql(f"update public.plus_access set expires_at=now()-interval '1 day' where auth_user_id='{owner}'; update public.plus_payment_orders set bold_expected_expires_at=(select expires_at from public.plus_access where auth_user_id='{owner}') where reference='{references[0]}';")
    sql(apply(1, 'fresh-1'))
    fresh = sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';")
    sql(apply(0, 'expired-0', status='VOIDED'))
    assert sql(f"select expires_at from public.plus_access where auth_user_id='{owner}';") == fresh
    assert sql(f"select reversal_needs_review from public.plus_payment_orders where reference='{references[0]}';") == 't'
    print('Bold reversals: exact contribution, multiple purchases, duplicate and stale events, wrong transaction, sandbox, permanent access and external-change review passed.')
    print('Bold SQL: provider separation, ownership, RPC permissions, payment matching, retries, idempotency, concurrency, annual plan, sandbox, active, expired, revoked and permanent access passed.')
finally:
    if started:
        run(['pg_ctl', '-D', str(root / 'data'), '-m', 'immediate', 'stop'])
    shutil.rmtree(root)
