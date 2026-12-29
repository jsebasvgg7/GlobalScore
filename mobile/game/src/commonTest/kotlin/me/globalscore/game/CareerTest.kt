package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.career.*
import me.globalscore.game.domain.*

class CareerTest {
    private fun season(seed: Int = 42) = CareerRules.create("Mi Club", CareerRules.colors[0], seed)
    @Test fun playerGrowsToPotentialThenDeclinesWithAgeAndAttributes() {
        val base = season().prepared.team.players.first { it.position == Position.ATT }
        val youth = base.copy(birthDate = "2004-08-20", currentRating = 68, projection = 71)
        val yearTwo = CareerRules.agePlayer(youth, CareerDate(2027, 8, 21))
        val capped = CareerRules.agePlayer(yearTwo, CareerDate(2028, 8, 21))
        assertEquals(70, yearTwo.rating)
        assertEquals(youth.attack + 2, yearTwo.attack)
        assertEquals(71, capped.rating)
        assertEquals(71, CareerRules.agePlayer(capped, CareerDate(2034, 8, 19)).rating)
        val declining = CareerRules.agePlayer(capped, CareerDate(2034, 8, 20))
        assertEquals(70, declining.rating)
        assertEquals(capped.attack - 1, declining.attack)
        assertEquals(69, CareerRules.agePlayer(declining, CareerDate(2035, 8, 21)).rating)
        assertEquals(68, CareerRules.agePlayer(declining, CareerDate(2036, 8, 21)).rating)
        assertEquals(67, CareerRules.agePlayer(declining, CareerDate(2039, 8, 21)).rating)
        assertEquals(base, CareerRules.agePlayer(base, CareerDate(2039, 8, 21)))
    }

    @Test fun careerKeepsTheSameClubAndEndsAfterTenSeasons() {
        val original = season()
        val squad = original.prepared.exchange(original.prepared.lineup[1], original.prepared.lineup[2])
            .copy(formation = Formation.F131, tactic = Tactic.OFFENSIVE)
        val first = original.copy(prepared = squad)
        var book = CareerBook(listOf(first), first.id)
        fun complete(season: Season) = season.copy(round = season.totalRounds,
            results = season.fixtures.map { Result(it.id, 2, 1) })

        assertFailsWith<IllegalArgumentException> { CareerRules.nextSeason(book) }
        repeat(CareerRules.maxSeasons - 1) { transition ->
            val previous = complete(assertNotNull(book.selected))
            book = CareerRules.nextSeason(book.update(previous))
            val next = assertNotNull(book.selected)
            assertEquals(transition + 2, next.seasonNumber)
            assertEquals(first.id, next.careerId)
            assertEquals(first.userClub.squad.team.name, next.userClub.squad.team.name)
            assertEquals(squad.lineup, next.prepared.lineup)
            assertEquals(squad.playerOrder, next.prepared.playerOrder)
            assertEquals(squad.formation, next.prepared.formation)
            assertEquals(squad.tactic, next.prepared.tactic)
            assertEquals(previous.prepared.team.players.map { it.birthDate }, next.prepared.team.players.map { it.birthDate })
            assertEquals(0, next.round)
            assertTrue(next.results.isEmpty())
            assertEquals(previous, book.seasons.first { it.id == previous.id })
            assertFalse(book.copy(selectedId = previous.id).canAdvanceSeason)
            book = CareerCodec.decode(CareerCodec.encode(book))
            assertEquals(next, book.selected)
        }
        val tenth = complete(assertNotNull(book.selected))
        book = book.update(tenth)
        assertEquals(listOf(first.careerId), book.careers.keys.toList())
        assertEquals((10 downTo 1).toList(), book.careers.getValue(first.careerId).map { it.seasonNumber })
        assertEquals("35/36", tenth.seasonLabel)
        assertEquals(2035, CareerCalendar.date(tenth, tenth.fixtures.first()).year)
        assertFalse(book.canAdvanceSeason)
        assertFailsWith<IllegalArgumentException> { CareerRules.nextSeason(book) }
    }

