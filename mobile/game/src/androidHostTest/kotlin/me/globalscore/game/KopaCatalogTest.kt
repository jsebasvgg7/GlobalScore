package me.globalscore.game

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import kotlin.test.*
import me.globalscore.game.data.KopaCatalog
import me.globalscore.game.career.*
import me.globalscore.game.domain.*

class KopaCatalogTest {
    private val directory: File get() = generateSequence(File(requireNotNull(System.getProperty("user.dir")))) { it.parentFile }
        .flatMap { root -> listOf(File(root, "src/commonMain/composeResources/files/kopa"), File(root, "game/src/commonMain/composeResources/files/kopa"), File(root, "mobile/game/src/commonMain/composeResources/files/kopa")).asSequence() }
        .first { File(it, "leagues.json").isFile }
    private fun catalog() = KopaCatalog.decode(File(directory, "leagues.json").readText(), File(directory, "teams.json").readText(), listOf(File(directory, "players/spain.json").readText(), File(directory, "players/anglo.json").readText(), File(directory, "players/calcio.json").readText(), File(directory, "players/germa.json").readText(), File(directory, "players/jogo.json").readText()))

    @Test fun spanishBirthDatesCanBeReadByStableIdFromOlderCareers() {
        val catalog = catalog()
        val riedel = catalog.players.single { it.id == "spain_rcd_espanyol_luca_riedel" }
        assertEquals("Clemens Riedel", riedel.name)
        assertEquals("2003-07-19", riedel.birthDate)
        assertEquals(1050, catalog.players.count { it.birthDate != null })
        val savedPlayer = riedel.player().copy(name = "Luca Riedel", birthDate = null, currentRating = 83)
        assertEquals("2003-07-19", catalog.birthDateFor(savedPlayer))
        assertEquals(83, savedPlayer.rating)
        val date = CareerDate.parseIso(assertNotNull(riedel.birthDate))
        assertEquals(22, date.ageOn(CareerDate(2026, 7, 18)))
        assertEquals(23, date.ageOn(CareerDate(2026, 7, 19)))
        assertFailsWith<IllegalArgumentException> { CareerDate.parseIso("2003-02-29") }
    }

    @Test fun madridQualityShowsMoreConsistentlyAgainstWeakerCatalogRivals() {
        val catalog = catalog()
        val madridTeam = catalog.teams.first { it.name == "Real Madrid" }
        val madrid = catalog.squad(madridTeam.id, 1000)
        val rivals = catalog.teamsIn(madridTeam.leagueId).filter { it.id != madridTeam.id }
            .mapIndexed { index, team -> catalog.squad(team.id, (index + 2) * 1000) }
        val close = rivals.minBy { kotlin.math.abs(it.rating - madrid.rating) }
        val weaker = rivals.minBy { it.rating }
        assertTrue(madrid.rating > weaker.rating)

        data class Outcomes(
            var wins: Int = 0, var draws: Int = 0, var losses: Int = 0,
            var goals: Int = 0, var conceded: Int = 0, var shots: Int = 0, var rivalShots: Int = 0
        ) {
            fun add(match: MatchState) {
                goals += match.homeStats.goals
                conceded += match.awayStats.goals
                shots += match.homeStats.shots
                rivalShots += match.awayStats.shots
                when {
                    match.homeStats.goals > match.awayStats.goals -> wins++
                    match.homeStats.goals < match.awayStats.goals -> losses++
                    else -> draws++
                }
            }
        }

        fun measure(rival: Squad, version: Int): Outcomes = Outcomes().apply {
            repeat(1200) { seed -> add(MatchEngine.finish(MatchState(madrid, rival, seed, rulesVersion = version))) }
        }

        val oldClose = measure(close, 3)
        val newClose = measure(close, 4)
        val oldWeak = measure(weaker, 3)
        val newWeak = measure(weaker, 4)
        println("Madrid (${madrid.rating}) vs ${close.team.name} (${close.rating}) · v3 $oldClose · v4 $newClose")
        println("Madrid (${madrid.rating}) vs ${weaker.team.name} (${weaker.rating}) · v3 $oldWeak · v4 $newWeak")
        assertTrue(newWeak.wins > oldWeak.wins)
        assertTrue(newWeak.wins > newClose.wins)
        assertTrue(newWeak.wins > newWeak.losses && newWeak.losses > 0)
        assertTrue(newClose.wins > 0 && newClose.losses > 0)
        fun measureBothSides(rival: Squad, version: Int): Outcomes = Outcomes().apply {
            repeat(900) { seed ->
                add(MatchEngine.finish(MatchState(madrid, rival, seed, rulesVersion = version), false))
                val reverse = MatchEngine.finish(MatchState(rival, madrid, seed, rulesVersion = version), false)
                add(reverse.copy(homeStats = reverse.awayStats, awayStats = reverse.homeStats))
            }
        }
        val previous = measureBothSides(weaker, 4)
        val current = measureBothSides(weaker, MatchEngine.VERSION)
        val balanced = measureBothSides(close, MatchEngine.VERSION)
        println("Both sides · weaker v4 $previous · weaker v5 $current · close v5 $balanced")
        assertTrue(current.wins > previous.wins && current.losses < previous.losses)
        assertTrue(current.wins > balanced.wins && current.losses > 0)
        assertTrue(balanced.wins > 0 && balanced.losses > 0)

    }

