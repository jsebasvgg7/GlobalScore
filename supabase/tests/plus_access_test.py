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
 # Profile styles share the same entitlement and never accept a target account ID.
 sql("""create table public.users(id uuid primary key,auth_id uuid references auth.users(id),points int default 10);
 insert into public.users(id,auth_id) values
 ('00000000-0000-0000-0000-000000000011','00000000-0000-0000-0000-000000000001'),
 ('00000000-0000-0000-0000-000000000012','00000000-0000-0000-0000-000000000002');""")
 sql(pathlib.Path('supabase/migrations/202611290003_plus_profile_styles.sql').read_text())
 b="set role authenticated; set request.jwt.claim.sub='00000000-0000-0000-0000-000000000002'; "
 public="select * from public.get_plus_profile_styles(array['00000000-0000-0000-0000-000000000011','00000000-0000-0000-0000-000000000012']::uuid[]);"
 save="select public.set_my_plus_profile_style('blue','rose',true,true);"
 sql(a+save,True)
 sql("update public.plus_access set expires_at=now()+interval '1 day' where auth_user_id='00000000-0000-0000-0000-000000000001';")
 assert 'violet' in sql(a+'select * from public.get_my_plus_profile_style();')
 sql(a+"select public.set_my_plus_profile_style('invalid','rose',true,true);",True)
 sql(a+"select public.set_my_plus_profile_style(null,'rose',true,true);",True)
 sql(a+save)
 visible=sql(b+public)
 assert 'blue|rose|t|t' in visible and '00000000-0000-0000-0000-000000000011' in visible
 assert '00000000-0000-0000-0000-000000000012' not in visible
 assert 'violet' in sql(b+'select * from public.get_my_plus_profile_style();')
 sql(b+save,True)
 sql(a+"insert into public.plus_profile_styles(auth_user_id) values('00000000-0000-0000-0000-000000000002');",True)
 sql(a+'select * from public.plus_profile_styles;',True)
 sql('set role anon; '+public,True)
 sql('set role anon; select * from public.get_my_plus_profile_style();',True)
 sql("update public.plus_access set revoked=true where auth_user_id='00000000-0000-0000-0000-000000000001';")
 assert 'blue' not in sql(b+public)
 sql(a+save,True)
 assert 'blue|rose' in sql(a+'select * from public.get_my_plus_profile_style();')
 sql("update public.plus_access set revoked=false,expires_at=now()-interval '1 second';")
 assert 'blue' not in sql(b+public)
 sql("update public.plus_access set expires_at=now()+interval '1 day' where auth_user_id='00000000-0000-0000-0000-000000000001';")
 assert 'blue|rose' in sql(b+public)
 sql(a+"select public.set_my_plus_profile_style('green','gold',false,false);")
 assert 'green|gold|f|f' in sql(b+public)
 assert sql('select sum(points) from public.users;')=='20'
 sql("alter table public.users add column is_admin boolean default false;")
 sql(pathlib.Path('supabase/migrations/202611290004_admin_plus.sql').read_text())
 sql(b+"select public.admin_plus_accounts();",True)
 sql(b+"select public.admin_grant_plus((select id from public.users limit 1),1,false,'prize',false);",True)
 sql("update public.users set is_admin=true where auth_id='00000000-0000-0000-0000-000000000001';")
 assert '9999' in sql(a+'select * from public.get_my_plus_access();')
 assert 'accounts' in sql(a+'select public.admin_plus_accounts();')
 target=sql("select id from public.users where auth_id='00000000-0000-0000-0000-000000000002';")
 sql(a+f"select public.admin_grant_plus('{target}',1,false,'First place',false);")
 assert sql(b+'select count(*) from public.get_my_plus_access();').endswith('1')
 sql(a+f"select public.admin_grant_plus('{target}',1,true,'Testing',false);")
 assert '9999' in sql(b+'select * from public.get_my_plus_access();')
 sql(a+f"select public.admin_grant_plus('{target}',1,false,'End testing',true);")
 assert sql(b+'select count(*) from public.get_my_plus_access();').endswith('0')
 assert sql('select sum(amount) from public.plus_grant_history;')=='0.00'
 print('PASS: Plus access and style migrations; ownership, palette validation, expired/revoked accounts, retained preferences, normal score entry and ranking points')
finally:
 run(['pg_ctl','-D',str(root/'data'),'stop','-m','fast'])
 shutil.rmtree(root, ignore_errors=True)
