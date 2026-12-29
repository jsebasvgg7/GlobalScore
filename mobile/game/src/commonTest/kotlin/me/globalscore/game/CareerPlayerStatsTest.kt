package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.career.*
import me.globalscore.game.domain.*

class CareerPlayerStatsTest {
    private fun season(seed: Int) = CareerRules.create("Mi Club", CareerRules.colors.first(), seed)

    @Test fun oneNilCreditsOnlyOnceAfterConfirmationAndSurvivesSave() {
        val initial = (0..30).map(::season).first { it.next?.away == 0 }
        val (scorer, assistant) = initial.prepared.lineup.drop(1)
        val origin = assertNotNull(initial.next)
        val finished = MatchState(initial.prepared, initial.rival, origin.seed, tick = 12, homeStats = Stats(1, 1, 1),
            possessionSum = 6.0, events = listOf(MatchEvent(15, true, EventKind.GOAL,
                goalCredit = GoalCredit(scorer, assistant))))
        val pending = initial.copy(active = finished)
        val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(pending), pending.id))).selected)
        assertEquals(pending, restored)
        assertEquals(0, CareerPlayerStats.forSeason(restored).totals.values.sumOf { it.goals })
        val applied = CareerRules.completeRound(restored, 0, assertNotNull(restored.active))
        assertEquals(applied, CareerRules.completeRound(applied, 0, finished))
        val saved = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(applied), applied.id))).selected)
        assertEquals(0, saved.results.first { it.fixtureId == origin.id }.homeGoals)
        assertEquals(1, saved.results.first { it.fixtureId == origin.id }.awayGoals)
        val totals = CareerPlayerStats.forSeason(saved)
        assertEquals(PlayerSeasonTotals(1, 0), totals.totals[scorer])
        assertEquals(PlayerSeasonTotals(0, 1), totals.totals[assistant])
        assertEquals(0, totals.matchesWithoutCredits)
        assertEquals(1, totals.totals.values.sumOf { it.goals })
        assertEquals(1, totals.totals.values.sumOf { it.assists })
    }

    @Test fun oldMatchesKeepTheirScoreWithoutInventingCredits() {
        val initial = season(735)
        val origin = assertNotNull(initial.next)
        val finished = MatchState(initial.prepared, initial.rival, origin.seed, tick = 12, homeStats = Stats(1, 1, 1),
            possessionSum = 6.0, events = listOf(MatchEvent(15, true, EventKind.GOAL)), rulesVersion = 4)
        val applied = CareerRules.completeRound(initial.copy(active = finished), 0, finished)
        val stats = CareerPlayerStats.forSeason(applied)
        assertEquals(1, stats.matchesWithoutCredits)
        assertEquals(0, stats.totals.values.sumOf { it.goals + it.assists })
    }

    @Test fun leagueCupAndKopaResultsKeepTheirOwnCredits() {
        val initial = season(736)
        val (scorer, assistant) = initial.prepared.lineup.drop(1)
        val completedLeague = initial.fixtures.map { fixture ->
            if (fixture.involvesUser) Result(fixture.id, if (fixture.home == 0) 1 else 0, if (fixture.away == 0) 1 else 0,
                listOf(GoalCredit(scorer, assistant))) else Result(fixture.id, 0, 0)
        }
        val cup = CareerCup(listOf(1, 2, 0) + (3..13))
        val opening = cup.rounds(initial.seed).first()
        val cupScores = opening.fixtures.mapIndexed { slot, fixture ->
            if (fixture.involvesUser) opening.result(slot, Result(fixture.id, 2, 0,
                listOf(GoalCredit(scorer), GoalCredit(assistant, scorer)))) else opening.result(slot, 1, 0)
        }
        val entrants = (0..23).map { id -> initial.clubs[id % 14].copy(id = id) }
        val tournament = CareerKopa(entrants, (0..23).toList(), initial.totalRounds, parallel = true)
        val kopaScores = tournament.rounds().first().fixtures.map { fixture ->
            if (fixture.involvesUser) CupResult(Result(fixture.id, 1, 0, listOf(GoalCredit(assistant)))) else CupResult(Result(fixture.id, 0, 0))
        }
        val last = initial.copy(round = initial.totalRounds, results = completedLeague,
            cup = cup.copy(results = cupScores), kopa = tournament.copy(results = kopaScores))
        val restored = assertNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(last), last.id))).selected)
        assertEquals(last, restored)
        val stats = CareerPlayerStats.forSeason(restored)
        assertEquals(PlayerSeasonTotals(14, 1), stats.totals[scorer])
        assertEquals(PlayerSeasonTotals(2, 13), stats.totals[assistant])
    }
}
