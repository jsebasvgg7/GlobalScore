package me.globalscore.game.career

import kotlin.random.Random
import me.globalscore.game.domain.MatchState
import me.globalscore.game.domain.Squad

internal data class PenaltyKick(val userSide: Boolean, val playerId: Int, val scored: Boolean)

internal class PenaltyShootout private constructor(val kicks: List<PenaltyKick>, val userWon: Boolean) {
    companion object {
        fun play(match: MatchState): PenaltyShootout {
            require(match.finished)
            val random = Random(match.seed xor 0x50454E)
            val kicks = mutableListOf<PenaltyKick>()
            val userOrder = takers(match.home)
            val rivalOrder = takers(match.away)
            var userKicks = 0
            var rivalKicks = 0
            var userScore = 0
            var rivalScore = 0
            do {
                val userSide = userKicks == rivalKicks
                val squad = if (userSide) match.home else match.away
                val opponent = if (userSide) match.away else match.home
                val order = if (userSide) userOrder else rivalOrder
                val index = if (userSide) userKicks else rivalKicks
                val player = squad.team.player(order[index % order.size])
                val keeper = opponent.team.player(opponent.lineup.first())
                val chance = (.72 + (player.attack - keeper.keeping) * .0025 +
                    (squad.energy.getValue(player.id) - 70) * .001).coerceIn(.48, .90)
                val scored = random.nextDouble() < chance
                kicks += PenaltyKick(userSide, player.id, scored)
                if (userSide) {
                    userKicks++
                    if (scored) userScore++
                } else {
                    rivalKicks++
                    if (scored) rivalScore++
                }
                val decided = if (userKicks <= 5 && rivalKicks <= 5) {
                    userScore > rivalScore + 5 - rivalKicks || rivalScore > userScore + 5 - userKicks
                } else userKicks == rivalKicks && userScore != rivalScore
                if (decided) return PenaltyShootout(kicks, userScore > rivalScore)
            } while (true)
        }

        private fun takers(squad: Squad): List<Int> =
            squad.lineup.drop(1).sortedByDescending { squad.team.player(it).attack } + squad.lineup.first()
    }
}

internal fun Season.penaltyShootout(match: MatchState): PenaltyShootout? {
    if (!match.playsShootout || !match.finished) return null
    val fixture = next ?: return null
    val round = when {
        fixture.cupStage != null -> pendingCupRound
        fixture.kopaStage != null -> kopa?.pending?.knockout
        else -> null
    } ?: return null
    val score = Result.fromMatch(fixture, match, userFirst = true)
    return round.shootout(round.fixtures.indexOf(fixture), score, match)
}
