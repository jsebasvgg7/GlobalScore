import pathlib
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parents[2]
PAID = '00000000-0000-0000-0000-000000000001'
FREE = '00000000-0000-0000-0000-000000000002'

def run(args, **kwargs):
    return subprocess.run(args, text=True, capture_output=True, **kwargs)

with tempfile.TemporaryDirectory(prefix='globalscore-deadline-test-') as directory:
    root = pathlib.Path(directory)
    result = run(['initdb', '-D', str(root / 'data'), '-A', 'trust', '--no-locale'])
    assert result.returncode == 0, result.stderr
    result = run(['pg_ctl', '-D', str(root / 'data'), '-l', str(root / 'log'), '-o', f'-k {root} -p 55441 -h ""', 'start'])
    assert result.returncode == 0, result.stderr

    def sql(statement, fails=False):
        result = run(['psql', '-h', str(root), '-p', '55441', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-At'], input=statement)
        assert bool(result.returncode) == fails, result.stderr or result.stdout
        return result.stderr if fails else result.stdout.strip()

    def account(identity):
        return f"set role authenticated; set request.jwt.claim.sub='{identity}'; "

    def save(identity, match, home=2, away=1, advancing='null'):
        return account(identity) + f"select count(*) from public.save_match_prediction('{match}',{home},{away},{advancing},'{identity}');"

    def match(name, offset, status='pending'):
        sql(f"""insert into public.matches(id,date,time,status) select '{name}',
            to_char((clock_timestamp()+interval '{offset}') at time zone 'America/Bogota','YYYY-MM-DD'),
            to_char((clock_timestamp()+interval '{offset}') at time zone 'America/Bogota','HH24:MI:SS.US'),'{status}';""")

    try:
        sql(f"""create role anon; create role authenticated; create role service_role;
            create schema auth; create table auth.users(id uuid primary key);
            create function auth.uid() returns uuid language sql stable as $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
            grant usage on schema auth to authenticated,anon;
            insert into auth.users values ('{PAID}'),('{FREE}');
            create table public.users(id uuid primary key,auth_id uuid unique,predictions integer default 0);
            insert into public.users(id,auth_id) select id,id from auth.users;
            create table public.matches(id text primary key,date text,time text,status text,deadline timestamptz,
                home_team text default 'AAA',away_team text default 'BBB',is_knockout boolean default false,
                prob_home numeric,prob_draw numeric,prob_away numeric);
            create table public.predictions(id bigserial primary key,match_id text references public.matches,
                user_id uuid references public.users,home_score int,away_score int,predicted_advancing_team text,
                points_earned int default 0,unique(match_id,user_id));
            alter table public.matches enable row level security;
            create policy matches_read on public.matches for select to authenticated using(true);
            alter table public.predictions enable row level security;
            grant select,insert,update,delete on public.predictions to authenticated;
            grant usage on sequence public.predictions_id_seq to authenticated;
            create policy predictions_read on public.predictions for select to authenticated using(user_id=auth.uid());
            create policy legacy_insert on public.predictions for insert to authenticated with check(
                user_id=auth.uid() and exists(select 1 from public.matches m where m.id=match_id and now()<m.deadline));
            create policy legacy_update on public.predictions for update to authenticated using(user_id=auth.uid()) with check(
                exists(select 1 from public.matches m where m.id=match_id and now()<m.deadline));""")
        for name in ['202611290001_plus_access.sql', '202611290002_protect_plus_probabilities.sql', '202612030001_plus_prediction_deadlines.sql']:
            sql((ROOT / 'supabase/migrations' / name).read_text())
        sql("""create function public.update_user_predictions_count() returns trigger language plpgsql as $$
            begin
                update users u set predictions=(select count(*) from predictions p where p.user_id=u.id)
                where u.id=coalesce(new.user_id,old.user_id);
                return coalesce(new,old);
            end $$;
            create trigger trigger_update_predictions_count after insert or update or delete on public.predictions
            for each row execute function public.update_user_predictions_count();""")
        match('legacy_trigger', '60 minutes')
        error = sql(save(FREE, 'legacy_trigger'), True)
        assert 'relation "users" does not exist' in error, error
        assert sql('select count(*) from public.predictions;') == '0'
        sql((ROOT / 'supabase/migrations/202612030002_prediction_count_schema.sql').read_text())
        sql(f"insert into public.plus_access values('{PAID}',clock_timestamp()+interval '1 day',false);")
        match('future', '60 minutes')
        assert sql(save(FREE, 'future')).endswith('1')
        assert sql(save(FREE, 'future', 3, 0)).endswith('1')
        assert sql('select count(*) from public.predictions;') == '1'
        assert sql("select predictions from public.users where id='"+FREE+"';") == '1'
        sql(account(FREE)+"select * from public.save_match_prediction('future',9,9,null,'"+FREE+"',true);", True)
        assert sql("select home_score from public.predictions where match_id='future';") == '3'
        match('counter_delete', '60 minutes')
        assert sql(save(FREE, 'counter_delete')).endswith('1')
        assert sql("select predictions from public.users where id='"+FREE+"';") == '2'
        sql("set request.jwt.claim.sub='"+FREE+"'; delete from public.predictions where match_id='counter_delete';")
        assert sql("select predictions from public.users where id='"+FREE+"';") == '1'
        match('extension', '10 minutes')
        sql(save(FREE, 'extension'), True)
        assert sql(save(PAID, 'extension')).endswith('1')
        sql(f"update public.plus_access set revoked=true where auth_user_id='{PAID}';")
        sql(save(PAID, 'extension'), True)
        assert sql("select home_score from public.predictions where match_id='extension';") == '2'
        sql(f"update public.plus_access set revoked=false,expires_at=clock_timestamp()-interval '1 second' where auth_user_id='{PAID}';")
        sql(save(PAID, 'extension'), True)
        sql(f"update public.plus_access set expires_at=clock_timestamp()+interval '1 day' where auth_user_id='{PAID}';")
        match('started', '-1 second')
        match('finished', '1 hour', 'finished')
        for name in ['started', 'finished']:
            sql(save(PAID, name), True)
            sql(save(FREE, name), True)
        match('free_boundary', '30 minutes')
        sql(save(FREE, 'free_boundary'), True)
        sql(save(PAID, 'future', -1), True)
        sql(save(PAID, 'future', advancing="'home'"), True)
        sql("update public.matches set is_knockout=true where id='future';")
        assert sql(save(PAID, 'future', advancing="'home'")).endswith('1')
        assert sql(save(PAID, 'future', advancing='null')).endswith('1')
        assert sql("select predicted_advancing_team is null from public.predictions where user_id='"+PAID+"' and match_id='future';") == 't'
        sql("set role anon; select * from public.save_match_prediction('future',1,0,null,'00000000-0000-0000-0000-000000000002');", True)
        sql(account(PAID)+"select public.check_match_prediction_window('future','"+FREE+"');", True)
        sql(account(FREE)+"select * from public.save_match_prediction('future',1,0,null,'"+PAID+"');", True)
        sql('create policy permissive_test on public.predictions for all to authenticated using(true) with check(true);')
        sql(account(FREE)+f"insert into public.predictions(match_id,user_id,home_score,away_score) values('extension','{FREE}',1,0);", True)
        sql(account(FREE)+f"insert into public.predictions(match_id,user_id,home_score,away_score) values('future','{PAID}',1,0);", True)
        sql(account(PAID)+"update public.predictions set home_score=9 where user_id='"+FREE+"';", True)
        sql(account(FREE)+"update public.predictions set match_id='extension' where match_id='future';", True)
        sql(account(PAID)+"delete from public.predictions where match_id='started';")
        sql(f"begin; update public.plus_access set expires_at=clock_timestamp()+interval '0.2 seconds' where auth_user_id='{PAID}'; "+account(PAID)+"select pg_sleep(0.3); select * from public.save_match_prediction('extension',1,0,null,'00000000-0000-0000-0000-000000000001');", True)
        match('reschedule', '10 minutes')
        sql(save(FREE, 'reschedule'), True)
        sql("update public.matches set date=to_char((clock_timestamp()+interval '1 hour') at time zone 'America/Bogota','YYYY-MM-DD'),time=to_char((clock_timestamp()+interval '1 hour') at time zone 'America/Bogota','HH24:MI:SS.US') where id='reschedule';")
        assert sql(save(FREE, 'reschedule')).endswith('1')
        sql("update public.matches set date=to_char((clock_timestamp()-interval '1 minute') at time zone 'America/Bogota','YYYY-MM-DD'),time=to_char((clock_timestamp()-interval '1 minute') at time zone 'America/Bogota','HH24:MI:SS.US') where id='reschedule';")
        sql(save(FREE, 'reschedule', 9, 9), True)
        sql(account(FREE)+"update public.predictions set home_score=9 where match_id='reschedule';", True)
        sql(account(FREE)+"delete from public.predictions where match_id='reschedule';", True)
        assert sql("select home_score from public.predictions where match_id='reschedule';") == '2'
        sql("set timezone='Pacific/Auckland'; update public.matches set date='2026-12-04',time='00:10:00' where id='future';")
        assert sql("select kickoff_at=timestamp with time zone '2026-12-04 05:10:00+00' and deadline=timestamp with time zone '2026-12-04 04:40:00+00' from public.matches where id='future';") == 't'
        sql(account(FREE)+'select prob_home from public.matches_public;', True)
        print('PASS: legacy trigger regression, prediction count, free/Plus windows, expiry/revocation, ownership, direct writes, legacy RLS, UTC, offline arrival and existing predictions')
    finally:
        run(['pg_ctl', '-D', str(root / 'data'), '-m', 'immediate', 'stop'])
