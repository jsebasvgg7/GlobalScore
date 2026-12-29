package me.globalscore.game.career

import kotlin.random.Random
import me.globalscore.game.domain.MatchEngine
import me.globalscore.game.domain.MatchState

data class CupResult(val score: Result, val penaltiesWinner: Int? = null) {
    fun winner(fixture: Fixture): Int = penaltiesWinner ?: when {
        score.homeGoals > score.awayGoals -> fixture.home
        score.awayGoals > score.homeGoals -> fixture.away
        else -> error("Falta el ganador por penales")
    }
}

data class CupRound(
    val index: Int,
    val fixtures: List<Fixture>,
    val results: List<CupResult>,
    val firstLegResults: List<CupResult> = emptyList()
) {
    private fun totals(slot: Int, home: Int, away: Int): Pair<Int, Int> {
        val first = firstLegResults.getOrNull(slot)?.score
        return home + (first?.awayGoals ?: 0) to away + (first?.homeGoals ?: 0)
    }

    fun result(slot: Int, home: Int, away: Int): CupResult =
        result(slot, Result(fixtures[slot].id, home, away))

    fun result(slot: Int, score: Result): CupResult {
        val fixture = fixtures[slot]
        if (fixture.cupLeg == 1) return CupResult(score)
        val (home, away) = totals(slot, score.homeGoals, score.awayGoals)
        return CupResult(score, CareerCup.penalties(fixture, home, away))
    }

    private fun needsPenalties(slot: Int, score: Result): Boolean {
        if (fixtures[slot].cupLeg == 1) return false
        val (home, away) = totals(slot, score.homeGoals, score.awayGoals)
        return home == away
    }

    internal fun shootout(slot: Int, score: Result, match: MatchState): PenaltyShootout? =
        if (match.playsShootout && match.finished && needsPenalties(slot, score)) PenaltyShootout.play(match) else null

    internal fun userResult(slot: Int, match: MatchState): CupResult {
        val fixture = fixtures[slot]
        val score = Result.fromMatch(fixture, match, userFirst = true)
        val shootout = shootout(slot, score, match) ?: return result(slot, score)
        require(match.penaltyKicksPlayed == shootout.kicks.size)
        val rival = if (fixture.home == 0) fixture.away else fixture.home
        return CupResult(score, if (shootout.userWon) 0 else rival)
    }

    fun winner(slot: Int): Int? {
        val fixture = fixtures[slot]
        val result = results.getOrNull(slot) ?: return null
        if (fixture.cupLeg == 1) return null
        val (home, away) = totals(slot, result.score.homeGoals, result.score.awayGoals)
        return when {
            home > away -> fixture.home
            away > home -> fixture.away
            else -> requireNotNull(result.penaltiesWinner)
        }
    }

    init {
        require(results.isEmpty() || fixtures.size == results.size)
        fixtures.zip(results).forEachIndexed { slot, (fixture, result) ->
            require(result.score.fixtureId == fixture.id)
            val (home, away) = totals(slot, result.score.homeGoals, result.score.awayGoals)
            require(
                if (fixture.cupLeg != 1 && home == away) result.penaltiesWinner in listOf(fixture.home, fixture.away)
                else result.penaltiesWinner == null
            )
        }
    }
}

data class CareerCup(val draw: List<Int>, val results: List<CupResult> = emptyList(), val twoLegs: Boolean = false,
                     val interleaved: Boolean = false) {
    init {
        require(draw.sorted() == (0..13).toList())
        val resultCounts = if (twoLegs) listOf(0, 6, 12, 16, 20, 22, 24, 25) else listOf(0, 6, 10, 12, 13)
        require(results.size in resultCounts)
    }

    fun rounds(seed: Int): List<CupRound> = buildList {
        var entrants = draw.drop(2)
        var offset = 0
        for (index in labels.indices) {
            val hasReturn = twoLegs && index < labels.lastIndex
            val firstFixtures = entrants.chunked(2).mapIndexed { pair, (home, away) ->
                Fixture(leagueRounds[index], home, away, Random(seed xor (index * 31 + pair + 4096)).nextInt(),
                    cupStage = index, cupLeg = if (hasReturn) 1 else null)
            }
            val firstResults = results.drop(offset).take(firstFixtures.size)
            val first = CupRound(index, firstFixtures, firstResults)
            add(first)
            offset += firstFixtures.size
            val decidedRound = if (hasReturn) {
                val fixtures = firstFixtures.map { match ->
                    match.copy(round = match.round + if (interleaved) 1 else 0, home = match.away, away = match.home, seed = match.seed xor 0x5655454C, cupLeg = 2)
                }
                val scores = results.drop(offset).take(fixtures.size)
                CupRound(index, fixtures, scores, firstResults).also {
                    add(it)
                    offset += fixtures.size
                }
            } else first
            if (decidedRound.results.isEmpty()) break
            entrants = decidedRound.fixtures.indices.map { requireNotNull(decidedRound.winner(it)) }
            if (index == 0) entrants = draw.take(2) + entrants
        }
    }

    fun champion(seed: Int): Int? =
        rounds(seed).last().takeIf { it.index == labels.lastIndex }?.winner(0)

    companion object {
        val labels = listOf("Ronda inicial", "Cuartos", "Semifinales", "Final")
        internal val leagueRounds = listOf(3, 6, 9, 12)

        fun create(seed: Int) = CareerCup((0..13).shuffled(Random(seed xor 0x435550)), twoLegs = true, interleaved = true)

        fun label(fixture: Fixture): String = labels[requireNotNull(fixture.cupStage)] + when (fixture.cupLeg) {
            1 -> " · Ida"
            2 -> " · Vuelta"
            else -> ""
        }

        fun penalties(fixture: Fixture, home: Int, away: Int): Int? =
            if (home != away) null else if (Random(fixture.seed xor 0x50454E).nextBoolean()) fixture.home else fixture.away

        fun result(fixture: Fixture, home: Int, away: Int): CupResult =
            CupResult(Result(fixture.id, home, away), penalties(fixture, home, away))

        fun complete(season: Season, round: CupRound, userMatch: MatchState?): CareerCup {
            val scores = round.fixtures.mapIndexed { slot, fixture ->
                if (fixture.involvesUser) {
                    round.userResult(slot, requireNotNull(userMatch))
                } else {
                    val home = season.clubs.first { it.id == fixture.home }.squad
                    val away = season.clubs.first { it.id == fixture.away }.squad
                    val match = MatchEngine.finishAutomatic(MatchState(home, away, fixture.seed))
                    round.result(slot, Result.fromMatch(fixture, match))
                }
            }
            val cup = requireNotNull(season.cup)
            return cup.copy(results = cup.results + scores)
        }
    }
}
