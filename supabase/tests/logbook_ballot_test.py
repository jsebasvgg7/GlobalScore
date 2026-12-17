from pathlib import Path
import subprocess
import tempfile
from uuid import UUID
from concurrent.futures import ThreadPoolExecutor

root = Path(__file__).resolve().parents[2]
checks = 0

def uid(number):
    return str(UUID(int=number))

with tempfile.TemporaryDirectory(prefix='globalscore-ballot-') as directory:
    work = Path(directory)

    def run(args, **kwargs):
        return subprocess.run(args, text=True, capture_output=True, **kwargs)

    def sql(statement, error=None):
        global checks
        result = run(['psql', '-h', directory, '-p', '55439', '-d', 'postgres', '-v', 'ON_ERROR_STOP=1', '-Atq'], input=statement)
        if error:
            assert result.returncode and error in result.stderr, result.stderr or result.stdout
        else:
            assert result.returncode == 0, result.stderr
        checks += 1
        return result.stdout.strip()

    def as_user(number, statement, error=None):
        return sql(f"set role authenticated; set request.auth_id='{uid(number)}'; " + statement, error)

    def nominate(user, player, selected=True, error=None):
        return as_user(user, f"select public.libreta_ballot_nominate('{uid(30)}','{uid(player)}',{str(selected).lower()});", error)

    def revision():
        return sql(f"select ballon_dor->>'revision' from public.libreta_rooms where id='{uid(30)}';")

    def vote(user, player, version=None, error=None):
        version = revision() if version is None else version
        return as_user(user, f"select public.libreta_ballot_vote('{uid(30)}','{uid(player)}',{version});", error)

    initialized = run(['initdb', '-D', str(work / 'data'), '-A', 'trust', '--no-locale', '-E', 'UTF8'])
    assert initialized.returncode == 0, initialized.stderr
    started = run(['pg_ctl', '-D', str(work / 'data'), '-l', str(work / 'log'), '-o', f'-k {directory} -p 55439 -h ""', 'start'])
    assert started.returncode == 0, started.stderr
    try:
        sql((root / 'supabase/tests/fixtures/logbook_rooms.sql').read_text())
        migration = (root / 'supabase/migrations/202612170001_logbook_ballon_dor.sql').read_text()
        sql(migration)
        sql(migration)
        sql(f"""
            insert into users values ('{uid(1)}','{uid(1)}','Uno'), ('{uid(2)}','{uid(2)}','Dos'), ('{uid(3)}','{uid(3)}','Ajeno');
            insert into libreta_teams(id,user_id) values ('{uid(10)}','{uid(1)}'), ('{uid(20)}','{uid(2)}');
            insert into libreta_rooms(id,code,status,created_by) values ('{uid(30)}','TEST01','active','{uid(1)}');
            insert into libreta_room_members(room_id,user_id,team_id) values ('{uid(30)}','{uid(1)}','{uid(10)}'), ('{uid(30)}','{uid(2)}','{uid(20)}');
        """)
        for team, start in [(10, 100), (20, 200)]:
            for n in range(6):
                sql(f"insert into libreta_players(id,team_id,name,shirt_number) values ('{uid(start+n)}','{uid(team)}','Jugador {start+n}',{n+1});")
        nominate(3, 100, error='Sin acceso')
        nominate(1, 200, error='Jugador no válido')
        vote(1, 100, error='Ambos deben elegir')
        assert as_user(3, f"select public.libreta_ballot_for_team('{uid(10)}') is null;") == 't'
        sql(f"set role anon; select public.libreta_ballot_vote('{uid(30)}','{uid(100)}',0);", 'permission denied')
        sql(f"set role authenticated; select public.libreta_ballot_vote('{uid(30)}','{uid(100)}',0);", 'Sin acceso')
        as_user(1, "update public.libreta_rooms set ballon_dor='{}';", 'permission denied')
        for n in range(5):
            nominate(1, 100+n)
        before = revision()
        nominate(1, 100)
        assert revision() == before
        nominate(1, 105, error='Ya tienes cinco candidatos')
        for n in range(4):
            nominate(2, 200+n)
        vote(1, 100, error='Ambos deben elegir')
        nominate(2, 204)
        vote(1, 105, error='Jugador no válido')
        vote(1, 100)
        vote(2, 200)
        assert sql(f"select ballon_dor->'winner' = 'null'::jsonb from libreta_rooms where id='{uid(30)}';") == 't'
        old = revision()
        nominate(1, 104, False)
        assert sql(f"select ballon_dor->'votes' = '{{}}'::jsonb from libreta_rooms where id='{uid(30)}';") == 't'
        nominate(1, 105)
        vote(2, 100, old, error='Los candidatos cambiaron')
        vote(2, 100)
        sql(f"delete from public.libreta_players where id='{uid(105)}';")
        assert sql(f"select jsonb_array_length(ballon_dor->'candidates'->'{uid(1)}'), ballon_dor->'votes' = '{{}}'::jsonb from libreta_rooms where id='{uid(30)}';") == '4|t'
        nominate(1, 104)
        version = revision()
        with ThreadPoolExecutor(max_workers=2) as pool:
            list(pool.map(lambda user: vote(user, 100, version), [1, 2]))
        assert sql(f"select ballon_dor->'winner'->>'user_id' from libreta_rooms where id='{uid(30)}';") == uid(1)
        vote(1, 100, error='ya fue coronado')
        nominate(1, 100, False, error='ya fue coronado')
        sql(f"delete from public.libreta_players where id='{uid(100)}';")
        as_user(2, f"select public.libreta_room_finish('{uid(30)}');")
        assert sql(f"select final_points->>'{uid(1)}', final_points->>'{uid(2)}', winner_user_id from libreta_rooms where id='{uid(30)}';") == f'1|0|{uid(1)}'
        as_user(1, f"select public.libreta_room_finish('{uid(30)}');", 'no está en juego')
        assert as_user(1, "select public.libreta_room_list()->0->>'my_points';") == '1'
        frozen = as_user(1, f"select public.libreta_room_get('{uid(30)}');")
        sql('delete from public.libreta_players; delete from public.libreta_teams;')
        assert as_user(1, f"select public.libreta_room_get('{uid(30)}');") == frozen
        nominate(1, 100, error='La sala ya terminó')
        sql(f"""
            insert into libreta_teams(id,user_id) values ('{uid(10)}','{uid(1)}'), ('{uid(20)}','{uid(2)}');
            insert into libreta_rooms(id,code,status,created_by,ballon_dor)
              values ('{uid(31)}','TEST02','active','{uid(1)}',jsonb_build_object('winner', jsonb_build_object('user_id','{uid(2)}'))),
                     ('{uid(32)}','TEST03','active','{uid(1)}', '{{"candidates":{{}},"votes":{{}},"revision":0,"winner":null}}');
            insert into libreta_room_members(room_id,user_id,team_id)
              select room, member, team from (values ('{uid(31)}'::uuid), ('{uid(32)}'::uuid)) r(room)
              cross join (values ('{uid(1)}'::uuid,'{uid(10)}'::uuid), ('{uid(2)}'::uuid,'{uid(20)}'::uuid)) m(member,team);
        """)
        as_user(1, f"select public.libreta_room_finish('{uid(31)}');")
        assert sql(f"select final_points->>'{uid(1)}', final_points->>'{uid(2)}', winner_user_id from libreta_rooms where id='{uid(31)}';") == f'0|1|{uid(2)}'
        as_user(1, f"select public.libreta_room_finish('{uid(32)}');")
        assert sql(f"select final_points->>'{uid(1)}', final_points->>'{uid(2)}', winner_user_id is null from libreta_rooms where id='{uid(32)}';") == '0|0|t'
        print(f'PASS: {checks} SQL checks; permissions, five candidates, revisions, conflicting/concurrent votes, unique award and frozen final score')
    finally:
        run(['pg_ctl', '-D', str(work / 'data'), '-m', 'immediate', 'stop'])
