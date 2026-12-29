package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.data.PrototypeTeams
import me.globalscore.game.domain.*

class MatchEngineTest {
    private fun match(seed: Int = 42) = MatchState(PrototypeTeams.home(), PrototypeTeams.away(), seed)

    @Test fun validatesLineupsAndAttributes() {
        val squad = PrototypeTeams.home()
        assertFailsWith<IllegalArgumentException> { squad.copy(lineup = List(6) { squad.lineup[0] }) }
        assertFailsWith<IllegalArgumentException> { squad.copy(lineup = squad.lineup.drop(1)) }
        assertFailsWith<IllegalArgumentException> { squad.copy(lineup = squad.lineup.reversed()) }
        assertFailsWith<IllegalArgumentException> { squad.copy(lineup = squad.lineup.dropLast(1) + 9999) }
        assertFailsWith<IllegalArgumentException> { squad.team.players[0].copy(keeping = 101) }
        assertFailsWith<IllegalArgumentException> { squad.team.copy(players = squad.team.players.dropLast(1)) }
    }
    @Test fun formationsAlwaysHaveOneKeeperAndFiveOutfieldSlots() {
        Formation.entries.forEach { formation ->
            assertEquals(6, formation.positions.size)
            assertEquals(1, formation.positions.count { it == Position.GK })
        }
    }
    @Test fun twelveStepsMatchQuickResultAndSeedIsRepeatable() {
        var directed = match()
        repeat(12) { directed = MatchEngine.advance(directed) }
        assertEquals(MatchEngine.finish(match()), directed)
        assertEquals(directed, MatchEngine.finish(match()))
        assertTrue(directed.finished)
        assertFailsWith<IllegalArgumentException> { MatchEngine.advance(directed) }
        assertFailsWith<IllegalArgumentException> { MatchEngine.substitute(directed, 1, 107) }
    }
    @Test fun substitutionsRejectReentryAndFourthChange() {
        var state = match()
        val outgoing = state.home.lineup[1]
        state = MatchEngine.substitute(state, 1, 107)
        assertEquals(100, state.home.energy.getValue(107))
        assertFailsWith<IllegalArgumentException> { MatchEngine.substitute(state, 1, outgoing) }
        assertFailsWith<IllegalArgumentException> { MatchEngine.substitute(state, 1, 107) }
        state = MatchEngine.substitute(state, 2, 108)
        state = MatchEngine.substitute(state, 3, 109)
        assertEquals(3, state.home.changes)
        assertFailsWith<IllegalArgumentException> { MatchEngine.substitute(state, 4, 110) }
    }
    @Test fun goalkeeperChangesRequireKeeperAndCount() {
        val state = match()
        assertFailsWith<IllegalArgumentException> { MatchEngine.substitute(state, 0, 107) }
        assertFailsWith<IllegalArgumentException> { MatchEngine.substitute(state, 1, 106) }
        assertEquals(1, MatchEngine.substitute(state, 0, 106).home.changes)
    }
    @Test fun swappingTwoOnFieldPlayersWorksAfterAllThreeSubstitutions() {
        var state = match()
        state = MatchEngine.substitute(state, 1, 107)
        state = MatchEngine.substitute(state, 2, 108)
        state = MatchEngine.substitute(state, 3, 109)
        val first = state.home.lineup[1]
        val second = state.home.lineup[2]
        val swapped = MatchEngine.exchangeStarters(state, first, second)
        assertEquals(second, swapped.home.lineup[1])
        assertEquals(first, swapped.home.lineup[2])
        assertEquals(3, swapped.home.changes)
        assertEquals(state.home.retired, swapped.home.retired)
        assertEquals(state.events, swapped.events)
        assertFailsWith<IllegalArgumentException> {
            MatchEngine.exchangeStarters(state, state.home.lineup.first(), second)
        }
    }

    @Test fun halftimeOccursOnlyWhenTheFortyFifthMinuteIsReached() {
        for (rules in 2..MatchEngine.VERSION) {
            var state = match().copy(rulesVersion = rules)
            val stops = mutableListOf<Int>()
            while (!state.finished) {
                state = MatchEngine.advanceMinute(state)
                if (state.isHalftime) stops += state.elapsedMinute
            }
            assertEquals(listOf(45), stops)
            assertEquals(90, state.elapsedMinute)
        }
    }

