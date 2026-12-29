package me.globalscore.game

import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlin.test.*
import me.globalscore.game.career.*

class CareerMaintenanceTest {
    private val owner = "11111111-1111-4111-8111-111111111111"
    private val other = "22222222-2222-4222-8222-222222222222"
    private fun season(seed: Int) = CareerRules.create("Club $seed", CareerRules.colors.first(), seed)
    private fun book(seed: Int) = season(seed).let { CareerBook(listOf(it), it.id) }
    private fun fixture(block: suspend (File, AndroidCareerWorkspace) -> Unit) = runBlocking {
        val directory = Files.createTempDirectory("kopa-maintenance-test").toFile()
        try { block(directory, AndroidCareerWorkspace(directory)) } finally { directory.deleteRecursively() }
    }
    @Test fun removingASelectedCareerKeepsOtherProgressAndSelectsTheRemainingCareer() {
        val a = season(1)
        val b = season(2)
        val original = CareerBook(listOf(a, b), a.id)
        assertEquals(CareerBook(listOf(b), b.id), CareerMaintenanceRules.withoutCareer(original, listOf(a)))
        assertEquals(CareerBook(listOf(a, b), a.id), original)
        assertEquals(CareerBook(listOf(a), a.id), CareerMaintenanceRules.withoutCareer(original, listOf(b)))
    }
    @Test fun staleCareerConfirmationCannotDeleteNewerProgress() {
        val original = season(1)
        val changed = original.copy(revision = 2)
        assertFailsWith<IllegalArgumentException> { CareerMaintenanceRules.withoutCareer(CareerBook(listOf(changed), changed.id), listOf(original)) }
    }
    @Test fun deletingACareerRemovesItsHistoryAndRejectsAConfirmationBeforeTheNewSeason() {
        val first = season(1)
        val next = first.copy(id = "${first.careerId}-t2", seasonNumber = 2)
        val other = season(2).copy(clubs = first.clubs, prepared = first.prepared)
        val book = CareerBook(listOf(first, other, next), first.id)
        assertEquals(listOf(next, first), book.careers[first.careerId])
        assertEquals(listOf(other), book.careers[other.careerId])
        assertFailsWith<IllegalArgumentException> { CareerMaintenanceRules.withoutCareer(book, listOf(first)) }
        assertEquals(CareerBook(listOf(other), other.id), CareerMaintenanceRules.withoutCareer(book, listOf(next, first)))
    }
    @Test fun preferencesAreLocalToEachAccountAndSurviveReopeningTheWorkspace() = fixture { root, workspace ->
        val saved = KopaPreferences("Sentryx", 2)
        assertEquals(KopaPreferences(), workspace.preferences(owner))
        workspace.preferences(owner, saved)
        workspace.preferences(other, KopaPreferences("Zent"))
        val reopened = AndroidCareerWorkspace(root)
        assertEquals(saved, reopened.preferences(owner))
        assertEquals(KopaPreferences("Zent"), reopened.preferences(other))
        assertTrue(reopened.store(owner).load().book.seasons.isEmpty())
    }
    @Test fun deletingTheLastSyncedCareerBecomesAnUploadAndKeepsCopies() = fixture { _, workspace ->
        val initial = book(1)
        workspace.store(owner).save(initial)
        workspace.checkpoint(owner, SyncCheckpoint(3, initial))
        val backup = workspace.archive(owner, initial)
        val paused = CareerMaintenance(workspace).deleteCareer(owner, initial, initial.seasons) { workspace.store(owner).save(it) }
        val empty = workspace.store(owner).load().book
        assertFalse(paused)
        assertTrue(empty.seasons.isEmpty())
        assertNull(empty.selectedId)
        assertEquals(listOf(backup), workspace.archives(owner))
        assertEquals(SyncAction.UPLOAD, CareerSyncRules.decide(empty, RemoteCareer(3, initial), workspace.checkpoint(owner), false))
        assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(empty, RemoteCareer(4, book(2)), workspace.checkpoint(owner), false))
    }
    @Test fun deletingWithoutABaselinePausesSyncAcrossRestartsToPreventResurrection() = fixture { root, workspace ->
        val initial = book(1)
        workspace.store(owner).save(initial)
        assertTrue(CareerMaintenance(workspace).deleteCareer(owner, initial, initial.seasons) { workspace.store(owner).save(it) })
        val reopened = AndroidCareerWorkspace(root)
        assertTrue(reopened.recoveryPending(owner))
        val empty = reopened.store(owner).load().book
        assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(empty, RemoteCareer(3, initial), reopened.checkpoint(owner), reopened.recoveryPending(owner)))
    }
    @Test fun aFailedDeleteSaveKeepsTheCurrentCareer() = fixture { _, workspace ->
        val initial = book(1)
        workspace.store(owner).save(initial)
        var failed = false
        try { CareerMaintenance(workspace).deleteCareer(owner, initial, initial.seasons) { error("write failed") } }
        catch (_: IllegalStateException) { failed = true }
        assertTrue(failed)
        assertEquals(initial, workspace.store(owner).load().book)
    }
    @Test fun deletingGroupedCopiesIsIsolatedFromAccountsGuestCurrentSaveAndSync() = fixture { root, workspace ->
        val initial = book(1)
        workspace.store(owner).save(initial)
        workspace.store(owner).save(book(2))
        workspace.store(other).save(book(3))
        workspace.store(null).save(book(4))
        workspace.checkpoint(owner, SyncCheckpoint(5, initial))
        workspace.recoveryPending(owner, true)
        val name = requireNotNull(workspace.archive(owner, initial))
        workspace.archive(other, initial)
        val original = File(root, "accounts/$owner/copies/$name")
        original.copyTo(File(original.parentFile, "copy-1111.json"))
        val copies = workspace.copyInfo(owner)
        assertEquals(2, copies.single().fileCount)
        assertEquals(2, workspace.deleteCopies(owner, copies))
        assertTrue(workspace.copyInfo(owner).isEmpty())
        assertEquals(1, workspace.copyInfo(other).size)
        assertEquals(book(2), workspace.store(owner).load().book)
        assertEquals(book(3), workspace.store(other).load().book)
        assertEquals(book(4), workspace.store(null).load().book)
        assertEquals(SyncCheckpoint(5, initial), workspace.checkpoint(owner))
        assertTrue(workspace.recoveryPending(owner))
        assertTrue(File(root, "accounts/$owner/careers.previous.json").isFile)
    }
    @Test fun staleBackupConfirmationCannotDeleteAnExpandedGroup() = fixture { root, workspace ->
        val name = requireNotNull(workspace.archive(owner, book(1)))
        val expected = workspace.copyInfo(owner)
        val file = File(root, "accounts/$owner/copies/$name")
        file.copyTo(File(file.parentFile, "copy-2222.json"))
        var denied = false
        try { workspace.deleteCopies(owner, expected) } catch (_: IllegalArgumentException) { denied = true }
        assertTrue(denied)
        assertEquals(2, workspace.copyInfo(owner).single().fileCount)
    }
    @Test fun clearingAConfirmedListLeavesNewerCopiesAndRejectsForeignPaths() = fixture { _, workspace ->
        workspace.archive(owner, book(1))
        val expected = workspace.copyInfo(owner)
        val newer = workspace.archive(owner, book(2))
        assertEquals(1, workspace.deleteCopies(owner, expected))
        assertEquals(listOf(newer), workspace.archives(owner))
        var denied = false
        try { workspace.deleteCopies("../guest", workspace.copyInfo(owner)) } catch (_: IllegalArgumentException) { denied = true }
        assertTrue(denied)
        assertEquals(listOf(newer), workspace.archives(owner))
    }
}