    @Test fun matchTacticsAndSubstitutionSurviveReloadWithoutChangingTeam() {
        val initial = season()
        val started = CareerRules.startMatch(initial, quick = false)
        val active = MatchEngine.advance(assertNotNull(started.active))
        val outgoing = active.home.lineup[1]
        val incoming = active.home.bench.first { it.position != Position.GK }.id
        val adjusted = MatchEngine.substitute(active, 1, incoming)
        val match = adjusted.copy(home = adjusted.home.copy(formation = Formation.F131, tactic = Tactic.OFFENSIVE))
        val saved = CareerRules.recordMatchState(started, match)
        val reopened = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(saved), saved.id))).selected)

        assertEquals(initial.prepared, reopened.prepared)
        val resumed = assertNotNull(reopened.active)
        assertEquals(incoming, resumed.home.lineup[1])
        assertEquals(Formation.F131, resumed.home.formation)
        assertEquals(Tactic.OFFENSIVE, resumed.home.tactic)
        assertEquals(1, resumed.home.changes)
        assertTrue(outgoing in resumed.home.retired)

        val finished = MatchEngine.finish(resumed)
        val settled = CareerRules.completeRound(CareerRules.recordMatchState(reopened, finished), reopened.round, finished)
        val nextMatch = assertNotNull(CareerRules.startMatch(settled, quick = false).active)
        assertEquals(initial.prepared, settled.prepared)
        assertEquals(settled.prepared, nextMatch.home)
    }

    @Test fun kopaSchedulesSixBalancedMatchesAndSeedsBothKnockoutPaths() {
        val base = season()
        val clubs = (0..23).map { id -> base.clubs[id % 14].copy(id = id) }
        val draw = (0..23).toList()
        var tournament = CareerKopa(clubs, draw, 26)
        assertEquals(24, listOf("spain", "anglo", "germa", "calcio", "jogo").sumOf(CareerKopa.Companion::quota))
        assertEquals(4, CareerKopa.quota("jogo"))
        val leagueRounds = tournament.rounds()
        assertEquals(6, leagueRounds.size)
        leagueRounds.forEach { round ->
            assertEquals(draw, round.fixtures.flatMap { listOf(it.home, it.away) }.sorted())
        }
        val league = leagueRounds.flatMap { it.fixtures }
        for (club in draw) {
            val home = league.filter { it.home == club }
            val away = league.filter { it.away == club }
            assertEquals(3, home.size)
            assertEquals(3, away.size)
            assertEquals(6, (home.map { it.away } + away.map { it.home }).distinct().size)
        }
        tournament = tournament.copy(results = league.map { CupResult(Result(it.id, 1, 1)) })
        val eight = assertNotNull(tournament.pending)
        assertEquals(6, eight.index)
        assertEquals((0..15).toList(), eight.fixtures.flatMap { listOf(it.home, it.away) }.sorted())
        assertEquals(listOf(0 to 15, 7 to 8, 3 to 12, 4 to 11, 1 to 14, 6 to 9, 2 to 13, 5 to 10),
            eight.fixtures.map { it.home to it.away })
        while (tournament.pending != null) {
            val round = assertNotNull(tournament.pending)
            tournament = tournament.copy(results = tournament.results + round.fixtures.map { CareerCup.result(it, 2, 0) })
        }
        assertEquals(87, tournament.results.size)
        assertEquals(0, tournament.champion?.id)
        assertEquals(1, tournament.rounds().last().fixtures.single().away)
    }

    @Test fun kopaKnockoutsUseTheAggregateAndKeepASingleFinal() {
        val base = season()
        val clubs = (0..23).map { id -> base.clubs[id % 14].copy(id = id) }
        var tournament = CareerKopa(clubs, (0..23).toList(), base.totalRounds, parallel = true, twoLegs = true)
        tournament = tournament.copy(results = tournament.rounds().flatMap { it.fixtures }.map {
            CupResult(Result(it.id, 1, 1))
        })
        val first = requireNotNull(tournament.pending)
        assertEquals(1, first.fixtures.first().cupLeg)
        assertNull(requireNotNull(first.knockout).result(0, 0, 0).penaltiesWinner)
        tournament = tournament.copy(results = tournament.results + first.fixtures.indices.map {
            requireNotNull(first.knockout).result(it, 2, 0)
        })
        val second = requireNotNull(tournament.pending)
        assertEquals(2, second.fixtures.first().cupLeg)
        first.fixtures.zip(second.fixtures).forEach { (ida, vuelta) ->
            assertEquals(ida.home, vuelta.away)
            assertEquals(ida.away, vuelta.home)
            assertNotEquals(ida.id, vuelta.id)
        }
        assertNull(requireNotNull(second.knockout).result(0, 1, 0).penaltiesWinner)
        assertNotNull(requireNotNull(second.knockout).result(0, 2, 0).penaltiesWinner)
        val saved = base.copy(kopa = tournament)
        assertEquals(saved, CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(saved), saved.id))).selected)
        while (tournament.pending != null) {
            val round = requireNotNull(tournament.pending)
            tournament = tournament.copy(results = tournament.results + round.fixtures.indices.map {
                requireNotNull(round.knockout).result(it, 1, 0)
            })
        }
        assertEquals(101, tournament.results.size)
        assertNull(tournament.rounds().last().fixtures.single().cupLeg)
        assertNotNull(tournament.champion)
    }

    @Test fun kopaMatchAndTournamentRecoverFromCareerSave() {
        var current = season()
        repeat(current.totalRounds) {
            val started = CareerRules.startMatch(current, quick = true)
            current = CareerRules.completeRound(started, started.round, assertNotNull(started.active))
        }
        val tournament = CareerKopa((0..23).map { id -> current.clubs[id % 14].copy(id = id) }, (0..23).toList(), current.totalRounds)
        current = current.copy(kopa = tournament)
        assertTrue(current.leagueFinished)
        assertFalse(current.finished)
        val started = CareerRules.startMatch(current, quick = true)
        val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(started), started.id))).selected)
        assertEquals(started, restored)
        val match = assertNotNull(restored.active)
        assertTrue(match.finished)
        val completed = CareerRules.completeRound(restored, restored.round, match)
        assertEquals(current.results, completed.results)
        assertEquals(12, completed.kopa?.results?.size)
        assertEquals(1, completed.next?.kopaStage)
    }

    @Test fun cupFinishesAlongsideLeagueAndSurvivesAnActiveMatchSave() {
        val original = season()
        val originalCup = CareerCup((1..13).toList().let { it.take(2) + 0 + it.drop(2) })
        var current = original.copy(cup = originalCup)
        var playedCupMatch = false
        while (!current.finished) {
            val fixture = assertNotNull(current.next)
            val started = CareerRules.startMatch(current, quick = false)
            val restored = assertNotNull(CareerCodec.decode(
                CareerCodec.encode(CareerBook(listOf(started), started.id))
            ).selected)
            assertEquals(started, restored)
            val finished = MatchEngine.finish(assertNotNull(restored.active))
            val completed = CareerRules.completeRound(restored.copy(active = finished), restored.round, finished)
            if (fixture.cupStage != null) {
                playedCupMatch = true
                assertEquals(current.results, completed.results)
                assertEquals(current.round, completed.round)
            }
            current = completed
        }
        assertTrue(playedCupMatch)
        assertEquals(listOf(6, 4, 2, 1), current.cupRounds.map { it.results.size })
        assertNotNull(current.cup?.champion(current.seed))
        assertEquals(original.fixtures, current.fixtures)
        assertTrue(CareerRules.standings(current).all { it.played == 13 })
        assertNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(original), original.id))).selected?.cup)
    }

    @Test fun twoLegCupKeepsScoresSeparateAndDecidesTheTieOnAggregate() {
        val initial = season().copy(cup = CareerCup(listOf(1, 2, 0) + (3..13), twoLegs = true))
        val cup = assertNotNull(initial.cup)
        val (first, second) = cup.rounds(initial.seed)
        val opening = first.fixtures.first()
        val closing = second.fixtures.first()
        assertEquals(opening.home to opening.away, closing.away to closing.home)
        assertNotEquals(opening.id, closing.id)
        assertEquals(listOf(1, 2), listOf(opening.cupLeg, closing.cupLeg))

        val firstScores = first.fixtures.mapIndexed { slot, _ -> first.result(slot, 2, 0) }
        val half = cup.copy(results = firstScores)
        val returnRound = half.rounds(initial.seed).last()
        assertTrue(firstScores.all { it.penaltiesWinner == null })
        val awayWinsOnAggregate = returnRound.result(0, 1, 0)
        assertNull(awayWinsOnAggregate.penaltiesWinner)
        val aggregateTie = returnRound.result(0, 2, 0)
        assertNotNull(aggregateTie.penaltiesWinner)
        assertNull(first.result(0, 1, 1).penaltiesWinner)
        val otherReturns = returnRound.fixtures.drop(1).mapIndexed { slot, _ -> returnRound.result(slot + 1, 1, 0) }
        val decided = half.copy(results = firstScores + awayWinsOnAggregate + otherReturns).rounds(initial.seed)
        assertEquals(opening.home, decided[1].winner(0))
        assertTrue(decided[2].fixtures.any { it.involvesUser })
    }

    @Test fun twoLegCupAdvancesAndCanResumeTheReturnLeg() {
        var current = season().copy(cup = CareerCup(listOf(1, 2, 0) + (3..13), twoLegs = true, interleaved = true))
        val playedLegs = mutableListOf<Int>()
        var leagueBetweenLegs = false
        while (!current.finished) {
            val fixture = assertNotNull(current.next)
            val started = CareerRules.startMatch(current, quick = fixture.cupStage != null)
            val restored = assertNotNull(CareerCodec.decode(
                CareerCodec.encode(CareerBook(listOf(started), started.id))
            ).selected)
            assertEquals(started, restored)
            val saved = assertNotNull(restored.active)
            if (fixture.cupStage != null) assertTrue(saved.finished)
            val end = MatchEngine.finish(saved)
            current = CareerRules.completeRound(restored.copy(active = end), restored.round, end)
            if (playedLegs == listOf(1) && fixture.cupStage == null && fixture.kopaStage == null) {
                leagueBetweenLegs = true
            }
            if (fixture.cupStage == 0) {
                if (fixture.cupLeg == 2) assertTrue(leagueBetweenLegs)
                playedLegs += assertNotNull(fixture.cupLeg)
                assertEquals(restored.results, current.results)
                assertEquals(restored.round, current.round)
            }
        }
        assertEquals(listOf(1, 2), playedLegs)
        assertEquals(listOf(6, 6, 4, 4, 2, 2, 1), current.cupRounds.map { it.results.size })
        assertNull(current.cupRounds.last().fixtures.single().cupLeg)
        assertNotNull(current.cup?.champion(current.seed))
    }

    @Test fun onlyUnstartedLegacyCupsSwitchToTwoLegs() {
        val initial = season().copy(cup = CareerCup(listOf(1, 2, 0) + (3..13)))
        fun reloadLegacy(season: Season): Season {
            val text = CareerCodec.encode(CareerBook(listOf(season), season.id)).replace(",\"twoLegs\":false", "")
            return assertNotNull(CareerCodec.decode(text).selected)
        }
        val upgraded = reloadLegacy(initial)
        assertTrue(assertNotNull(upgraded.cup).twoLegs)
        assertEquals(initial.fixtures, upgraded.fixtures)
        var current = initial
        repeat(3) {
            val started = CareerRules.startMatch(current, quick = true)
            current = CareerRules.completeRound(started, started.round, assertNotNull(started.active))
        }
        val active = CareerRules.startMatch(current, quick = false)
        assertEquals(active, reloadLegacy(active))
        val finished = MatchEngine.finish(assertNotNull(active.active))
        val recorded = CareerRules.completeRound(active.copy(active = finished), active.round, finished)
        assertEquals(recorded, reloadLegacy(recorded))
    }

    @Test fun tiedCupMatchAlwaysProducesTheSameEligibleWinner() {
        val fixture = Fixture(3, 0, 2, 413, cupStage = 0)
        val result = CareerCup.result(fixture, 1, 1)
        assertTrue(result.winner(fixture) in listOf(0, 2))
        assertEquals(result, CareerCup.result(fixture, 1, 1))
        assertEquals(2, CareerCup.result(fixture, 0, 1).winner(fixture))
    }

    @Test fun calendarHasThirteenRoundsAndBalancedHomeFixtures() {
        repeat(100) { seed ->
            val season = season(seed)
            assertEquals(91, season.fixtures.size)
            assertEquals(91, season.fixtures.map { setOf(it.home, it.away) }.distinct().size)
            repeat(13) { round ->
                val games = season.fixtures.filter { it.round == round }
                assertEquals(7, games.size)
                assertEquals((0..13).toSet(), games.flatMap { listOf(it.home, it.away) }.toSet())
            }
            repeat(14) { club ->
                assertEquals(13, season.fixtures.count { it.home == club || it.away == club })
                assertTrue(season.fixtures.count { it.home == club } in 6..7)
            }
            assertEquals(season.fixtures, CareerRules.calendar(seed))
        }
    }
    @Test fun completeSeasonDoesNotDoubleCountAndRecoversEnergyBetweenFixtures() {
        var season = season()
        repeat(13) { round ->
            val final = MatchEngine.finish(MatchState(season.prepared, season.rival, requireNotNull(season.next).seed))
            season = season.copy(active = final)
            val next = CareerRules.completeRound(season, round, final)
            assertEquals(next, CareerRules.completeRound(next, round, final))
            assertEquals((round + 1) * 7, next.results.size)
            next.next?.let { fixture ->
                val days = CareerCalendar.daysBetween(
                    CareerCalendar.date(season, assertNotNull(season.next)),
                    CareerCalendar.date(next, fixture)
                )
                assertEquals(final.home.energy.mapValues { (_, energy) -> (energy + days * 6).coerceAtMost(100) },
                    next.prepared.energy)
                val started = CareerRules.startMatch(next, quick = false)
                assertEquals(next.prepared.energy, assertNotNull(started.active).home.energy)
            }
            assertEquals(0, next.prepared.changes)
            assertTrue(next.prepared.retired.isEmpty())
            assertEquals(next, CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(next), next.id))).selected)
            season = next
        }
        assertTrue(season.finished)
        assertNull(season.next)
        val table = CareerRules.standings(season)
        assertTrue(table.all { it.played == 13 })
        assertEquals(table.sumOf { it.goalsFor }, table.sumOf { it.goalsAgainst })
        assertEquals(table.sumOf { it.won }, table.sumOf { it.lost })
    }
    @Test fun standingsApplyPointsAndSharedRanks() {
        val initial = season()
        assertTrue(CareerRules.standings(initial).all { it.rank == 1 && it.points == 0 })
        val results = initial.fixtures.filter { it.round == 0 }.mapIndexed { index, f -> Result(f.id, if (index == 0) 2 else 0, 0) }
        val next = initial.copy(round = 1, results = results)
        val table = CareerRules.standings(next)
        assertEquals(3, table.first().points)
        assertEquals(2, table.first().difference)
        assertEquals(0, table.last().points)
        assertEquals(1, table.first().won)
        assertTrue(table.filter { it.points == 1 }.all { it.rank == 2 })
    }
    @Test fun interruptedMatchRoundTripsExactly() {
        val season = season()
        var match = MatchState(season.prepared, season.rival, requireNotNull(season.next).seed)
        repeat(4) { match = MatchEngine.advance(match) }
        val incoming = match.home.team.players.first { it.id !in match.home.lineup && it.position != Position.GK }.id
        match = MatchEngine.substitute(match, 1, incoming)
        val snapshot = CareerBook(listOf(season.copy(active = match)), season.id)
        val restored = CareerCodec.decode(CareerCodec.encode(snapshot))
        assertEquals(snapshot, restored)
        assertEquals(MatchEngine.finish(match), MatchEngine.finish(requireNotNull(restored.selected?.active)))
    }
    @Test fun invalidSaveOrEngineVersionCannotLoad() {
        assertFails { CareerCodec.decode("not json") }
        val encoded = CareerCodec.encode(CareerBook(listOf(season())))
        assertFailsWith<IncompatibleCareer> { CareerCodec.decode(encoded.replace("\"schema\":1", "\"schema\":999")) }
        assertFailsWith<IncompatibleCareer> { CareerCodec.decode(encoded.replace("\"engine\":${MatchEngine.VERSION}", "\"engine\":999")) }
        assertFails { season().copy(results = listOf(Result("not-a-fixture", 1, 0))) }
    }
    @Test fun userAwayResultIsStoredInFixtureOrder() {
        val initial = (0..100).map { season(it) }.first { it.next?.away == 0 }
        val end = MatchState(initial.prepared, initial.rival, requireNotNull(initial.next).seed,
            tick = 12, homeStats = Stats(2, 2, 2), awayStats = Stats(1, 1, 1), possessionSum = 6.0,
            events = listOf(MatchEvent(5, true, EventKind.GOAL), MatchEvent(10, true, EventKind.GOAL), MatchEvent(15, false, EventKind.GOAL)),
            rulesVersion = 4)
        val next = CareerRules.completeRound(initial.copy(active = end), 0, end)
        val result = next.results.first { it.fixtureId == initial.next?.id }
        assertEquals(1, result.homeGoals)
        assertEquals(2, result.awayGoals)
        assertEquals(3, CareerRules.standings(next).first { it.club.id == 0 }.points)
    }
    @Test fun multipleSeasonsAreRetained() {
        val first = season(1)
        val second = season(2)
        val book = CareerBook(listOf(first, second), second.id)
        assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        assertEquals(first, book.copy(selectedId = first.id).selected)
    }
    @Test fun automaticTeamsBothMakeLegalChangesWhenPlayersAreTired() {
        val s = season()
        fun tired(squad: Squad) = squad.copy(energy = squad.energy.mapValues { (id, _) ->
            if (id in squad.lineup && id != squad.lineup.first()) 60 else 100
        })
        val initial = MatchState(tired(s.clubs[1].squad), tired(s.clubs[2].squad), 99)
        val end = MatchEngine.finishAutomatic(initial)
        assertEquals(3, end.home.changes)
        assertEquals(3, end.away.changes)
        assertTrue(end.finished)
        assertEquals(end, MatchEngine.finishAutomatic(initial))
    }
}
