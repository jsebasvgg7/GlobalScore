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

class SpainPlayersTest {
    private val directory: File get() = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
        .flatMap { root -> listOf(File(root, "src/commonMain/composeResources/files/kopa"), File(root, "game/src/commonMain/composeResources/files/kopa"), File(root, "mobile/game/src/commonMain/composeResources/files/kopa")).asSequence() }
        .first { File(it, "leagues.json").isFile }
    private fun catalog(players: String = File(directory, "players/spain.json").readText()) = KopaCatalog.decode(
        File(directory, "leagues.json").readText(), File(directory, "teams.json").readText(), players)

    @Test fun allRegionalClubsUseApprovedPlayersRegardlessOfChosenClub() {
        val catalog = catalog()
        assertEquals(210, catalog.players.size)
        val clubs = catalog.teamsIn("spain")
        clubs.forEachIndexed { seed, chosen ->
            val season = CareerRules.create(catalog, chosen.id, seed)
            season.clubs.forEach { club ->
                val expected = catalog.players.filter { it.teamId == club.teamId }.map { it.player() }
                assertEquals(expected, club.squad.team.players)
                assertEquals(listOf(Position.GK, Position.DEF, Position.DEF, Position.MID, Position.MID, Position.ATT), club.squad.lineup.map { club.squad.team.player(it).position })
                Formation.F221.positions.zip(club.squad.lineup).groupBy({ it.first }, { it.second }).forEach { (position, selected) ->
                    val best = expected.filter { it.position == position }.sortedWith(compareByDescending<Player> { it.rating }.thenBy { it.number }).take(selected.size)
                    assertEquals(best.map { it.id }, selected)
                }
                assertEquals(9, expected.count { it.id !in club.squad.lineup })
            }
        }
        val madrid = catalog.players.filter { it.teamId == "spain_real_madrid" }
        assertTrue(madrid.any { it.name == "Yan Diomande" && it.number == 25 && it.baseRating == 81 && it.projection == 91 })
        assertTrue(madrid.none { it.name == "Rodrygo" })
        catalog.teams.filter { it.leagueId != "spain" }.forEach { team ->
            assertTrue(CareerRules.create(catalog, team.id, 100).userClub.squad.team.players.all { it.catalogId == null })
        }
    }

    @Test fun approvedRatingsMatchSimulationAttributesAndAllowDecline() {
        val catalog = catalog()
        assertTrue(catalog.players.any { it.projection < it.baseRating })
        catalog.players.forEach { entry ->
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
    }

    @Test fun swapsAndFullCareerPersistPlayerMetadata() = runBlocking {
        val catalog = catalog()
        var season = CareerRules.create(catalog, "spain_real_madrid", 808)
        val squad = season.prepared
        val keeper = squad.team.players.first { it.position == Position.GK && it.id !in squad.lineup }
        val field = squad.team.players.first { it.position != Position.GK && it.id !in squad.lineup }
        assertFailsWith<IllegalArgumentException> { squad.replace(0, field.id, false) }
        assertFailsWith<IllegalArgumentException> { squad.replace(1, keeper.id, false) }
        season = season.copy(prepared = squad.replace(0, keeper.id, false).replace(1, field.id, false))
        val active = MatchEngine.finishAutomatic(MatchState(season.prepared, season.rival, requireNotNull(season.next).seed))
        season = CareerRules.completeRound(season.copy(active = active), 0, active)
        val book = CareerBook(listOf(season), season.id)
        val dir = Files.createTempDirectory("kopa-spain-players").toFile()
        try {
            val store = AndroidCareerStore(dir)
            store.save(book)
            assertEquals(book, store.load().book)
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        } finally { dir.deleteRecursively() }
    }

    @Test fun currentRatingIsStoredIndependentlyFromBaseAndProjection() {
        val season = CareerRules.create(catalog(), "spain_real_madrid", 64)
        val roster = season.prepared.team.players.mapIndexed { index, player ->
            if (index == 0) player.copy(currentRating = player.baseRating - 2) else player
        }
        val squad = season.prepared.copy(team = season.prepared.team.copy(players = roster))
        val updated = season.copy(clubs = season.clubs.map { if (it.id == 0) it.copy(squad = squad) else it }, prepared = squad)
        val book = CareerBook(listOf(updated), updated.id)
        assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        assertNotEquals(roster[0].baseRating, roster[0].rating)
    }

    @Test fun legacyPlayersKeepIdentityAttributesLineupsAndProgress() {
        val catalog = KopaCatalog.decode(File(directory, "leagues.json").readText(), File(directory, "teams.json").readText())
        val original = CareerRules.create(catalog, "spain_real_madrid", 43)
        val active = MatchEngine.finishAutomatic(MatchState(original.prepared, original.rival, requireNotNull(original.next).seed))
        val season = CareerRules.completeRound(original.copy(active = active), 0, active)
        val book = CareerBook(listOf(season), season.id)
        fun legacy(value: JsonElement): JsonElement = when (value) {
            is JsonObject -> JsonObject(value.filterKeys { it !in setOf("baseRating", "currentRating", "projection", "catalogId") }.mapValues { legacy(it.value) })
            is JsonArray -> JsonArray(value.map { legacy(it) })
            else -> value
        }
        val decoded = CareerCodec.decode(legacy(Json.parseToJsonElement(CareerCodec.encode(book))).toString())
        assertEquals(book, decoded)
        assertEquals(1, decoded.selected?.round)
        assertTrue(decoded.selected!!.clubs.flatMap { it.squad.team.players }.all { it.catalogId == null })
    }

    @Test fun malformedPlayerCatalogsFailBeforeCreatingACareer() {
        val original = Json.parseToJsonElement(File(directory, "players/spain.json").readText()).jsonObject
        val players = original.getValue("players").jsonArray
        fun changed(change: (JsonObject) -> JsonObject): String {
            val updated = players.toMutableList()
            updated[0] = change(updated[0].jsonObject)
            return JsonObject(original + ("players" to JsonArray(updated))).toString()
        }
        listOf("id", "runtimeId", "number").forEach { key ->
            assertFailsWith<IllegalArgumentException> { catalog(changed { JsonObject(it + (key to players[1].jsonObject.getValue(key))) }) }
        }
        assertFailsWith<IllegalArgumentException> { catalog(changed { JsonObject(it + ("teamId" to JsonPrimitive("unknown"))) }) }
        assertFailsWith<IllegalArgumentException> { catalog(changed { JsonObject(it + ("projection" to JsonPrimitive(0))) }) }
        assertFailsWith<IllegalArgumentException> { catalog(changed { JsonObject(it + ("position" to JsonPrimitive("ATT"))) }) }
        assertFailsWith<IllegalArgumentException> { catalog(JsonObject(original + ("players" to JsonArray(players.drop(1)))).toString()) }
        assertFailsWith<IllegalArgumentException> { catalog(JsonObject(original + ("players" to JsonArray(emptyList()))).toString()) }
    }
}
