package me.globalscore.game

import java.io.File
import java.nio.file.Files
import kotlin.math.roundToInt
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import me.globalscore.game.career.*
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.domain.*
import me.globalscore.game.presentation.playerDisplayName

class AngloPlayersTest {
    private val directory: File get() = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
        .flatMap { root -> listOf(File(root, "src/commonMain/composeResources/files/kopa"), File(root, "game/src/commonMain/composeResources/files/kopa"), File(root, "mobile/game/src/commonMain/composeResources/files/kopa")).asSequence() }
        .first { File(it, "leagues.json").isFile }
    private fun document(league: String) = File(directory, "players/$league.json").readText()
    private fun catalog(documents: List<String> = listOf(document("spain"), document("anglo"))) = KopaCatalog.decode(
        File(directory, "leagues.json").readText(), File(directory, "teams.json").readText(), documents)

    @Test fun bothLeaguesHaveCompleteIndependentRostersAndUniqueIdentifiers() {
        val catalog = catalog()
        assertEquals(420, catalog.players.size)
        assertEquals(420, catalog.players.map { it.id }.distinct().size)
        assertEquals(420, catalog.players.map { it.runtimeId }.distinct().size)
        assertEquals(420, catalog.players.map { it.name }.distinct().size)
        listOf("spain", "anglo").forEach { league ->
            val teams = catalog.teamsIn(league)
            assertEquals(14, teams.size)
            teams.forEach { team ->
                val players = catalog.players.filter { it.teamId == team.id }
                assertEquals(15, players.size)
                assertEquals(15, players.map { it.number }.distinct().size)
                assertEquals(mapOf(Position.GK to 2, Position.DEF to 4, Position.MID to 5, Position.ATT to 4), players.groupingBy { it.position }.eachCount())
            }
        }
        val spanish = catalog(listOf(document("spain")))
        assertEquals(spanish.players, catalog.players.filter { it.teamId in spanish.teamsIn("spain").map { team -> team.id } })
    }

    @Test fun everyAngloCareerUsesAllFourteenApprovedTeamsAndBestStartingPositions() {
        val catalog = catalog()
        catalog.teamsIn("anglo").forEachIndexed { seed, chosen ->
            val season = CareerRules.create(catalog, chosen.id, seed)
            assertEquals(chosen.id, season.userClub.teamId)
            assertEquals("anglo", season.leagueId)
            season.clubs.forEach { club ->
                val members = catalog.players.filter { it.teamId == club.teamId }.map { it.player() }
                assertEquals(members, club.squad.team.players)
                assertEquals(6, club.squad.lineup.size)
                assertEquals(9, club.squad.bench.size)
                club.squad.formation.positions.zip(club.squad.lineup).groupBy({ it.first }, { it.second }).forEach { (position, lineup) ->
                    val expected = members.filter { it.position == position }.sortedWith(compareByDescending<Player> { it.rating }.thenBy { it.number }).take(lineup.size).map { it.id }
                    assertEquals(expected, lineup)
                }
            }
            val book = CareerBook(listOf(season), season.id)
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        }
    }

    @Test fun approvedReplacementsHaveTheirOwnDorsalsRatingsAndShortNames() {
        val catalog = catalog()
        val united = catalog.players.filter { it.teamId == "anglo_manchester_united" }
        val liverpool = catalog.players.filter { it.teamId == "anglo_liverpool" }
        val santos = united.single { it.name == "Andrey Santos" }
        val ngumoha = liverpool.single { it.name == "Rio Ngumoha" }
        val nyoni = liverpool.single { it.name == "Trey Nyoni" }
        assertEquals(listOf(17, 81, 89), listOf(santos.number, santos.baseRating, santos.projection))
        assertEquals(listOf(73, 77, 92), listOf(ngumoha.number, ngumoha.baseRating, ngumoha.projection))
        assertEquals(listOf(42, 72, 87), listOf(nyoni.number, nyoni.baseRating, nyoni.projection))
        assertEquals(Position.MID, santos.position)
        assertEquals(Position.ATT, ngumoha.position)
        assertEquals(Position.MID, nyoni.position)
        assertTrue(catalog.players.none { it.name in setOf("Manuel Ugarte", "Cody Gakpo", "Wataru Endo") })
        assertEquals(listOf("Santos", "Ngumoha", "Nyoni"), listOf(santos, ngumoha, nyoni).map { playerDisplayName(it.name) })
    }

