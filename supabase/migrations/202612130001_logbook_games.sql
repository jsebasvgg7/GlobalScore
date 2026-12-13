begin;

alter table public.libreta_teams
  drop constraint libreta_teams_game_check,
  add constraint libreta_teams_game_check
    check (game in ('FIFA', 'FC Mobile', 'EA FC', 'PES', 'eFootball', 'DLS', 'Otro'));

commit;
