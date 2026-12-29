package me.globalscore.game.career

data class PlayerSeasonTotals(val goals: Int = 0, val assists: Int = 0)

data class CareerPlayerStats(val totals: Map<Int, PlayerSeasonTotals>, val matchesWithoutCredits: Int) {
    companion object {
        fun forSeason(season: Season): CareerPlayerStats {
            val results = CareerCalendar.results(season)
            val fixtures = season.fixtures + season.cupRounds.flatMap { it.fixtures } +
                season.kopa?.rounds().orEmpty().flatMap { it.fixtures }
            val goals = mutableMapOf<Int, Int>()
            val assists = mutableMapOf<Int, Int>()
            var missing = 0
            fixtures.filter { it.involvesUser }.forEach { fixture ->
                val result = results[fixture.id]?.score ?: return@forEach
                val credits = result.creditsFor(fixture, home = fixture.home == 0)
                if (credits == null) {
                    if ((if (fixture.home == 0) result.homeGoals else result.awayGoals) > 0) missing++
                } else credits.forEach { goal ->
                    goals[goal.scorerId] = (goals[goal.scorerId] ?: 0) + 1
                    goal.assistantId?.let { assists[it] = (assists[it] ?: 0) + 1 }
                }
            }
            val totals = season.prepared.team.players.associate { player ->
                player.id to PlayerSeasonTotals(goals[player.id] ?: 0, assists[player.id] ?: 0)
            }
            return CareerPlayerStats(totals, missing)
        }
    }
}
