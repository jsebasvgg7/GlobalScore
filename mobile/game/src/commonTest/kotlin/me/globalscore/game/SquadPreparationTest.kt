package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.domain.*
import me.globalscore.game.presentation.playerDisplayName

class SquadPreparationTest {
    private fun balanced(): Squad {
        val positions = List(2) { Position.GK } + List(4) { Position.DEF } + List(5) { Position.MID } + List(4) { Position.ATT }
        val players = positions.mapIndexed { index, position -> Player(index, "Jugador $index", index + 1, position, 90, 90, 90, if (position == Position.GK) 90 else 1) }
        return Squad(Team("Club", players), listOf(0, 2, 3, 6, 7, 11))
    }

    @Test fun roleRatingsFollowTheApprovedMatrixWithoutChangingPlayerData() {
        val player = Player(100, "Mbappé", 10, Position.ATT, 98, 86, 78, baseRating = 92, currentRating = 92, projection = 94)
        assertEquals(92, player.effectiveRating(Position.ATT))
        assertEquals(74, player.effectiveRating(Position.MID))
        assertEquals(51, player.effectiveRating(Position.DEF))
        assertEquals(92, player.baseRating)
        assertEquals(94, player.projection)
        val defender = player.copy(position = Position.DEF, currentRating = 80)
        assertEquals(68, defender.effectiveRating(Position.MID))
        assertEquals(44, defender.effectiveRating(Position.ATT))
        val midfielder = player.copy(position = Position.MID, currentRating = 80)
        assertEquals(64, midfielder.effectiveRating(Position.DEF))
        assertEquals(68, midfielder.effectiveRating(Position.ATT))
    }

    @Test fun collectiveRatingUpdatesWhenPlayersOrFormationChange() {
        val squad = balanced()
        assertEquals(90, squad.rating)
        val swapped = squad.exchange(2, 12)
        assertEquals(50, swapped.effectiveRating(1))
        assertTrue(swapped.rating < squad.rating)
        assertTrue(squad.copy(formation = Formation.F131).rating < squad.rating)
        assertEquals(90, swapped.team.player(12).rating)
        assertEquals(squad, swapped.exchange(2, 12))
    }

    @Test fun twoStartersExchangePositionsAndRecalculateBothRatings() {
        val squad = balanced()
        val changed = squad.exchange(2, 11)
        assertEquals(11, changed.lineup[1])
        assertEquals(2, changed.lineup[5])
        assertEquals(50, changed.effectiveRating(1))
        assertEquals(50, changed.effectiveRating(5))
        assertEquals(squad.playerOrder, changed.playerOrder)
        assertEquals(squad, changed.exchange(11, 2))
    }

    @Test fun benchOrderCanChangeWithoutChangingTheLineupOrRoster() {
        val squad = balanced()
        val first = squad.bench[0].id
        val second = squad.bench[3].id
        val changed = squad.exchange(first, second)
        assertEquals(second, changed.bench[0].id)
        assertEquals(first, changed.bench[3].id)
        assertEquals(squad.lineup, changed.lineup)
        assertEquals(squad.team, changed.team)
        assertEquals(squad.energy, changed.energy)
        assertEquals(0, changed.changes)
        assertEquals(squad, changed.exchange(second, first))
    }

    @Test fun starterReplacesTheIncomingPlayersBenchPosition() {
        val squad = balanced()
        val incoming = squad.bench.last().id
        val changed = squad.exchange(incoming, 3)
        assertEquals(incoming, changed.lineup[2])
        assertEquals(3, changed.bench.last().id)
        assertEquals(9, changed.bench.size)
    }

    @Test fun goalkeeperRestrictionAppliesToPitchSlotsAndNotBenchOrder() {
        val squad = balanced()
        assertFailsWith<IllegalArgumentException> { squad.exchange(0, 2) }
        assertFailsWith<IllegalArgumentException> { squad.exchange(0, 12) }
        assertFailsWith<IllegalArgumentException> { squad.exchange(2, 1) }
        assertEquals(1, squad.exchange(0, 1).lineup[0])
        assertEquals(squad.lineup, squad.exchange(1, 12).lineup)
        assertFailsWith<IllegalArgumentException> { squad.exchange(2, 2) }
        assertFailsWith<IllegalArgumentException> { squad.exchange(2, 1000) }
        assertFailsWith<IllegalArgumentException> { squad.copy(playerOrder = List(15) { 0 }) }
    }

    @Test fun allAttackersLoseCollectiveRatingAndDefensivePerformance() {
        val balanced = balanced()
        val attackers = balanced.copy(team = balanced.team.copy(players = balanced.team.players.map {
            if (it.position == Position.GK) it else it.copy(position = Position.ATT)
        }))
        assertTrue(attackers.rating < balanced.rating)
        var balancedConceded = 0
        var attackersConceded = 0
        repeat(600) { seed ->
            balancedConceded += MatchEngine.finish(MatchState(balanced, balanced, seed), false).awayStats.shots
            attackersConceded += MatchEngine.finish(MatchState(attackers, balanced, seed), false).awayStats.shots
        }
        assertTrue(attackersConceded > balancedConceded, "$attackersConceded / $balancedConceded")
    }

    @Test fun displayNamesPreserveCompoundSurnamesAndSportingNames() {
        assertEquals("Mbappé", playerDisplayName("Mbappé"))
        assertEquals("García", playerDisplayName("Eric García"))
        assertEquals("de Jong", playerDisplayName("Frenkie de Jong"))
        assertEquals("El Hilali", playerDisplayName("Omar El Hilali"))
        assertEquals("van Oevelen", playerDisplayName("Kayne van Oevelen"))
        assertEquals("Lo Celso", playerDisplayName("Lo Celso"))
        assertEquals("García de Haro", playerDisplayName("Raúl García de Haro"))
        assertEquals("Vinícius", playerDisplayName("Vinícius Júnior"))
        assertEquals("Alexander-Arnold", playerDisplayName("Trent Alexander-Arnold"))
        assertEquals("Martín", playerDisplayName("  Gerard   Martín  "))
        assertNotEquals(playerDisplayName("Iñaki Williams"), playerDisplayName("Nico Williams"))
    }
}