    @Test fun continentalQualificationUsesFourJogoClubsAndFiveFromEveryOtherRegion() {
        val catalog = catalog()
        val localClub = catalog.teamsIn("jogo").first()
        val initial = CareerRules.create(catalog, localClub.id, 574)
        val results = initial.fixtures.map { match ->
            Result(match.id, if (match.home < match.away) 1 else 0, if (match.away < match.home) 1 else 0)
        }
        val league = initial.copy(round = initial.totalRounds, results = results)
        val opponents = CareerKopa.regionalQualifiers(catalog, "jogo", league.seed)
        val kopa = CareerKopa.begin(league, opponents)
        val qualified = kopa.clubs.map { catalog.team(assertNotNull(it.teamId)) }
        assertEquals(mapOf("jogo" to 4, "anglo" to 5, "calcio" to 5, "germa" to 5, "spain" to 5),
            qualified.groupingBy { it.leagueId }.eachCount())
        assertEquals(24, qualified.map { it.id }.distinct().size)
        assertEquals(CareerRules.standings(league).take(4).map { it.club.teamId },
            qualified.filter { it.leagueId == "jogo" }.map { it.id })
        assertTrue(assertNotNull(kopa.pending).fixtures.any { it.involvesUser })
        assertEquals(0, kopa.results.size)
    }