    @Test fun preparationDoesNotConsumeChanges() {
        val squad = PrototypeTeams.home().replace(1, 107, false)
        assertEquals(0, squad.changes)
        assertTrue(squad.retired.isEmpty())
    }
    @Test fun energyDrainsAtTheBetaRatesAndPreservesEarlierRules() {
        val base = match()
        val expected = mapOf(Tactic.DEFENSIVE to 76, Tactic.BALANCED to 64, Tactic.OFFENSIVE to 52)
        expected.forEach { (tactic, energy) ->
            val finished = MatchEngine.finish(base.copy(home = base.home.copy(tactic = tactic)))
            assertEquals(energy, finished.home.energy.getValue(101))
            assertEquals(88, finished.home.energy.getValue(100))
            assertEquals(100, finished.home.energy.getValue(107))
        }
        val legacy = MatchEngine.finish(base.copy(home = base.home.copy(tactic = Tactic.OFFENSIVE), rulesVersion = 5))
        assertEquals(40, legacy.home.energy.getValue(101))
    }

    @Test fun substitutesSpendEnergyOnlyForTheirMinutesAndKeepTheirOwnRating() {
        var state = match()
        val outgoing = state.home.lineup[1]
        repeat(45) { state = MatchEngine.advanceMinute(state) }
        assertEquals(82, state.home.energy.getValue(outgoing))
        assertEquals(100, state.home.energy.getValue(107))
        val substituted = MatchEngine.substitute(state, 1, 107)
        assertEquals(substituted.home.effectiveRating(1), substituted.home.matchRating(1))
        val finished = MatchEngine.finish(substituted)
        assertEquals(82, finished.home.energy.getValue(outgoing))
        assertEquals(82, finished.home.energy.getValue(107))
        assertTrue(finished.home.matchRating(1) < finished.home.effectiveRating(1))
    }

    @Test fun statisticsAndEventsRemainConsistentAcrossSeeds() {
        repeat(200) { seed ->
            val end = MatchEngine.finish(match(seed))
            listOf(end.homeStats, end.awayStats).forEach {
                assertTrue(it.goals <= it.onTarget && it.onTarget <= it.shots && it.shots <= 12)
            }
            assertEquals(end.homeStats.goals, end.events.count { it.home && it.kind == EventKind.GOAL })
            assertEquals(end.awayStats.goals, end.events.count { !it.home && it.kind == EventKind.GOAL })
            assertTrue(end.homePossession in 0..100)
            assertTrue(end.away.changes <= 3)
            assertTrue(end.events.all { it.minute in 0..90 })
        }
    }
    @Test fun strongerTeamHasAdvantageWithoutGuaranteedVictory() {
        var strongWins = 0
        var weakWins = 0
        repeat(1000) { seed ->
            val end = MatchEngine.finish(MatchState(PrototypeTeams.team("Fuerte", 85, 100), PrototypeTeams.team("Débil", 45, 200), seed))
            if (end.homeStats.goals > end.awayStats.goals) strongWins++
            if (end.homeStats.goals < end.awayStats.goals) weakWins++
        }
        assertTrue(strongWins > weakWins * 2, "$strongWins / $weakWins")
        assertTrue(weakWins > 0)
        assertTrue(strongWins < 1000)
    }
    @Test fun equalTeamsDoNotHaveSystematicHomeAdvantage() {
        var homeGoals = 0
        var awayGoals = 0
        repeat(1500) { seed ->
            val end = MatchEngine.finish(MatchState(PrototypeTeams.team("A", 68, 100), PrototypeTeams.team("B", 68, 200), seed))
            homeGoals += end.homeStats.goals
            awayGoals += end.awayStats.goals
        }
        assertTrue(kotlin.math.abs(homeGoals - awayGoals) < 200, "$homeGoals / $awayGoals")
    }
    @Test fun offensiveTacticGeneratesMoreShotsAndConcedesMore() {
        var offensiveShots = 0
        var defensiveShots = 0
        var exposed = 0
        var protected = 0
        repeat(1000) { seed ->
            val start = match(seed)
            val offensive = MatchEngine.finish(start.copy(home = start.home.copy(tactic = Tactic.OFFENSIVE)))
            val defensive = MatchEngine.finish(start.copy(home = start.home.copy(tactic = Tactic.DEFENSIVE)))
            offensiveShots += offensive.homeStats.shots
            defensiveShots += defensive.homeStats.shots
            exposed += offensive.awayStats.shots
            protected += defensive.awayStats.shots
        }
        assertTrue(offensiveShots > defensiveShots)
        assertTrue(exposed > protected)
    }
}
