package me.globalscore.game

import kotlin.test.*
import me.globalscore.game.career.*

class CareerSyncTest {
    private fun book(seed: Int) = CareerRules.create("Club $seed", CareerRules.colors[0], seed).let { CareerBook(listOf(it), it.id) }
    @Test fun firstAccountUploadsOnlyItsOwnLocalBook() {
        assertEquals(SyncAction.UPLOAD, CareerSyncRules.decide(book(1), null, null))
    }
    @Test fun newDeviceDownloadsExistingCloud() {
        assertEquals(SyncAction.DOWNLOAD, CareerSyncRules.decide(CareerBook(), RemoteCareer(3, book(1)), null))
    }
    @Test fun firstLinkDoesNotOverwriteTwoDifferentVersions() {
        assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(book(1), RemoteCareer(3, book(2)), null))
    }
    @Test fun identicalSnapshotAcknowledgesAnAmbiguousUploadResponse() {
        val same = book(1)
        assertEquals(SyncAction.ACKNOWLEDGE, CareerSyncRules.decide(same, RemoteCareer(4, same), null))
        assertEquals(SyncAction.ACKNOWLEDGE, CareerSyncRules.decide(same, RemoteCareer(4, same), SyncCheckpoint(1, book(2))))
    }
    @Test fun localChangeUploadsWithUnchangedRemote() {
        val base = book(1)
        assertEquals(SyncAction.UPLOAD, CareerSyncRules.decide(book(2), RemoteCareer(1, base), SyncCheckpoint(1, base)))
    }
    @Test fun remoteChangeDownloadsWithUnchangedLocal() {
        val base = book(1)
        assertEquals(SyncAction.DOWNLOAD, CareerSyncRules.decide(base, RemoteCareer(2, book(2)), SyncCheckpoint(1, base)))
    }
    @Test fun concurrentChangesRequireExplicitChoice() {
        assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(book(2), RemoteCareer(2, book(3)), SyncCheckpoint(1, book(1))))
    }
    @Test fun missingRemoteDoesNotEraseOrRepublishAcknowledgedSave() {
        assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(book(1), null, SyncCheckpoint(1, book(1))))
    }
    @Test fun recoveredVersionRequiresChoiceEvenWhenCloudDidNotChange() {
        val baseline = SyncCheckpoint(1, book(1))
        listOf(null, RemoteCareer(1, book(1)), RemoteCareer(2, book(3))).forEach { remote ->
            assertEquals(SyncAction.CONFLICT, CareerSyncRules.decide(book(2), remote, baseline, recoveryPending = true))
        }
    }
}
