package me.globalscore.game.data

import me.globalscore.game.career.CareerDate
import me.globalscore.game.domain.Player
import me.globalscore.game.domain.Position

data class KopaPlayer(val id: String, val runtimeId: Int, val teamId: String, val number: Int,
                      val name: String, val position: Position, val baseRating: Int, val projection: Int, val birthDate: String? = null) {
    init {
        require(id.isNotBlank() && runtimeId > 0 && teamId.isNotBlank() && name.isNotBlank())
        require(number in 1..99 && baseRating in 1..99 && projection in 1..99)
        birthDate?.let(CareerDate.Companion::parseIso)
    }
    fun player(): Player {
        val base = baseRating
        val attributes = when (position) {
            Position.GK -> listOf(base - 35, base - 25, base - 20, base)
            Position.DEF -> listOf(base - 12, base - 6, base + 6, 1)
            Position.MID -> listOf(base - 4, base + 4, base - 4, 1)
            Position.ATT -> listOf(base + 6, base - 6, base - 14, 1)
        }.map { it.coerceIn(1, 100) }
        return Player(runtimeId, name, number, position, attributes[0], attributes[1], attributes[2], attributes[3], base, base, projection, id, birthDate)
    }
}
