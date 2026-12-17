package me.globalscore.app.features.logbook

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

class LogbookStateTest {
    private fun player(id: String, goals: Int, order: Int, assists: Int = 0, mvp: Int = 0) = buildJsonObject {
        put("id", id); put("name", "Jugador $id"); put("g", goals); put("a", assists); put("mvp", mvp)
        put("sort_order", order); put("created_at", "2026-12-01T00:00:00Z")
    }

    private fun team(
        players: List<JsonObject> = emptyList(), mode: String? = null,
        wins: Int = 0, draws: Int = 0, losses: Int = 0, against: Int = 0, ownGoals: Int = 0, archived: Int = 0,
    ) = buildJsonObject {
        put("id", "team"); put("name", "Equipo")
        put("gan", wins); put("emp", draws); put("per", losses); put("gc", against)
        put("rival", ownGoals); put("archived", archived)
        if (mode != null) put("player_order_mode", mode)
        put("libreta_players", JsonArray(players))
    }

    private fun member(id: String, team: JsonObject?) = buildJsonObject {
        put("user_id", id); put("user_name", id); put("team", team ?: JsonNull)
    }

    private fun room(status: String, a: JsonObject?, b: JsonObject?, points: JsonObject? = null) = LogbookRoom(buildJsonObject {
        put("status", status); put("members", JsonArray(listOf(member("a", a), member("b", b))))
        if (points != null) put("final_points", points)
    })

    private fun listedRoom(id: String?, status: String, pinned: Boolean) = buildJsonObject {
        if (id != null) put("id", id)
        put("status", status); put("pinned", pinned); put("code", "ABC123"); put("my_team_name", "Equipo")
    }

    @Test
    fun existingTeamsKeepTheirSavedOrderWhenGoalsChange() {
        val original = LogbookTeam(team(listOf(player("second", 50, 2), player("first", 1, 1))))
        assertEquals(LogbookPlayerOrder.Manual, original.playerOrder)
        assertEquals(listOf("first", "second"), original.players.map { it.id })
        val updated = original.withCounter("second", LogbookCounter.Goals, 100)
        assertEquals(listOf("first", "second"), updated.players.map { it.id })
        assertEquals(100, updated.players.last().count(LogbookCounter.Goals))
    }

    @Test
    fun newTeamsSortByGoalsAndRecomputeAfterCounterChanges() {
        val original = LogbookTeam(team(listOf(player("first", 2, 1), player("second", 5, 2)), "goals"))
        assertEquals(listOf("second", "first"), original.players.map { it.id })
        val updated = original.withCounter("first", LogbookCounter.Goals, 6)
        assertEquals(listOf("first", "second"), updated.players.map { it.id })
        assertEquals(LogbookPlayerOrder.Goals, updated.playerOrder)
        assertEquals(11L, updated.goalsFor)
    }

    @Test
    fun automaticTiesHaveStableOrderRegardlessOfResponseOrder() {
        val players = listOf(player("c", 3, 2), player("b", 3, 1), player("a", 3, 1))
        val first = LogbookTeam(team(players, "goals"))
        val second = LogbookTeam(team(players.reversed(), "goals"))
        assertEquals(listOf("a", "b", "c"), first.players.map { it.id })
        assertEquals(first.players.map { it.id }, second.players.map { it.id })
    }

    @Test
    fun savedManualModeSurvivesReloadAndFurtherGoalChanges() {
        val saved = team(listOf(player("chosen", 1, 1), player("scorer", 20, 2), player("new", 30, 3)), "manual")
        val reloaded = LogbookTeam(saved).withCounter("scorer", LogbookCounter.Goals, 50)
        assertEquals(listOf("chosen", "scorer", "new"), reloaded.players.map { it.id })
        assertEquals(LogbookPlayerOrder.Manual, logbookPlayerOrder("unknown"))
    }

