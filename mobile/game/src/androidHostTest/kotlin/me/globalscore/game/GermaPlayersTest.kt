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

class GermaPlayersTest {
    private val directory: File get() = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
        .flatMap { root -> listOf(File(root, "src/commonMain/composeResources/files/kopa"), File(root, "game/src/commonMain/composeResources/files/kopa"), File(root, "mobile/game/src/commonMain/composeResources/files/kopa")).asSequence() }
        .first { File(it, "leagues.json").isFile }
    private fun document(league: String) = File(directory, "players/$league.json").readText()
    private fun catalog(documents: List<String> = listOf(document("spain"), document("anglo"), document("calcio"), document("germa"))) = KopaCatalog.decode(
        File(directory, "leagues.json").readText(), File(directory, "teams.json").readText(), documents)

    @Test fun fourLeaguesHaveCompleteRostersWithIndependentStableIdentifiers() {
        val catalog = catalog()
        assertEquals(840, catalog.players.size)
        assertEquals(840, catalog.players.map { it.id }.distinct().size)
        assertEquals(840, catalog.players.map { it.runtimeId }.distinct().size)
        assertEquals(840, catalog.players.map { it.name }.distinct().size)
        listOf("spain", "anglo", "calcio", "germa").forEach { league ->
            val clubs = catalog.teamsIn(league)
            assertEquals(14, clubs.size)
            clubs.forEach { team ->
                val players = catalog.players.filter { it.teamId == team.id }
                assertEquals(15, players.size)
                assertEquals(15, players.map { it.number }.distinct().size)
                assertEquals(mapOf(Position.GK to 2, Position.DEF to 4, Position.MID to 5, Position.ATT to 4), players.groupingBy { it.position }.eachCount())
            }
        }
        val oldCatalog = catalog(listOf(document("spain"), document("anglo"), document("calcio")))
        assertEquals(oldCatalog.players, catalog.players.filter { it.teamId !in catalog.teamsIn("germa").map { team -> team.id } })
        catalog.teams.filter { it.leagueId in setOf("jogo") }.forEach { team ->
            assertTrue(CareerRules.create(catalog, team.id, 77).clubs.flatMap { it.squad.team.players }.all { it.catalogId == null })
        }
    }

    @Test fun allFourteenNewGermaCareersUseTheirApprovedRostersAndBestStartingPositions() {
        val catalog = catalog()
        catalog.teamsIn("germa").forEachIndexed { seed, chosen ->
            val season = CareerRules.create(catalog, chosen.id, seed)
            assertEquals("germa", season.leagueId)
            assertEquals("Germa League", season.leagueName)
            assertEquals(chosen.id, season.userClub.teamId)
            assertEquals(catalog.teamsIn("germa").map { it.id }.toSet(), season.clubs.map { it.teamId }.toSet())
            season.clubs.forEach { club ->
                val players = catalog.players.filter { it.teamId == club.teamId }.map { it.player() }
                assertEquals(players, club.squad.team.players)
                assertEquals(9, club.squad.bench.size)
                club.squad.formation.positions.zip(club.squad.lineup).groupBy({ it.first }, { it.second }).forEach { (position, selected) ->
                    assertEquals(players.filter { it.position == position }.sortedWith(compareByDescending<Player> { it.rating }.thenBy { it.number }).take(selected.size).map { it.id }, selected)
                }
            }
            val book = CareerBook(listOf(season), season.id)
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        }
    }