    @Test fun approvedRatingsAndDeclineArePreservedInSimulationAttributes() {
        val catalog = catalog()
        val members = catalog.players.filter { it.teamId in catalog.teamsIn("anglo").map { team -> team.id } }
        assertEquals(210, members.size)
        assertTrue(members.any { it.projection < it.baseRating })
        members.forEach { entry ->
            val player = entry.player()
            val simulated = when (player.position) {
                Position.GK -> player.keeping
                Position.DEF -> (.15 * player.attack + .25 * player.control + .60 * player.defense).roundToInt()
                Position.MID -> (.25 * player.attack + .50 * player.control + .25 * player.defense).roundToInt()
                Position.ATT -> (.60 * player.attack + .25 * player.control + .15 * player.defense).roundToInt()
            }
            assertEquals(entry.baseRating, simulated, entry.name)
            assertEquals(entry.baseRating, player.currentRating)
            assertEquals(entry.projection, player.projection)
        }
    }

    @Test fun newPlayersUsePositionPenaltiesAndAllPreparationSwaps() {
        val season = CareerRules.create(catalog(), "anglo_manchester_united", 33)
        val squad = season.prepared
        val field = squad.lineup[1]
        val attacker = squad.team.players.first { it.position == Position.ATT && it.id !in squad.lineup }
        val changed = squad.exchange(field, attacker.id)
        assertEquals(attacker.effectiveRating(Position.DEF), changed.effectiveRating(1))
        assertTrue(changed.effectiveRating(1) < attacker.rating)
        assertEquals(squad, changed.exchange(field, attacker.id))
        val movedBench = squad.exchange(squad.bench.first().id, squad.bench.last().id)
        assertEquals(squad.bench.last(), movedBench.bench.first())
        assertEquals(squad.lineup, movedBench.lineup)
        val keeper = squad.team.players.first { it.position == Position.GK && it.id !in squad.lineup }
        assertFailsWith<IllegalArgumentException> { squad.exchange(field, keeper.id) }
        assertEquals(keeper.id, squad.exchange(squad.lineup[0], keeper.id).lineup[0])
    }

