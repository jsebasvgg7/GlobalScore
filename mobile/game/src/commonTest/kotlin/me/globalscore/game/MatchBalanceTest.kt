package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.data.PrototypeTeams
import me.globalscore.game.domain.*

class MatchBalanceTest {
    private fun start(seed: Int) = MatchState(PrototypeTeams.team("A", 68, 100), PrototypeTeams.team("B", 68, 200), seed)

    @Test fun naturalForwardsScoreMoreThanMidfieldersAndDefenders() {
        val counts = mutableMapOf<Position, Int>()
        val players = start(0).home.team.players.associateBy { it.name }
        repeat(1600) { seed ->
            MatchEngine.finish(start(seed), false).events.filter { it.home && it.kind == EventKind.GOAL }.forEach { goal ->
                val position = players.getValue(goal.player).position
                counts[position] = counts.getOrElse(position) { 0 } + 1
            }
        }
        println("Goals by position: $counts")
        assertTrue(counts.getValue(Position.ATT) > counts.getValue(Position.MID))
        assertTrue(counts.getValue(Position.MID) > counts.getValue(Position.DEF))
        assertNull(counts[Position.GK])
    }

    @Test fun lowerRatedForwardsShareGoalsWhileEliteForwardsRemainDecisive() {
        fun share(rating: Int, version: Int): Double {
            var total = 0
            var forwardGoals = 0
            repeat(1200) { seed ->
                val base = start(seed)
                val forward = base.home.lineup.last()
                val team = base.home.team.copy(players = base.home.team.players.map { player ->
                    if (player.id == forward) player.copy(currentRating = rating) else player
                })
                val end = MatchEngine.finish(base.copy(home = base.home.copy(team = team), rulesVersion = version), false)
                val goals = end.events.filter { it.home && it.kind == EventKind.GOAL }
                total += goals.size
                forwardGoals += goals.count { it.player == team.player(forward).name }
            }
            return forwardGoals.toDouble() / total
        }

        val previous = share(80, 4)
        val regular = share(80, MatchEngine.VERSION)
        val elite = share(92, MatchEngine.VERSION)
        println("Forward goal share: v4=$previous · v5 rating 80=$regular · v5 rating 92=$elite")
        assertTrue(regular < previous - .03)
        assertTrue(elite > regular && elite > .5)
    }

    @Test fun everyGoalHasOneScorerAndAtMostOneDifferentAssistant() {
        var oneNilMatches = 0
        var assisted = 0
        var unassisted = 0
        repeat(500) { seed ->
            val initial = start(seed)
            val match = MatchEngine.finish(initial)
            val goals = match.events.filter { it.kind == EventKind.GOAL }
            goals.forEach { goal ->
                val credit = assertNotNull(goal.goalCredit)
                val team = if (goal.home) match.home.team else match.away.team
                assertEquals(goal.player, team.player(credit.scorerId).name)
                assertNotEquals(credit.scorerId, credit.assistantId)
                if (credit.assistantId == null) unassisted++ else {
                    assertTrue(team.players.any { it.id == credit.assistantId })
                    assisted++
                }
            }
            if (match.homeStats.goals == 1 && match.awayStats.goals == 0) {
                oneNilMatches++
                val credit = assertNotNull(goals.single().goalCredit)
                assertNotEquals(credit.scorerId, credit.assistantId)
            }
        }
        assertTrue(oneNilMatches > 0 && assisted > 0 && unassisted > 0)
    }

    @Test fun bothTeamsNeverShareAGoalMinuteInAnyMatchMode() {
        repeat(1200) { seed ->
            val initial = start(seed)
            listOf(MatchEngine.finish(initial), MatchEngine.finishAutomatic(initial)).forEach { end ->
                val minutes = end.events.filter { it.kind == EventKind.GOAL }.map { it.minute }
                assertEquals(minutes.distinct().sorted(), minutes)
                assertEquals(end.homeStats.goals + end.awayStats.goals, minutes.size)
            }
        }
    }

