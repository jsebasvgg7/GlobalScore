package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.career.*
import me.globalscore.game.domain.GoalCredit

class CareerLeaderboardTest {
    private fun season(seed: Int) = CareerRules.create("Mi Club", CareerRules.colors.first(), seed)

    @Test fun confirmedLeagueRoundKeepsRivalCreditsAndSeparatesCompetitions() {
        val base = season(830)
        val pending = CareerRules.startMatch(base, quick = true)
        assertTrue(CareerLeaderboard.forSeason(pending, CareerCompetition.LEAGUE).players.isEmpty())
        val confirmed = CareerRules.completeRound(pending, 0, requireNotNull(pending.active))
        assertTrue(confirmed.results.all { it.homeCredits != null && it.awayCredits != null })
        val board = CareerLeaderboard.forSeason(confirmed, CareerCompetition.LEAGUE)
        assertTrue(board.players.any { it.clubId != 0 && it.totals.goals > 0 })
        assertEquals(confirmed.results.sumOf { it.homeGoals + it.awayGoals }, board.players.sumOf { it.totals.goals })
        assertEquals(confirmed.results.sumOf { result ->
            (result.homeCredits.orEmpty() + result.awayCredits.orEmpty()).count { it.assistantId != null }
        }, board.players.sumOf { it.totals.assists })
        assertEquals(0, board.incompleteMatches)
        assertTrue(CareerLeaderboard.forSeason(confirmed, CareerCompetition.CUP).players.isEmpty())
        assertTrue(CareerLeaderboard.forSeason(confirmed, CareerCompetition.KOPA).players.isEmpty())
        val restored = requireNotNull(CareerCodec.decode(CareerCodec.encode(CareerBook(listOf(confirmed), confirmed.id))).selected)
        assertEquals(board, CareerLeaderboard.forSeason(restored, CareerCompetition.LEAGUE))
    }

    @Test fun legacyCreditsStayOnAwayUserAndReportMissingOpponentData() {
        val base = (0..30).map(::season).first { it.next?.away == 0 }
        val legacy = base.fixtures.filter { it.round == 0 }.map { fixture ->
            if (fixture.involvesUser) Result(fixture.id, 1, 1, listOf(GoalCredit(base.prepared.lineup.last())))
            else Result(fixture.id, 0, 0)
        }
        val board = CareerLeaderboard.forSeason(base.copy(round = 1, results = legacy), CareerCompetition.LEAGUE)
        assertEquals(0, board.players.single().clubId)
        assertEquals(1, board.players.single().totals.goals)
        assertEquals(1, board.incompleteMatches)
    }

    @Test fun kopaKeepsIdenticalPlayerIdsFromDifferentClubsSeparate() {
        val base = season(835)
        val shared = base.userClub
        val clubs = (0..23).map { shared.copy(id = it) }
        val tournament = CareerKopa(clubs, (0..23).toList(), base.totalRounds, parallel = true)
        val round = requireNotNull(tournament.pending)
        val scorer = shared.squad.lineup.last()
        val assistant = shared.squad.lineup[1]
        val records = round.fixtures.mapIndexed { index, fixture ->
            if (index == 0) CupResult(Result(fixture.id, 1, 1,
                homeCredits = listOf(GoalCredit(scorer, assistant)), awayCredits = listOf(GoalCredit(scorer, assistant))))
            else CupResult(Result(fixture.id, 0, 0))
        }
        val season = base.copy(kopa = tournament.copy(results = records))
        val board = CareerLeaderboard.forSeason(season, CareerCompetition.KOPA)
        assertEquals(4, board.players.size)
        assertEquals(2, board.players.count { it.playerId == scorer && it.totals.goals == 1 })
        assertEquals(2, board.players.count { it.playerId == assistant && it.totals.assists == 1 })
        assertEquals(0, board.incompleteMatches)
    }

    @Test fun regionalCupRoundCreditsItsPlayersWithoutChangingLeagueLeaderboard() {
        val base = season(840)
        var current = base.copy(cup = CareerCup(listOf(1, 2, 0) + (3..13)))
        repeat(3) {
            val played = CareerRules.startMatch(current, quick = true)
            current = CareerRules.completeRound(played, played.round, requireNotNull(played.active))
        }
        val league = CareerLeaderboard.forSeason(current, CareerCompetition.LEAGUE)
        val played = CareerRules.startMatch(current, quick = true)
        val confirmed = CareerRules.completeRound(played, played.round, requireNotNull(played.active))
        val results = requireNotNull(confirmed.cup).results
        assertEquals(6, results.size)
        assertTrue(results.all { it.score.homeCredits != null && it.score.awayCredits != null })
        val cup = CareerLeaderboard.forSeason(confirmed, CareerCompetition.CUP)
        assertEquals(results.sumOf { it.score.homeGoals + it.score.awayGoals }, cup.players.sumOf { it.totals.goals })
        assertEquals(league, CareerLeaderboard.forSeason(confirmed, CareerCompetition.LEAGUE))
    }
}
