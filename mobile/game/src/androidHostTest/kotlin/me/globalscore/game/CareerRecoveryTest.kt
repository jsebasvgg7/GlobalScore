package me.globalscore.game

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlin.test.*
import me.globalscore.game.career.*

class CareerRecoveryTest {
    private val owner = "11111111-1111-4111-8111-111111111111"
    private val other = "22222222-2222-4222-8222-222222222222"
    private fun book(seed: Int) = CareerRules.create("Club $seed", CareerRules.colors[0], seed).let { CareerBook(listOf(it), it.id) }
    private fun fixture(block: suspend (File, AndroidCareerWorkspace) -> Unit) = runBlocking {
        val root = Files.createTempDirectory("game-recovery-test").toFile()
        try { block(root, AndroidCareerWorkspace(root)) } finally { root.deleteRecursively() }
    }
    @Test fun repeatedArchiveReusesSameFileAndLeavesItsTimestamp() = fixture { root, workspace ->
        val first = requireNotNull(workspace.archive(owner, book(1)))
        val file = File(root, "accounts/$owner/copies/$first")
        val timestamp = file.lastModified()
        repeat(5) { assertEquals(first, workspace.archive(owner, book(1))) }
        assertEquals(timestamp, file.lastModified())
        assertEquals(1, workspace.copyInfo(owner).size)
        assertEquals(1, file.parentFile!!.listFiles()!!.size)
    }
    @Test fun keyIgnoresSelectionAndJsonObjectOrdering() = fixture { _, workspace ->
        val first = book(1)
        val changedOrder = first.seasons[0].prepared.let { it.copy(energy = it.energy.entries.reversed().associate { e -> e.toPair() }) }
        val second = first.copy(selectedId = null, seasons = listOf(first.seasons[0].copy(prepared = changedOrder)))
        assertTrue(CareerCopyRules.sameContent(first, second))
        assertEquals(workspace.archive(owner, first), workspace.archive(owner, second))
        assertEquals(1, workspace.copyInfo(owner).size)
    }
    @Test fun legacyDuplicatesAreGroupedWithoutDeletingOrRewritingThem() = fixture { root, workspace ->
        val copy = requireNotNull(workspace.archive(owner, book(1)))
        val original = File(root, "accounts/$owner/copies/$copy")
        val duplicate = File(original.parentFile, "copy-11111111-1111-4111-8111-111111111111.json")
        original.copyTo(duplicate)
        val originalBytes = original.readBytes()
        val duplicateBytes = duplicate.readBytes()
        val copies = workspace.copyInfo(owner)
        assertEquals(1, copies.size)
        assertEquals(2, copies.single().fileCount)
        workspace.archive(owner, book(1))
        assertEquals(2, original.parentFile!!.listFiles()!!.size)
        assertContentEquals(originalBytes, original.readBytes())
        assertContentEquals(duplicateBytes, duplicate.readBytes())
    }
    @Test fun emptyArchiveAndPreviewDoNotCreateFiles() = fixture { root, workspace ->
        assertNull(workspace.archive(owner, CareerBook()))
        val name = requireNotNull(workspace.archive(owner, book(1)))
        val files = File(root, "accounts/$owner/copies").listFiles()!!.map { it.name }.sorted()
        repeat(4) { assertEquals(book(1), workspace.archiveBook(owner, name)); workspace.copyInfo(owner) }
        assertEquals(files, File(root, "accounts/$owner/copies").listFiles()!!.map { it.name }.sorted())
        assertFalse(workspace.recoveryPending(owner))
    }
    @Test fun sameContentRestoreIsANoOp() = fixture { _, workspace ->
        workspace.store(owner).save(book(1))
        var installs = 0
        repeat(3) {
            assertFalse(CareerRecovery(workspace).restore(owner, book(1), book(1)) { installs++ })
        }
        assertEquals(0, installs)
        assertTrue(workspace.copyInfo(owner).isEmpty())
        assertFalse(workspace.recoveryPending(owner))
    }
    @Test fun emptyLegacySnapshotCannotEraseTheCurrentBook() = fixture { _, workspace ->
        val current = book(1)
        workspace.store(owner).save(current)
        var denied = false
        try { CareerRecovery(workspace).restore(owner, current, CareerBook()) { workspace.store(owner).save(it) } }
        catch (_: IllegalArgumentException) { denied = true }
        assertTrue(denied)
        assertEquals(current, workspace.store(owner).load().book)
        assertFalse(workspace.recoveryPending(owner))
        assertTrue(workspace.archives(owner).isEmpty())
    }
    @Test fun restoredBookRemainsLocalAndProtectedAcrossRestart() = fixture { root, workspace ->
        val initial = book(1)
        val restored = book(2)
        workspace.store(owner).save(initial)
        workspace.checkpoint(owner, SyncCheckpoint(7, initial))
        assertTrue(CareerRecovery(workspace).restore(owner, initial, restored) { workspace.store(owner).save(it) })
        val reopened = AndroidCareerWorkspace(root)
        assertEquals(restored, reopened.store(owner).load().book)
        assertTrue(reopened.recoveryPending(owner))
        assertFalse(reopened.recoveryPending(other))
        val baseline = requireNotNull(reopened.checkpoint(owner))
        assertEquals(SyncCheckpoint(7, initial), baseline)
        assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(restored, RemoteCareer(7, initial), baseline, reopened.recoveryPending(owner)))
        assertEquals(initial, reopened.archiveBook(owner, reopened.archives(owner).single()))
    }
    @Test fun repeatedRestoreDoesNotGrowCopiesOrClearTheProtection() = fixture { _, workspace ->
        var current = book(1)
        val restored = book(2)
        val recovery = CareerRecovery(workspace)
        assertTrue(recovery.restore(owner, current, restored) { current = it })
        repeat(5) { assertFalse(recovery.restore(owner, current, restored) { current = it }) }
        assertEquals(1, workspace.copyInfo(owner).size)
        assertTrue(workspace.recoveryPending(owner))
    }
    @Test fun interruptedRestoreProtectsTheOldStateAndPreservesItsBackup() = fixture { root, workspace ->
        val initial = book(1)
        workspace.store(owner).save(initial)
        var failed = false
        try { CareerRecovery(workspace).restore(owner, initial, book(2)) { error("Disk write failed") } }
        catch (_: IllegalStateException) { failed = true }
        assertTrue(failed)
        val reopened = AndroidCareerWorkspace(root)
        assertTrue(reopened.recoveryPending(owner))
        assertEquals(initial, reopened.store(owner).load().book)
        assertEquals(initial, reopened.archiveBook(owner, reopened.archives(owner).single()))
    }
    @Test fun explicitCompletionCanClearProtectionWithoutDeletingCopies() = fixture { root, workspace ->
        val name = requireNotNull(workspace.archive(owner, book(1)))
        workspace.recoveryPending(owner, true)
        workspace.recoveryPending(owner, false)
        val reopened = AndroidCareerWorkspace(root)
        assertFalse(reopened.recoveryPending(owner))
        assertEquals(book(1), reopened.archiveBook(owner, name))
    }
    @Test fun unreadableLegacyCopyStaysPresentAndIsDisabled() = fixture { root, workspace ->
        val file = File(root, "accounts/$owner/copies/copy-11111111-1111-4111-8111-111111111111.json")
        file.parentFile!!.mkdirs()
        file.writeText("broken")
        val info = workspace.copyInfo(owner).single()
        assertFalse(info.readable)
        assertEquals("broken", file.readText())
    }
}
