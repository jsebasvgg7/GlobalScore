import subprocess,tempfile,pathlib,shutil
root=pathlib.Path(tempfile.mkdtemp(prefix='globalscore-plus-test-'))
def run(a,**k): return subprocess.run(a,text=True,capture_output=True,**k)
r=run(['initdb','-D',str(root/'data'),'-A','trust','--no-locale']); assert r.returncode==0,r.stderr
r=run(['pg_ctl','-D',str(root/'data'),'-l',str(root/'log'),'-o',f'-k {root} -p 55439 -h ""','start']); assert r.returncode==0,r.stderr

def sql(s,fail=False):
 r=run(['psql','-h',str(root),'-p','55439','-d','postgres','-v','ON_ERROR_STOP=1','-At'],input=s)
 assert bool(r.returncode)==fail, r.stderr or r.stdout
 return r.stdout.strip()
try:
 sql("""create role anon; create role authenticated; create role service_role;
 create schema auth; create table auth.users(id uuid primary key);
 create function auth.uid() returns uuid language sql stable as $$select nullif(current_setting('request.jwt.claim.sub',true),'')::uuid$$;
 grant usage on schema auth to authenticated;
 create table public.matches(id uuid,status text,prob_home numeric,prob_draw numeric,prob_away numeric);
 insert into auth.users values ('00000000-0000-0000-0000-000000000001'),('00000000-0000-0000-0000-000000000002');
 insert into public.matches values ('00000000-0000-0000-0000-000000000003','pending',50,25,25);""")
 sql(pathlib.Path('supabase/migrations/202611290001_plus_access.sql').read_text())
 sql('''grant select on public.matches to anon, authenticated;
 grant select(prob_home) on public.matches to authenticated;
 alter table public.matches enable row level security;
 create policy matches_pending on public.matches for select to authenticated using(status='pending');
 insert into public.matches values ('00000000-0000-0000-0000-000000000004','finished',60,20,20);
 create table public.predictions(id int primary key,match_id uuid,home_score int,away_score int);
 grant insert,select on public.predictions to authenticated;''')
 sql(pathlib.Path('supabase/migrations/202611290002_protect_plus_probabilities.sql').read_text())
 a="set role authenticated; set request.jwt.claim.sub='00000000-0000-0000-0000-000000000001'; "
 assert sql(a+'select count(*) from public.get_my_plus_access();').endswith('0')
 sql(a+'select * from public.get_my_plus_probabilities();',True)
 sql(a+"insert into public.plus_access values ('00000000-0000-0000-0000-000000000001',now()+interval '1 day',false);",True)
 sql("insert into public.plus_access select id,now()+interval '1 day',false from auth.users;")
 assert sql(a+'select count(*) from public.plus_access;').endswith('1')
 # Even a Plus client cannot bypass the RPC through raw tables or a wildcard.
 sql(a+'select prob_home from public.matches;',True)
 sql(a+'select * from public.matches;',True)
 sql(a+'select prob_home from public.matches_public;',True)
 assert sql(a+'select count(*) from public.matches_public;').endswith('1')
 assert sql(a+'select count(id) from public.matches;').endswith('1')
 sql(a+"insert into public.predictions values (1,'00000000-0000-0000-0000-000000000003',2,1);")
 assert sql(a+'select count(*) from public.predictions;').endswith('1')
 sql('set role anon; select prob_home from public.matches;',True)
 assert sql(a+'select count(*) from public.get_my_plus_probabilities();').endswith('1')
 sql("update public.plus_access set revoked=true;")
 sql(a+'select * from public.get_my_plus_probabilities();',True)
 sql("update public.plus_access set revoked=false,expires_at=now()-interval '1 second';")
 sql(a+'select * from public.get_my_plus_probabilities();',True)
 sql(a+"insert into public.predictions values (2,'00000000-0000-0000-0000-000000000003',1,0);")
 sql('set role anon; select * from public.get_my_plus_access();',True)
 print('PASS: migration, no access, active, revoked, expired, client write denied, own-row isolation, anonymous denied; raw probability reads denied; safe-view RLS retained; score entry unaffected')
finally:
 run(['pg_ctl','-D',str(root/'data'),'stop','-m','fast'])
 shutil.rmtree(root, ignore_errors=True)
