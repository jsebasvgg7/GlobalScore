package me.globalscore.game.career

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.promise
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

class BrowserCareerWorkspaceTest {
    @OptIn(ExperimentalUuidApi::class)
    @Test
    fun savesSurviveReopeningAndStayWithTheAccount() = CoroutineScope(Dispatchers.Default).promise {
        val owner = Uuid.random().toString()
        val other = Uuid.random().toString()
        val workspace = BrowserCareerWorkspace()
        val first = workspace.store(owner)
        val second = workspace.store(owner)
        first.load()
        second.load()
        val season = CareerRules.create("Club Web", CareerRules.colors[0], 81)
        val book = CareerBook(listOf(season), season.id)
        first.save(book)
        assertEquals(book, BrowserCareerWorkspace().store(owner).load().book)
        assertTrue(workspace.store(other).load().book.seasons.isEmpty())
        assertFailsWith<IllegalStateException> { second.save(CareerBook()) }
        workspace.checkpoint(owner, SyncCheckpoint(2, book))
        assertEquals(SyncCheckpoint(2, book), workspace.checkpoint(owner))
        val copy = requireNotNull(workspace.archive(owner, book))
        assertEquals(book, workspace.archiveBook(owner, copy))
        assertEquals(listOf(copy), workspace.archives(owner))
        assertTrue(workspace.archives(other).isEmpty())
    }
}
