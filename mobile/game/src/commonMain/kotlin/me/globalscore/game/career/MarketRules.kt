package me.globalscore.game.career

import kotlin.math.roundToInt
import me.globalscore.game.domain.Player
import me.globalscore.game.domain.Squad

data class MarketRequirement(val prestige: Int, val rating: Int, val baseChance: Int) {
    fun chance(clubRating: Int): Int = (baseChance + 5 * (clubRating - rating)).coerceAtMost(90)
}

object MarketRules {
    const val maxBenchPlayers = 12
    const val maxRosterPlayers = 6 + maxBenchPlayers

    private val requirements = listOf(
        MarketRequirement(1, 55, 80), MarketRequirement(1, 62, 75), MarketRequirement(2, 69, 70),
        MarketRequirement(3, 76, 60), MarketRequirement(4, 83, 55)
    )

    fun starterRating(squad: Squad): Int = squad.lineup
        .map { id -> squad.team.players.first { it.id == id }.rating }.average().roundToInt()

    fun prestige(rating: Int): Int = when {
        rating <= 65 -> 1
        rating <= 72 -> 2
        rating <= 78 -> 3
        rating <= 85 -> 4
        else -> 5
    }

    fun playerStars(player: Player, date: CareerDate): Int {
        val age = player.birthDate?.let { CareerDate.parseIso(it).ageOn(date) }
        val weight = when (age) {
            in 0..23 -> .25
            in 24..28 -> .10
            else -> 0.0
        }
        val score = (player.rating + (player.projection - player.rating).coerceAtLeast(0) * weight).roundToInt()
        return when {
            score <= 64 -> 1
            score <= 71 -> 2
            score <= 79 -> 3
            score <= 87 -> 4
            else -> 5
        }
    }

    fun requirement(stars: Int, playerRating: Int): MarketRequirement =
        if (playerRating > 90) MarketRequirement(5, 87, 55) else requirements[stars - 1]

    fun seasonIncome(prestige: Int, kopa: Boolean, league: Boolean, cup: Boolean): Int =
        prestige + (if (kopa) 5 else 0) + (if (league) 3 else 0) + (if (cup) 1 else 0)
}
