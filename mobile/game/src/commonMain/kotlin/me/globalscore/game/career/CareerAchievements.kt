package me.globalscore.game.career

data class CareerMilestone(val label: String, val current: Int, val target: Int) {
    val completed get() = current >= target
    val progress get() = current.coerceAtMost(target).toFloat() / target
    val value get() = "${current.coerceAtMost(target)}/$target"
}

data class CareerAchievementCategory(val title: String, val milestones: List<CareerMilestone>) {
    val levels get() = milestones.chunked(3)
    val completed get() = milestones.count { it.completed }
    val activeLevel get() = levels.indexOfFirst { level -> level.any { !it.completed } }
        .takeIf { it >= 0 } ?: levels.lastIndex
}

object CareerAchievements {
    fun categories(book: CareerBook, careerId: String): List<CareerAchievementCategory> {
        val seasons = book.seasons.filter { it.careerId == careerId }.sortedBy { it.seasonNumber }
        val matches = seasons.flatMap { season ->
            val results = CareerCalendar.results(season)
            val fixtures = season.fixtures + season.cupRounds.flatMap { it.fixtures } +
                season.kopa?.rounds().orEmpty().flatMap { it.fixtures }
            fixtures.filter { it.involvesUser }.mapNotNull { fixture ->
                results[fixture.id]?.let { fixture to it }
            }
        }
        val victories = matches.count { (fixture, result) ->
            val (home, away) = result.score.let { it.homeGoals to it.awayGoals }
            when {
                home > away -> fixture.home == 0
                away > home -> fixture.away == 0
                else -> result.penaltiesWinner == 0
            }
        }
        val goals = matches.sumOf { (fixture, result) ->
            if (fixture.home == 0) result.score.homeGoals else result.score.awayGoals
        }
        val cleanSheets = matches.count { (fixture, result) ->
            if (fixture.home == 0) result.score.awayGoals == 0 else result.score.homeGoals == 0
        }
        val completedLeagues = seasons.filter { it.leagueFinished }
        val ranks = completedLeagues.map { season -> CareerRules.standings(season).first { it.club.id == 0 }.rank }
        val leagueTitles = seasons.filter(::isLeagueChampion)
        val leagueTitleIds = leagueTitles.map { it.id }.toSet()
        val consecutiveTitles = leagueTitles.zipWithNext().any { (first, second) ->
            second.seasonNumber == first.seasonNumber + 1
        }
        val cups = seasons.count { it.cup?.champion(it.seed) == 0 }
        val kopaTitles = seasons.count { it.kopa?.champion?.id == 0 }
        val titles = leagueTitles.size + cups + kopaTitles
        val bestSeasonTitles = seasons.maxOfOrNull { season ->
            listOf(season.id in leagueTitleIds, season.cup?.champion(season.seed) == 0, season.kopa?.champion?.id == 0)
                .count { it }
        } ?: 0
        val qualified = completedLeagues.any { season ->
            season.leagueId?.let { region ->
                CareerRules.standings(season).take(CareerKopa.quota(region)).any { it.club.id == 0 }
            } == true
        }
        fun milestone(label: String, achieved: Boolean) = CareerMilestone(label, if (achieved) 1 else 0, 1)
        return listOf(
            CareerAchievementCategory("Victorias", listOf(5, 10, 30, 60, 90, 120, 150, 180, 250).map {
                CareerMilestone("Consigue $it victorias", victories, it)
            }),
            CareerAchievementCategory("Goles", listOf(10, 25, 60, 100, 150, 225, 300, 400, 550).map {
                CareerMilestone("Marca $it goles", goals, it)
            }),
            CareerAchievementCategory("Temporada", listOf(
                milestone("Completa una liga", completedLeagues.isNotEmpty()),
                milestone("Acaba en el top 10", ranks.any { it <= 10 }),
                milestone("Acaba en el top 6", ranks.any { it <= 6 }),
                milestone("Acaba en el podio", ranks.any { it <= 3 }),
                milestone("Clasifica a KOPA League", qualified),
                milestone("Gana una liga", leagueTitles.isNotEmpty()),
                CareerMilestone("Consigue 3 podios", ranks.count { it <= 3 }, 3),
                milestone("Gana 2 ligas consecutivas", consecutiveTitles),
                CareerMilestone("Completa 10 temporadas", seasons.count { it.finished }, 10)
            )),
            CareerAchievementCategory("Trofeos", listOf(
                CareerMilestone("Gana tu primer título", titles, 1),
                milestone("Gana una copa regional", cups > 0),
                CareerMilestone("Gana 3 títulos", titles, 3),
                milestone("Gana KOPA League", kopaTitles > 0),
                CareerMilestone("Gana 5 títulos", titles, 5),
                milestone("Consigue un doblete", bestSeasonTitles >= 2),
                CareerMilestone("Gana 8 títulos", titles, 8),
                milestone("Consigue un triplete", bestSeasonTitles >= 3),
                CareerMilestone("Gana 12 títulos", titles, 12)
            )),
            CareerAchievementCategory("Defensa", listOf(3, 8, 15, 25, 40, 60, 80, 110, 150).map {
                CareerMilestone("Consigue $it porterías a cero", cleanSheets, it)
            })
        )
    }

    fun isLeagueChampion(season: Season): Boolean = CareerRules.leagueChampion(season)?.id == 0
    fun leagueTrophies(book: CareerBook): List<Season> = book.seasons.filter(::isLeagueChampion)
}