    @Test fun oldAngloAndSpanishCareersKeepPlayersOrderResultsAndActiveMatch() = runBlocking {
        val oldCatalog = catalog(listOf(document("spain")))
        var oldAnglo = CareerRules.create(oldCatalog, "anglo_manchester_united", 610)
        assertTrue(oldAnglo.prepared.team.players.all { it.catalogId == null })
        val prepared = oldAnglo.prepared.exchange(oldAnglo.prepared.bench.first().id, oldAnglo.prepared.bench.last().id)
        oldAnglo = oldAnglo.copy(prepared = prepared)
        val completed = MatchEngine.finishAutomatic(MatchState(prepared, oldAnglo.rival, requireNotNull(oldAnglo.next).seed))
        oldAnglo = CareerRules.completeRound(oldAnglo.copy(active = completed), 0, completed)
        var active = MatchState(oldAnglo.prepared, oldAnglo.rival, requireNotNull(oldAnglo.next).seed, rulesVersion = 2)
        repeat(3) { active = MatchEngine.advance(active) }
        oldAnglo = oldAnglo.copy(active = active)
        val spanish = CareerRules.create(oldCatalog, "spain_real_madrid", 611)
        val book = CareerBook(listOf(oldAnglo, spanish), oldAnglo.id)
        val dir = Files.createTempDirectory("kopa-anglo-existing").toFile()
        try {
            val store = AndroidCareerStore(dir)
            store.save(book)
            assertEquals(420, catalog().players.size)
            val restored = store.load().book
            assertEquals(book, restored)
            assertEquals(1, restored.selected!!.round)
            assertEquals(MatchEngine.finish(active), MatchEngine.finish(restored.selected!!.active!!))
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(restored)))
            val newCareer = CareerRules.create(catalog(), "anglo_manchester_united", 612)
            assertTrue(newCareer.prepared.team.players.all { it.catalogId != null })
            assertNotEquals(oldAnglo.prepared.team.players, newCareer.prepared.team.players)
        } finally { dir.deleteRecursively() }
    }

    @Test fun completeNewAngloRoundSurvivesDiskSaveWithAllPlayerMetadata() = runBlocking {
        val original = CareerRules.create(catalog(), "anglo_liverpool", 620)
        val squad = original.prepared.exchange(original.prepared.bench[0].id, original.prepared.bench[1].id)
        val season = original.copy(prepared = squad)
        val match = MatchEngine.finishAutomatic(MatchState(squad, season.rival, requireNotNull(season.next).seed))
        val completed = CareerRules.completeRound(season.copy(active = match), 0, match)
        val book = CareerBook(listOf(completed), completed.id)
        val dir = Files.createTempDirectory("kopa-anglo-new").toFile()
        try {
            val store = AndroidCareerStore(dir)
            store.save(book)
            assertEquals(book, store.load().book)
            assertEquals(7, completed.results.size)
            assertEquals(squad.playerOrder, completed.prepared.playerOrder)
            assertTrue(completed.clubs.flatMap { it.squad.team.players }.all { it.catalogId != null })
        } finally { dir.deleteRecursively() }
    }

    @Test fun unloadedRegionsKeepTheirPrototypeRosters() {
        val catalog = catalog()
        catalog.teams.filter { it.leagueId !in setOf("spain", "anglo") }.forEach { team ->
            val season = CareerRules.create(catalog, team.id, 99)
            assertTrue(season.clubs.flatMap { it.squad.team.players }.all { it.catalogId == null })
        }
    }

    @Test fun invalidDocumentsAndCrossLeagueIdentifierCollisionsAreRejected() {
        val spanish = document("spain")
        val original = Json.parseToJsonElement(document("anglo")).jsonObject
        val players = original.getValue("players").jsonArray
        fun changed(change: (JsonObject) -> JsonObject): String {
            val updated = players.toMutableList()
            updated[0] = change(updated[0].jsonObject)
            return JsonObject(original + ("players" to JsonArray(updated))).toString()
        }
        fun checkRejected(anglo: String) {
            assertFailsWith<IllegalArgumentException> { catalog(listOf(spanish, anglo)) }
        }
        assertFailsWith<IllegalArgumentException> { catalog(listOf(spanish, spanish)) }
        checkRejected(JsonObject(original + ("leagueId" to JsonPrimitive("unknown"))).toString())
        checkRejected(JsonObject(original + ("leagueId" to JsonPrimitive("spain"))).toString())
        checkRejected(JsonObject(original + ("version" to JsonPrimitive(99))).toString())
        checkRejected(JsonObject(original + ("players" to JsonArray(players.drop(1)))).toString())
        checkRejected(JsonObject(original + ("players" to JsonArray(emptyList()))).toString())
        val spanishPlayer = Json.parseToJsonElement(spanish).jsonObject.getValue("players").jsonArray[0].jsonObject
        listOf("id", "runtimeId").forEach { key ->
            checkRejected(changed { JsonObject(it + (key to spanishPlayer.getValue(key))) })
        }
        checkRejected(changed { JsonObject(it + ("number" to players[1].jsonObject.getValue("number"))) })
        checkRejected(changed { JsonObject(it + ("teamId" to spanishPlayer.getValue("teamId"))) })
        checkRejected(changed { JsonObject(it + ("position" to JsonPrimitive("ATT"))) })
        checkRejected(changed { JsonObject(it + ("projection" to JsonPrimitive(0))) })
    }
}
