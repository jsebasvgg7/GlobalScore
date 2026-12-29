package me.globalscore.game

import java.nio.file.Files
import kotlin.test.*
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import me.globalscore.game.career.*
import me.globalscore.game.domain.*

class PreparationPersistenceTest {
    private fun season() = CareerRules.create("Mi Club", CareerRules.colors[0], 900)

    @Test fun benchAndPitchOrderSurviveDiskSaveWithoutChangingTeamIdentity() = runBlocking {
        val original = season()
        val squad = original.prepared
        val changed = squad.exchange(squad.bench[0].id, squad.bench.last().id)
            .exchange(squad.lineup[1], squad.lineup.last())
        val season = original.copy(prepared = changed)
        val book = CareerBook(listOf(season), season.id)
        val dir = Files.createTempDirectory("kopa-preparation-order").toFile()
        try {
            val store = AndroidCareerStore(dir)
            store.save(book)
            assertEquals(book, store.load().book)
            assertEquals(changed.bench, store.load().book.selected!!.prepared.bench)
        } finally { dir.deleteRecursively() }
    }

    @Test fun oldActiveMatchesKeepTheirRulesAndResumeDeterministically() {
        val original = season()
        var active = MatchState(original.prepared, original.rival, requireNotNull(original.next).seed, rulesVersion = 2)
        repeat(4) { active = MatchEngine.advance(active) }
        val book = CareerBook(listOf(original.copy(active = active)), original.id)
        fun legacy(value: JsonElement): JsonElement = when (value) {
            is JsonObject -> JsonObject(value.filterKeys { it !in setOf("playerOrder", "rulesVersion") }.mapValues { legacy(it.value) })
            is JsonArray -> JsonArray(value.map { legacy(it) })
            else -> value
        }
        val modern = Json.parseToJsonElement(CareerCodec.encode(book)).jsonObject
        val old = JsonObject(modern + ("engine" to JsonPrimitive(2)))
        val restored = CareerCodec.decode(legacy(old).toString())
        assertEquals(book, restored)
        val resumed = restored.selected!!.active!!
        assertEquals(2, resumed.rulesVersion)
        assertEquals(MatchEngine.finish(active), MatchEngine.finish(resumed))
        assertEquals(restored, CareerCodec.decode(CareerCodec.encode(restored)))
        assertEquals(MatchEngine.VERSION, MatchState(original.prepared, original.rival, 90).rulesVersion)
    }

    @Test fun futureMatchRulesCannotSilentlyChangeASavedMatch() {
        val season = season()
        val active = MatchState(season.prepared, season.rival, requireNotNull(season.next).seed)
        val book = CareerBook(listOf(season.copy(active = active)), season.id)
        val raw = CareerCodec.encode(book).replace("\"rulesVersion\":${MatchEngine.VERSION}", "\"rulesVersion\":999")
        assertFailsWith<IllegalArgumentException> { CareerCodec.decode(raw) }
    }
}
