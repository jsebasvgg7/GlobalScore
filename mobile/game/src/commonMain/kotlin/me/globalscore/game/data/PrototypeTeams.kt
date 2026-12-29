package me.globalscore.game.data

import me.globalscore.game.domain.*

object PrototypeTeams {
    fun team(name: String, base: Int, offset: Int): Squad {
        val names = listOf("Álex", "Bruno", "Camilo", "Dani", "Elian", "Fabio", "Gael", "Hugo", "Iván", "Joel", "Kai", "Leo", "Milo", "Nico", "Óscar")
        val positions = listOf(Position.GK, Position.DEF, Position.DEF, Position.MID, Position.MID, Position.ATT,
            Position.GK, Position.DEF, Position.DEF, Position.MID, Position.MID, Position.ATT, Position.ATT, Position.MID, Position.DEF)
        val players = names.mapIndexed { index, player ->
            val position = positions[index]
            fun value(preferred: Position) = (base + if (position == preferred) 8 else -8 + index % 5).coerceIn(1, 100)
            Player(offset + index, player, index + 1, position, value(Position.ATT), value(Position.MID), value(Position.DEF), base)
        }
        return Squad(Team(name, players), players.take(6).map { it.id })
    }
    fun home() = team("Aurora FC", 68, 100)
    fun away() = team("Norte SC", 71, 200)
}
