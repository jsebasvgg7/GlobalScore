package me.globalscore.game

import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlin.test.*
import me.globalscore.game.career.*

class CareerWorkspaceTest {
    private val a = "11111111-1111-4111-8111-111111111111"
    private val b = "22222222-2222-4222-8222-222222222222"
    private fun book(seed: Int) = CareerRules.create("Club $seed", CareerRules.colors[0], seed).let { CareerBook(listOf(it), it.id) }
    @Test fun guestAndTwoAccountsAreIsolatedAcrossRestarts() = runBlocking {
        val dir = Files.createTempDirectory("game-accounts-test").toFile()
        try {
            val workspace = AndroidCareerWorkspace(dir)
            workspace.store(null).save(book(1))
            workspace.store(a).save(book(2))
            workspace.store(b).save(book(3))
            val reopened = AndroidCareerWorkspace(dir)
            assertEquals(book(1), reopened.store(null).load().book)
            assertEquals(book(2), reopened.store(a).load().book)
            assertEquals(book(3), reopened.store(b).load().book)
        } finally { dir.deleteRecursively() }
    }
    @Test fun checkpointsAndRecoverableCopiesStayWithTheirOwner() = runBlocking {
        val dir = Files.createTempDirectory("game-sync-test").toFile()
        try {
            val workspace = AndroidCareerWorkspace(dir)
            workspace.checkpoint(a, SyncCheckpoint(9, book(1)))
            val copy = requireNotNull(workspace.archive(a, book(2)))
            val reopened = AndroidCareerWorkspace(dir)
            assertEquals(SyncCheckpoint(9, book(1)), reopened.checkpoint(a))
            assertNull(reopened.checkpoint(b))
            assertEquals(book(2), reopened.archiveBook(a, copy))
            assertTrue(reopened.archives(a).contains(copy))
            assertTrue(reopened.archives(b).isEmpty())
            var denied = false
            try { reopened.archiveBook(b, copy) } catch (_: Exception) { denied = true }
            assertTrue(denied)
        } finally { dir.deleteRecursively() }
    }
    @Test fun pathTraversalIsRejected() = runBlocking {
        val dir = Files.createTempDirectory("game-path-test").toFile()
        try {
            val workspace = AndroidCareerWorkspace(dir)
            assertFailsWith<IllegalArgumentException> { workspace.store("../guest") }
            var denied = false
            try { workspace.archiveBook(a, "../../careers.json") } catch (_: IllegalArgumentException) { denied = true }
            assertTrue(denied)
        } finally { dir.deleteRecursively() }
    }
}