    @Test
    fun scorerNavigationUsesIdEvenAfterAutomaticReordering() {
        val original = LogbookTeam(team(listOf(player("a", 3, 1), player("b", 5, 2)), "goals"))
        val target = requireNotNull(logbookTopScorer(original)).id
        val changed = original.withCounter("a", LogbookCounter.Goals, 6)
        assertEquals("b", logbookPlayerToFocus(changed, target)?.id)
        assertEquals("a", logbookTopScorer(changed)?.id)
        assertNull(logbookPlayerToFocus(changed, "deleted"))
        assertNull(logbookTopScorer(LogbookTeam(team())))
        assertNull(logbookTopScorer(LogbookTeam(team(listOf(player("zero", 0, 1))))))
    }

    @Test
    fun goalsAndDifferenceRemainDerivedIncludingArchivedAndOwnGoals() {
        val original = LogbookTeam(team(listOf(player("a", 5, 1), player("b", 2, 2)), against = 4, ownGoals = 3, archived = 6))
        assertEquals(16L, original.goalsFor)
        assertEquals(12L, original.difference)
        val changed = original.withCounter(null, LogbookCounter.Conceded, 20)
        assertEquals(16L, changed.goalsFor)
        assertEquals(-4L, changed.difference)
    }

    @Test
    fun countersAndHundredCyclesRemainBounded() {
        assertEquals(0, logbookCounterValue(0, -1))
        assertEquals(Int.MAX_VALUE, logbookCounterValue(Int.MAX_VALUE, 1))
        assertEquals(0, logbookCounterValue(10, Int.MIN_VALUE))
        listOf(0L, 99L, 100L, 101L, 199L, 200L, 201L).forEach { value ->
            val progress = logbookProgress(value)
            val expectedStart = when { value < 100 -> 0L; value < 200 -> 100L; else -> 200L }
            assertEquals(expectedStart, progress.start)
            assertEquals(expectedStart + 100, progress.end)
            assertTrue(progress.fraction >= 0f && progress.fraction < 1f)
        }
        assertEquals(0.99f, logbookProgress(99).fraction)
        assertEquals(0f, logbookProgress(100).fraction)
        assertEquals(0.01f, logbookProgress(101).fraction)
        assertEquals(6_442_450_900L, logbookProgress(Int.MAX_VALUE.toLong() * 3).start)
    }

    @Test
    fun pinnedRoomOnlyIncludesExplicitOngoingPins() {
        val rows = listOf(
            listedRoom("old", "finished", true), listedRoom("cancelled", "cancelled", true),
            listedRoom("unmarked", "active", false), listedRoom(null, "active", true),
            listedRoom("wanted", "waiting", true),
        )
        assertEquals("wanted", logbookPinnedRoom(rows)?.id)
        assertEquals("ABC123", logbookPinnedRoom(rows)?.code)
        assertNull(logbookPinnedRoom(rows.dropLast(1)))
        assertNull(logbookPinnedRoom(emptyList()))
        assertEquals("active", logbookPinnedRoom(listOf(listedRoom("live", "active", true)))?.status)
    }

    @Test
    fun roomActionsRespectLifecycle() {
        assertFalse(logbookRoomAllows("waiting", LogbookRoomAction.Finish))
        assertTrue(logbookRoomAllows("waiting", LogbookRoomAction.Cancel))
        assertTrue(logbookRoomAllows("active", LogbookRoomAction.Finish))
        assertTrue(logbookRoomAllows("active", LogbookRoomAction.Cancel))
        listOf("finished", "cancelled", "unknown").forEach { status ->
            assertFalse(logbookRoomAllows(status, LogbookRoomAction.Finish))
            assertFalse(logbookRoomAllows(status, LogbookRoomAction.Cancel))
        }
    }

    @Test
    fun roomComparisonKeepsNineCriteriaAndLowerConcededAndLossesWin() {
        val a = team(listOf(player("a", 5, 1, assists = 3, mvp = 2)), wins = 2, losses = 1, against = 1)
        val b = team(listOf(player("b", 2, 1, assists = 1, mvp = 1)), wins = 1, losses = 2, against = 4)
        val standings = logbookRoomStandings(room("active", a, b))
        assertEquals(listOf(9, 0), standings.map { it.points })
        assertEquals(listOf("1", "2"), standings.map { it.position })
        assertEquals(67L, standings.first().stats.winRate)
        assertEquals((0..8).toSet(), standings.first().awarded)
        assertTrue(standings.last().awarded.isEmpty())
    }

