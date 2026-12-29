package me.globalscore.game.career

enum class CareerCompetition { LEAGUE, CUP, KOPA }

data class CareerLeaderboardPlayer(
    val clubId: Int, val playerId: Int, val name: String, val clubName: String, val totals: PlayerSeasonTotals
)

data class CareerLeaderboard(val players: List<CareerLeaderboardPlayer>, val incompleteMatches: Int) {
    companion object {
        fun forSeason(season: Season, competition: CareerCompetition): CareerLeaderboard {
            val played = when (competition) {
                CareerCompetition.LEAGUE -> {
                    val fixtures = season.fixtures.associateBy { it.id }
                    season.results.map { fixtures.getValue(it.fixtureId) to it }
                }
                CareerCompetition.CUP -> season.cupRounds.flatMap { round ->
                    round.fixtures.zip(round.results) { fixture, result -> fixture to result.score }
                }
                CareerCompetition.KOPA -> season.kopa?.rounds().orEmpty().flatMap { round ->
                    round.fixtures.zip(round.results) { fixture, result -> fixture to result.score }
                }
            }
            val clubs = (if (competition == CareerCompetition.KOPA) season.kopa?.clubs.orEmpty() else season.clubs)
            val clubById = clubs.associateBy { it.id }
            val totals = mutableMapOf<Pair<Int, Int>, PlayerSeasonTotals>()
            var incomplete = 0
            played.forEach { (fixture, score) ->
                val home = score.creditsFor(fixture, home = true)
                val away = score.creditsFor(fixture, home = false)
                if ((home == null && score.homeGoals > 0) || (away == null && score.awayGoals > 0)) incomplete++
                listOf(fixture.home to home.orEmpty(), fixture.away to away.orEmpty()).forEach { (clubId, goals) ->
                    goals.forEach { credit ->
                        val scorer = clubId to credit.scorerId
                        val goalsSoFar = totals[scorer] ?: PlayerSeasonTotals()
                        totals[scorer] = goalsSoFar.copy(goals = goalsSoFar.goals + 1)
                        credit.assistantId?.let { id ->
                            val assistant = clubId to id
                            val assistsSoFar = totals[assistant] ?: PlayerSeasonTotals()
                            totals[assistant] = assistsSoFar.copy(assists = assistsSoFar.assists + 1)
                        }
                    }
                }
            }
            val players = totals.mapNotNull { (key, stats) ->
                val (clubId, playerId) = key
                val club = clubById.getValue(clubId)
                val name = club.squad.team.players.firstOrNull { it.id == playerId }?.name
                    ?: season.departedPlayers[club.teamId]?.get(playerId)
                name?.let { CareerLeaderboardPlayer(clubId, playerId, it, club.squad.team.name, stats) }
            }
            return CareerLeaderboard(players, incomplete)
        }
    }
}