    @Test fun approvedRatingsAllowDeclineAndOliseIsANaturalAttacker() {
        val catalog = catalog()
        val members = catalog.players.filter { it.teamId in catalog.teamsIn("germa").map { team -> team.id } }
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
            assertEquals(entry.baseRating, player.rating)
            assertEquals(entry.projection, player.projection)
        }
        val olise = members.single { it.name == "Michael Olise" }
        assertEquals(Position.ATT, olise.position)
        assertEquals(listOf(17, 89, 94), listOf(olise.number, olise.baseRating, olise.projection))
    }

    @Test fun swapsPositionPenaltiesAndCompletedRoundSurviveDiskSave() = runBlocking {
        var season = CareerRules.create(catalog(), "germa_bayern_munchen", 740)
        val initial = season.prepared
        val incoming = initial.bench.first { it.position == Position.ATT }
        val squad = initial.exchange(initial.bench.first().id, initial.bench.last().id).exchange(initial.lineup[1], incoming.id)
        assertEquals(incoming.effectiveRating(Position.DEF), squad.effectiveRating(1))
        assertTrue(squad.effectiveRating(1) < incoming.rating)
        val keeper = squad.bench.first { it.position == Position.GK }
        assertFailsWith<IllegalArgumentException> { squad.exchange(squad.lineup[1], keeper.id) }
        assertEquals(keeper.id, squad.exchange(squad.lineup[0], keeper.id).lineup[0])
        season = season.copy(prepared = squad)
        val active = MatchEngine.finishAutomatic(MatchState(squad, season.rival, requireNotNull(season.next).seed))
        val completed = CareerRules.completeRound(season.copy(active = active), 0, active)
        val book = CareerBook(listOf(completed), completed.id)
        val dir = Files.createTempDirectory("kopa-germa-new").toFile()
        try {
            val store = AndroidCareerStore(dir)
            store.save(book)
            assertEquals(book, store.load().book)
            assertEquals(1, completed.round)
            assertEquals(7, completed.results.size)
            assertEquals(squad.playerOrder, completed.prepared.playerOrder)
            assertTrue(completed.clubs.flatMap { it.squad.team.players }.all { it.catalogId != null })
        } finally { dir.deleteRecursively() }
    }

    @Test fun existingCareersKeepTheirPlayersBenchOrderResultsAndActiveMatch() = runBlocking {
        val oldCatalog = catalog(listOf(document("spain"), document("anglo"), document("calcio")))
        var oldGerma = CareerRules.create(oldCatalog, "germa_bayern_munchen", 750)
        assertTrue(oldGerma.prepared.team.players.all { it.catalogId == null })
        val prepared = oldGerma.prepared.exchange(oldGerma.prepared.bench.first().id, oldGerma.prepared.bench.last().id)
        oldGerma = oldGerma.copy(prepared = prepared)
        val completed = MatchEngine.finishAutomatic(MatchState(prepared, oldGerma.rival, requireNotNull(oldGerma.next).seed))
        oldGerma = CareerRules.completeRound(oldGerma.copy(active = completed), 0, completed)
        var active = MatchState(oldGerma.prepared, oldGerma.rival, requireNotNull(oldGerma.next).seed, rulesVersion = 2)
        repeat(3) { active = MatchEngine.advance(active) }
        oldGerma = oldGerma.copy(active = active)
        val spanish = CareerRules.create(oldCatalog, "spain_real_madrid", 751)
        val anglo = CareerRules.create(oldCatalog, "anglo_manchester_united", 752)
        val book = CareerBook(listOf(oldGerma, spanish, anglo), oldGerma.id)
        val dir = Files.createTempDirectory("kopa-germa-existing").toFile()
        try {
            val store = AndroidCareerStore(dir)
            store.save(book)
            assertEquals(840, catalog().players.size)
            val restored = store.load().book
            assertEquals(book, restored)
            assertEquals(1, restored.selected!!.round)
            assertEquals(MatchEngine.finish(active), MatchEngine.finish(restored.selected!!.active!!))
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(restored)))
            assertTrue(CareerRules.create(catalog(), "germa_bayern_munchen", 753).prepared.team.players.all { it.catalogId != null })
            assertTrue(restored.selected!!.prepared.team.players.all { it.catalogId == null })
        } finally { dir.deleteRecursively() }
    }

    @Test fun malformedGermaDocumentsAndCrossLeagueCollisionsAreRejected() {
        val spanish = document("spain")
        val anglo = document("anglo")
        val calcio = document("calcio")
        val original = Json.parseToJsonElement(document("germa")).jsonObject
        val players = original.getValue("players").jsonArray
        fun changed(change: (JsonObject) -> JsonObject): String {
            val updated = players.toMutableList()
            updated[0] = change(updated[0].jsonObject)
            return JsonObject(original + ("players" to JsonArray(updated))).toString()
        }
        fun checkRejected(germa: String) {
            assertFailsWith<IllegalArgumentException> { catalog(listOf(spanish, anglo, calcio, germa)) }
        }
        assertFailsWith<IllegalArgumentException> { catalog(listOf(spanish, anglo, calcio, document("germa"), document("germa"))) }
        checkRejected(JsonObject(original + ("players" to JsonArray(players.drop(1)))).toString())
        checkRejected(JsonObject(original + ("players" to JsonArray(emptyList()))).toString())
        checkRejected(JsonObject(original + ("leagueId" to JsonPrimitive("anglo"))).toString())
        checkRejected(JsonObject(original + ("version" to JsonPrimitive(99))).toString())
        for (other in listOf(spanish, anglo, calcio)) {
            val foreignPlayer = Json.parseToJsonElement(other).jsonObject.getValue("players").jsonArray[0].jsonObject
            for (key in listOf("id", "runtimeId", "teamId")) {
                checkRejected(changed { JsonObject(it + (key to foreignPlayer.getValue(key))) })
            }
        }
        checkRejected(changed { JsonObject(it + ("number" to players[1].jsonObject.getValue("number"))) })
        checkRejected(changed { JsonObject(it + ("position" to JsonPrimitive("ATT"))) })
        checkRejected(changed { JsonObject(it + ("projection" to JsonPrimitive(0))) })
    }
}