    @Test
    fun equalRoomScoresDisplayEqualsInsteadOfInventingAFirstPlace() {
        val standings = logbookRoomStandings(room("active", team(), team()))
        assertEquals(listOf(0, 0), standings.map { it.points })
        assertEquals(listOf("=", "="), standings.map { it.position })
        assertEquals(0L, standings.first().stats.winRate)
        assertTrue(standings.all { it.awarded.isEmpty() })
    }

    @Test
    fun finishedRoomsUseServerResultsEvenIfTeamsHaveSinceChanged() {
        val a = team(listOf(player("a", 50, 1)), wins = 20)
        val b = team()
        val result = logbookRoomStandings(room("finished", a, b, buildJsonObject { put("a", 1); put("b", 7) }))
        assertEquals(listOf("b", "a"), result.map { it.stats.member.id })
        assertEquals(listOf(7, 1), result.map { it.points })
        assertTrue(result.all { it.awarded.isEmpty() })
        assertEquals(listOf("1", "2"), result.map { it.position })
    }

    @Test
    fun missingFinalResultsAreNotReplacedWithLiveScores() {
        val result = logbookRoomStandings(room("finished", team(wins = 10), team()))
        assertTrue(result.all { it.points == null && it.position == "—" })
        assertTrue(logbookRoomStandings(room("cancelled", team(), team())).isEmpty())
        assertTrue(logbookRoomStandings(room("waiting", team(), null)).isEmpty())
        assertTrue(logbookRoomStandings(room("active", team(), null)).isEmpty())
    }

    @Test
    fun roomCardSelectionDoesNotDependOnRankingOrHostOrder() {
        val current = room("active", team(wins = 20), team())
        assertEquals("b", logbookRoomMember(current, "b", LogbookRoomSide.Mine)?.id)
        assertEquals("a", logbookRoomMember(current, "b", LogbookRoomSide.Rival)?.id)
        assertNull(logbookRoomMember(current, "stranger", LogbookRoomSide.Rival))
        val view = LogbookRoomView(LogbookRoomSection.Stats)
        assertEquals(LogbookRoomSection.Stats, view.flip().section)
        assertEquals(LogbookRoomSide.Rival, view.flip().side)
        assertEquals(view, view.flip().flip())
    }

    @Test
    fun ballonDorBreaksRoomTieWithExactlyOnePoint() {
        val room = LogbookRoom(buildJsonObject {
            put("status", "active")
            put("members", JsonArray(listOf(member("a", team()), member("b", team()))))
            put("ballon_dor", buildJsonObject { put("winner", buildJsonObject { put("user_id", "b"); put("name", "Ganador") }) })
        })
        val standings = logbookRoomStandings(room)
        assertEquals("b", standings.first().stats.member.id)
        assertEquals(listOf(1, 0), standings.map { it.points })
        assertEquals("1", standings.first().position)
    }

    @Test
    fun finishedBallonDorDoesNotDoubleCountTheSavedPoint() {
        val room = LogbookRoom(buildJsonObject {
            put("status", "finished")
            put("members", JsonArray(listOf(member("a", team()), member("b", team()))))
            put("final_points", buildJsonObject { put("a", 1); put("b", 0) })
            put("ballon_dor", buildJsonObject { put("winner", buildJsonObject { put("user_id", "a") }) })
        })
        assertEquals(listOf(1, 0), logbookRoomStandings(room).map { it.points })
    }

    @Test
    fun votingRequiresFiveCandidatesForEachMember() {
        fun ballot(count: Int) = LogbookBallot(buildJsonObject {
            put("candidates", buildJsonObject {
                put("a", JsonArray((1..5).map { player("a$it", 0, it) }))
                put("b", JsonArray((1..count).map { player("b$it", 0, it) }))
            })
        })
        val members = listOf(RoomMember(member("a", team())), RoomMember(member("b", team())))
        assertFalse(ballot(4).ready(members))
        assertTrue(ballot(5).ready(members))
        assertFalse(ballot(5).ready(members.take(1)))
    }
}
