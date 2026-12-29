package me.globalscore.game.career

import kotlin.random.Random
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.MatchEngine
import me.globalscore.game.domain.MatchState

data class KopaRound(
    val index: Int,
    val fixtures: List<Fixture>,
    val results: List<CupResult>,
    val firstLegResults: List<CupResult> = emptyList()
) {
    val knockout: CupRound? = if (index >= 6) CupRound(index, fixtures, results, firstLegResults) else null
}

data class CareerKopa(
    val clubs: List<Club>,
    val draw: List<Int>,
    val leagueWeeks: Int,
    val results: List<CupResult> = emptyList(),
    val parallel: Boolean = false,
    val twoLegs: Boolean = false
) {
    init {
        require(clubs.size == 24 && clubs.map { it.id }.distinct().size == 24)
        require(draw.sorted() == clubs.map { it.id }.sorted())
        require(leagueWeeks in 13..26)
        val groupCounts = (0..6).map { it * 12 }
        val knockoutCounts = if (twoLegs) listOf(80, 88, 92, 96, 98, 100, 101) else listOf(80, 84, 86, 87)
        require(results.size in groupCounts || results.size in knockoutCounts)
    }

    private fun fixture(index: Int, slot: Int, home: Int, away: Int) =
        Fixture(leagueWeeks + index, home, away, Random(0x4B4F5041 xor (index * 576 + slot * 24 + home) xor (away shl 16)).nextInt(),
            kopaStage = index)

    private fun leagueFixtures(index: Int): List<Fixture> {
        val left = draw.take(12)
        val right = draw.drop(12)
        return left.mapIndexed { slot, club ->
            val rival = right[(slot + index) % right.size]
            if (index % 2 == 0) fixture(index, slot, club, rival) else fixture(index, slot, rival, club)
        }
    }

    fun standings(): List<Standing> = table

    private val table: List<Standing> by lazy {
        val rounds = (0..5).flatMap(::leagueFixtures).associateBy { it.id }
        val scores = results.take(72)
        clubs.map { club ->
            val games = scores.mapNotNull { record ->
                val score = record.score
                val game = rounds.getValue(score.fixtureId)
                when (club.id) {
                    game.home -> score.homeGoals to score.awayGoals
                    game.away -> score.awayGoals to score.homeGoals
                    else -> null
                }
            }
            Standing(club, games.size, games.count { it.first > it.second }, games.count { it.first == it.second },
                games.count { it.first < it.second }, games.sumOf { it.first }, games.sumOf { it.second })
        }.sortedWith(compareByDescending<Standing> { it.points }.thenByDescending { it.difference }
            .thenByDescending { it.goalsFor }.thenBy { draw.indexOf(it.club.id) })
            .mapIndexed { index, entry -> entry.copy(rank = index + 1) }
    }

    fun rounds(): List<KopaRound> = schedule

    private val schedule: List<KopaRound> by lazy { buildSchedule() }

    private fun buildSchedule(): List<KopaRound> = buildList {
        var offset = 0
        var entrants = emptyList<Int>()
        for (index in 0..9) {
            if (index == 6) {
                val ranked = standings().map { it.club.id }
                entrants = listOf(1, 16, 8, 9, 4, 13, 5, 12, 2, 15, 7, 10, 3, 14, 6, 11).map { ranked[it - 1] }
            }
            val hasReturn = twoLegs && index in 6..8
            val fixtures = if (index < 6) leagueFixtures(index) else entrants.chunked(2).mapIndexed { slot, pair ->
                fixture(index, slot, pair[0], pair[1]).copy(cupLeg = if (hasReturn) 1 else null)
            }
            val scores = results.drop(offset).take(fixtures.size)
            val first = KopaRound(index, fixtures, scores)
            add(first)
            if (index < 6) {
                require(fixtures.zip(scores).all { (match, score) ->
                    score.score.fixtureId == match.id && score.penaltiesWinner == null
                })
            }
            offset += fixtures.size
            val decidingRound = if (hasReturn) {
                val returns = fixtures.map { match ->
                    match.copy(home = match.away, away = match.home, seed = match.seed xor 0x5655454C, cupLeg = 2)
                }
                KopaRound(index, returns, results.drop(offset).take(returns.size), scores).also {
                    add(it)
                    offset += returns.size
                }
            } else first
            if (decidingRound.results.isEmpty() && index >= 5) break
            if (index >= 6) entrants = decidingRound.fixtures.indices.map {
                requireNotNull(decidingRound.knockout?.winner(it))
            }
        }
    }

    val pending: KopaRound? get() = rounds().firstOrNull { it.results.isEmpty() }
    val champion: Club? get() = rounds().last().takeIf { it.index == 9 }?.let { final ->
        final.results.singleOrNull()?.winner(final.fixtures.single())?.let { id -> clubs.first { it.id == id } }
    }

    fun resolve(round: KopaRound, userMatch: MatchState?): CareerKopa = copy(results = results + round.fixtures.mapIndexed { slot, fixture ->
        val knockout = round.knockout
        if (fixture.involvesUser) {
            val match = requireNotNull(userMatch)
            knockout?.userResult(slot, match) ?: CupResult(Result.fromMatch(fixture, match, userFirst = true))
        } else {
            val score = automatic(fixture, clubs)
            knockout?.result(slot, score) ?: CupResult(score)
        }
    })

    fun advanceWithoutUser(): CareerKopa {
        var tournament = this
        while (true) {
            val next = tournament.pending ?: return tournament
            if (next.fixtures.any { it.involvesUser }) return tournament
            tournament = tournament.resolve(next, null)
        }
    }

    companion object {
        val knockoutLabels = listOf("Octavos", "Cuartos", "Semifinales", "Final")
        fun label(index: Int) = if (index < 6) "Fase liga · J${index + 1}" else knockoutLabels[index - 6]
        fun label(fixture: Fixture) = label(requireNotNull(fixture.kopaStage)) + when (fixture.cupLeg) {
            1 -> " · Ida"
            2 -> " · Vuelta"
            else -> ""
        }
        fun quota(region: String) = if (region == "jogo") 4 else 5

        fun regionalQualifiers(catalog: KopaCatalog, region: String, seed: Int, market: CareerMarket? = null): List<Club> {
            var id = 14
            return catalog.leagues.filter { it.id != region }.flatMap { league ->
                val local = catalog.teamsIn(league.id).mapIndexed { index, team ->
                    val roster = catalog.squad(team.id, (id + index + 1) * 1000)
                    val squad = if (market != null && team.id in market.world.clubs) market.squad(team.id, roster) else roster
                    Club(index, team.primary, squad, team.id, team.secondary)
                }
                val regionalSeed = seed xor league.id.hashCode()
                val fixtures = CareerRules.calendar(regionalSeed, 2)
                val season = Season("qualifier-${league.id}", regionalSeed, local, fixtures,
                    fixtures.map { automatic(it, local) }, round = 26, legs = 2)
                CareerRules.standings(season).take(quota(league.id)).map { it.club.copy(id = id++) }
            }
        }

        fun begin(season: Season, opponents: List<Club>): CareerKopa {
            val qualified = CareerRules.standings(season).take(quota(requireNotNull(season.leagueId))).map { it.club }
            val clubs = qualified + opponents
            return CareerKopa(clubs, clubs.map { it.id }.shuffled(Random(season.seed xor 0x4B4F5041)), season.totalRounds)
                .advanceWithoutUser()
        }

        private fun automatic(fixture: Fixture, clubs: List<Club>): Result {
            val home = clubs.first { it.id == fixture.home }.squad
            val away = clubs.first { it.id == fixture.away }.squad
            val match = MatchEngine.finishAutomatic(MatchState(home, away, fixture.seed))
            return Result.fromMatch(fixture, match)
        }
    }
}