    @Test fun equalTeamsWithoutCoachHaveSimilarWinRates() {
        var home = 0
        var away = 0
        repeat(5000) { seed ->
            val end = MatchEngine.finish(start(seed), false)
            if (end.homeStats.goals > end.awayStats.goals) home++
            if (end.awayStats.goals > end.homeStats.goals) away++
        }
        println("Uncoached wins: $home / $away")
        assertTrue(kotlin.math.abs(home - away) < 200)
    }
    @Test fun forwardsReceiveMoreShotsThanDefenders() {
        val counts = mutableMapOf<String, Int>()
        repeat(2000) { seed ->
            MatchEngine.finish(start(seed), false).events.filter {
                it.home && it.kind in listOf(EventKind.GOAL, EventKind.SAVE, EventKind.WIDE)
            }.forEach { counts[it.player] = counts.getOrElse(it.player) { 0 } + 1 }
        }
        val squad = start(0).home
        val forward = counts.getValue(squad.team.player(squad.lineup.last()).name)
        squad.lineup.drop(1).take(2).forEach { assertTrue(forward > counts.getValue(squad.team.player(it).name) * 2) }
    }
    @Test fun individualAttackAndGoalkeeperAffectGoals() {
        fun goals(attack: Int, keeping: Int): Int = (0 until 1500).sumOf { seed ->
            val base = start(seed)
            val homeTeam = base.home.team.copy(players = base.home.team.players.map {
                if (it.position == Position.GK) it else it.copy(attack = attack)
            })
            val awayTeam = base.away.team.copy(players = base.away.team.players.map {
                if (it.position == Position.GK) it.copy(keeping = keeping) else it
            })
            MatchEngine.finish(base.copy(home = base.home.copy(team = homeTeam), away = base.away.copy(team = awayTeam)), false).homeStats.goals
        }
        val weak = goals(35, 68)
        val strong = goals(85, 68)
        val keeper = goals(85, 95)
        println("Finishing: weak=$weak strong=$strong keeper95=$keeper")
        assertTrue(strong > weak * 2)
        assertTrue(keeper < strong)
    }
    @Test fun tacticsHaveSituationalValueAtEnd() {
        fun outcomes(leading: Boolean, tactic: Tactic): Pair<Int, Int> {
            var wins = 0
            var unbeaten = 0
            repeat(5000) { seed ->
                val base = start(seed)
                val end = MatchEngine.finish(base.copy(tick = 9, elapsedMinute = 67, possessionSum = 4.5,
                    home = base.home.copy(tactic = tactic),
                    homeStats = if (leading) Stats(1, 1, 1) else Stats(),
                    awayStats = if (leading) Stats() else Stats(1, 1, 1)), false)
                if (end.homeStats.goals > end.awayStats.goals) wins++
                if (end.homeStats.goals >= end.awayStats.goals) unbeaten++
            }
            return wins to unbeaten
        }
        val protect = outcomes(true, Tactic.DEFENSIVE)
        val risk = outcomes(true, Tactic.OFFENSIVE)
        val attack = outcomes(false, Tactic.OFFENSIVE)
        val defend = outcomes(false, Tactic.DEFENSIVE)
        println("Late: protect=$protect risk=$risk attack=$attack defend=$defend")
        assertTrue(protect.first > risk.first)
        assertTrue(attack.second > defend.second)
    }
    @Test fun activityIncreasesWithoutAlwaysScoring() {
        var goals = 0
        var scoreless = 0
        repeat(2000) { seed ->
            val end = MatchEngine.finish(start(seed), false)
            val total = end.homeStats.goals + end.awayStats.goals
            goals += total
            if (total == 0) scoreless++
        }
        println("Activity: goals=$goals scoreless=$scoreless / 2000")
        assertTrue(goals / 2000.0 in 2.0..5.0)
        assertTrue(scoreless in 1..299)
    }
    @Test fun actualShooterSkillChangesConversionWithinOneTeam() {
        val shots = intArrayOf(0, 0)
        val goals = intArrayOf(0, 0)
        repeat(1500) { seed ->
            val base = start(seed)
            val ids = base.home.lineup.takeLast(2)
            val team = base.home.team.copy(players = base.home.team.players.map {
                when (it.id) { ids[0] -> it.copy(attack = 95); ids[1] -> it.copy(attack = 35); else -> it }
            })
            val home = base.home.copy(team = team, formation = Formation.F212)
            MatchEngine.finish(base.copy(home = home), false).events.filter { it.home }.forEach { event ->
                ids.forEachIndexed { index, id ->
                    if (event.player == team.player(id).name && event.kind in listOf(EventKind.GOAL, EventKind.SAVE, EventKind.WIDE)) {
                        shots[index]++
                        if (event.kind == EventKind.GOAL) goals[index]++
                    }
                }
            }
        }
        assertTrue(shots[0] > shots[1] && shots[1] > 0)
        assertTrue(goals[0].toDouble() / shots[0] > goals[1].toDouble() / shots[1])
    }
    @Test fun coachedAndUncoachedBothPreserveQuickDirectedParity() {
        listOf(true, false).forEach { coach -> repeat(100) { seed ->
            var directed = start(seed)
            repeat(12) { directed = MatchEngine.advance(directed, coach) }
            assertEquals(MatchEngine.finish(start(seed), coach), directed)
        } }
    }
}