    @Test fun shippedCatalogSupportsSolidAndBicolorShirtPalettes() {
        val catalog = catalog()
        assertEquals(5, catalog.leagues.size)
        assertEquals(70, catalog.teams.size)
        assertEquals(1050, catalog.players.size)
        assertTrue(catalog.teams.any { it.name == "VfL Wolfsburg" })
        assertTrue(catalog.teams.none { it.name.contains("Union Berlin") })
        assertTrue(catalog.teams.any { it.primary != it.secondary })
        listOf("Real Madrid", "Sevilla FC", "Chelsea", "Liverpool").forEach { name ->
            val team = catalog.teams.first { it.name == name }
            assertEquals(team.primary, team.secondary)
            assertEquals("solid", team.crestPattern)
        }
        assertEquals(0xFFFFFFFF.toInt(), catalog.teams.first { it.name == "Real Madrid" }.primary)
        assertNotEquals(catalog.teams.first { it.name == "FC Barcelona" }.primary, catalog.teams.first { it.name == "FC Barcelona" }.secondary)
        val raw = File(directory, "teams.json").readText()
        assertFalse(raw.contains("players"))
        assertFalse(raw.contains("level"))
    }
    @Test fun everyClubStartsWithExactlyItsThirteenRegionalRivals() {
        val catalog = catalog()
        catalog.teams.forEachIndexed { seed, team ->
            val season = CareerRules.create(catalog, team.id, seed)
            assertEquals(team.id, season.userClub.teamId)
            assertEquals(team.name, season.userClub.squad.team.name)
            assertEquals(team.primary, season.userClub.color)
            assertEquals(team.secondary, season.userClub.secondaryColor)
            assertEquals(team.leagueId, season.leagueId)
            assertEquals(catalog.teamsIn(team.leagueId).map { it.id }.toSet(), season.clubs.map { it.teamId }.toSet())
            assertEquals(26, season.fixtures.filter { it.home == 0 || it.away == 0 }.size)
            assertEquals(13, season.fixtures.filter { it.home == 0 || it.away == 0 }.map { if (it.home == 0) it.away else it.home }.distinct().size)
            val book = CareerBook(listOf(season), season.id)
            assertEquals(book, CareerCodec.decode(CareerCodec.encode(book)))
        }
    }
    @Test fun metadataSurvivesACompletedRoundInEachLeague() {
        val catalog = catalog()
        catalog.leagues.forEachIndexed { seed, league ->
            val season = CareerRules.create(catalog, catalog.teamsIn(league.id).first().id, seed)
            val active = MatchEngine.finishAutomatic(MatchState(season.prepared, season.rival, requireNotNull(season.next).seed))
            val next = CareerRules.completeRound(season.copy(active = active), 0, active)
            assertEquals(1, next.round)
            assertEquals(league.id, next.leagueId)
            assertEquals(season.clubs, next.clubs)
        }
    }
    @Test fun olderSavesWithoutCatalogFieldsRemainReadable() {
        val season = CareerRules.create("Mi Club", CareerRules.colors.first(), 30)
        val book = CareerBook(listOf(season), season.id)
        val root = Json.parseToJsonElement(CareerCodec.encode(book)).jsonObject
        val oldSeasons = root.getValue("seasons").jsonArray.map { value ->
            val original = value.jsonObject
            val clubs = original.getValue("clubs").jsonArray.map { JsonObject(it.jsonObject.filterKeys { field -> field !in setOf("teamId", "secondaryColor") }) }
            JsonObject(original.filterKeys { it !in setOf("leagueId", "leagueName") } + ("clubs" to JsonArray(clubs)))
        }
        val old = JsonObject(root + ("seasons" to JsonArray(oldSeasons))).toString()
        assertEquals(book, CareerCodec.decode(old))
    }
    @Test fun catalogIdentityAndBothColorsSurviveDiskRecovery() = runBlocking {
        val dir = Files.createTempDirectory("kopa-catalog-save").toFile()
        try {
            val catalog = catalog()
            val season = CareerRules.create(catalog, catalog.teams.first { it.name == "VfL Wolfsburg" }.id, 305)
            val book = CareerBook(listOf(season), season.id)
            AndroidCareerStore(dir).save(book)
            assertEquals(book, AndroidCareerStore(dir).load().book)
        } finally { dir.deleteRecursively() }
    }
    @Test fun catalogRejectsUnknownLeagueDuplicateIdentityAndThirdColor() {
        val leagues = File(directory, "leagues.json").readText()
        val teams = Json.parseToJsonElement(File(directory, "teams.json").readText()).jsonObject
        val original = teams.getValue("teams").jsonArray
        fun changed(change: (JsonObject) -> JsonObject): String {
            val values = original.toMutableList()
            values[0] = change(values[0].jsonObject)
            return JsonObject(teams + ("teams" to JsonArray(values))).toString()
        }
        assertFailsWith<IllegalArgumentException> { KopaCatalog.decode(leagues, changed { JsonObject(it + ("colors" to JsonArray(emptyList()))) }) }
        assertFailsWith<IllegalArgumentException> { KopaCatalog.decode(leagues, changed { JsonObject(it + ("leagueId" to JsonPrimitive("unknown"))) }) }
        assertFailsWith<IllegalArgumentException> { KopaCatalog.decode(leagues, changed { JsonObject(it + ("id" to original[1].jsonObject.getValue("id"))) }) }
        assertFailsWith<IllegalArgumentException> { KopaCatalog.decode(leagues, changed { JsonObject(it + ("colors" to JsonArray(listOf(JsonPrimitive("#FFFFFF"), JsonPrimitive("#161616"), JsonPrimitive("#CCCCCC"))))) }) }
    }
}
