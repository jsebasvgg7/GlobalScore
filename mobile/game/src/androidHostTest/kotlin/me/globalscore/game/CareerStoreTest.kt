package me.globalscore.game

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlin.test.*
import me.globalscore.game.career.*

class CareerStoreTest {
    private fun book() = CareerRules.create("Club Test", CareerRules.colors[0], 99).let { CareerBook(listOf(it), it.id) }
    private fun withDirectory(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("game-career-test").toFile()
        try { block(dir) } finally { dir.deleteRecursively() }
    }
    @Test fun savesAndLoadsInANewStoreInstance() = withDirectory { dir -> runBlocking {
        val book = book()
        AndroidCareerStore(dir).save(book)
        assertEquals(book, AndroidCareerStore(dir).load().book)
    } }
    @Test fun corruptMainRecoversPreviousWithoutOverwritingBackup() = withDirectory { dir -> runBlocking {
        val store = AndroidCareerStore(dir)
        val first = book()
        store.save(first)
        store.save(first.copy(selectedId = null))
        File(dir, "careers.json").writeText("broken")
        val loaded = store.load()
        assertTrue(loaded.recovered)
        assertEquals(first, loaded.book)
        store.save(first)
        assertEquals(first, store.load().book)
    } }
    @Test fun failedWritePreservesConfirmedSnapshot() = withDirectory { dir -> runBlocking {
        val first = book()
        val store = AndroidCareerStore(dir)
        store.save(first)
        File(dir, "careers.json.pending").mkdir()
        var failed = false
        try { store.save(first.copy(selectedId = null)) } catch (_: Exception) { failed = true }
        assertTrue(failed)
        assertEquals(first, AndroidCareerStore(dir).load().book)
    } }
    @Test fun unreadableSaveDoesNotBecomeEmptyCareer() = withDirectory { dir -> runBlocking {
        File(dir, "careers.json").writeText("broken")
        var failed = false
        try { AndroidCareerStore(dir).load() } catch (_: Exception) { failed = true }
        assertTrue(failed)
        assertEquals("broken", File(dir, "careers.json").readText())
    } }
    @Test fun incompatibleMainIsNotSilentlyReplacedByOldBackup() = withDirectory { dir -> runBlocking {
        val store = AndroidCareerStore(dir)
        store.save(book())
        store.save(book())
        val file = File(dir, "careers.json")
        file.writeText(file.readText().replace("\"schema\":1", "\"schema\":999"))
        var failed = false
        try { store.load() } catch (_: IncompatibleCareer) { failed = true }
        assertTrue(failed)
    } }
}
