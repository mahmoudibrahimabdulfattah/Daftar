package com.mk.daftar.core.cloud

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.cloud.CloudAccount
import com.mk.daftar.core.domain.cloud.CloudBackupLimits
import com.mk.daftar.core.domain.cloud.CloudError
import com.mk.daftar.core.domain.cloud.CloudProvider
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

class CloudBackupServiceAutomaticTest {
    private val uid = "uid-1"
    private val store = FakeCloudStore()
    private val service = CloudBackupService(store, fixedRandom())
    private val data = ByteArray(200) { it.toByte() }
    private val digest = CloudSha256.hexDigest(data)

    private suspend fun put(expected: String?, takeover: Boolean = false): Outcome<*, CloudError> {
        service.ensureControl(uid)
        val id = assertNotNull(service.newBackupId())
        return service.uploadAutomatic(uid, id, data, digest, expected, takeover)
    }

    private suspend fun storedId(): String? = store.slots[CloudBackupLimits.AUTO_SLOT]?.backupId

    @Test
    fun theFirstAutomaticUploadWritesOnlyTheAutomaticSlotAndBumpsTheRevisionOnce() = runTest {
        assertTrue(put(expected = null) is Outcome.Success)
        assertNotNull(store.slots[CloudBackupLimits.AUTO_SLOT])
        assertTrue(store.slots.take(3).all { it == null })
        assertEquals(1, store.control!!.revision)
    }

    @Test
    fun anUploadMustMatchTheCopyThisDeviceLastWrote() = runTest {
        put(expected = null)
        val first = storedId()
        assertTrue(put(expected = first) is Outcome.Success)
        val second = storedId()
        assertTrue(first != second)

        val stale = put(expected = first)
        assertEquals(CloudError.OTHER_WRITER, (stale as Outcome.Failure).error)
        assertEquals(second, storedId())
    }

    @Test
    fun aDeviceWithNoRecordOfAnExistingCopyIsRefusedUnlessItTakesOver() = runTest {
        put(expected = null)
        val existing = storedId()
        assertEquals(CloudError.OTHER_WRITER, (put(expected = null) as Outcome.Failure).error)
        assertEquals(existing, storedId())
        assertTrue(put(expected = null, takeover = true) is Outcome.Success)
        assertTrue(existing != storedId())
    }

    @Test
    fun aCopyDeletedElsewhereIsAConflictNotARecreation() = runTest {
        put(expected = null)
        val mine = storedId()
        store.slots[CloudBackupLimits.AUTO_SLOT] = null
        assertEquals(CloudError.OTHER_WRITER, (put(expected = mine) as Outcome.Failure).error)
        assertNull(store.slots[CloudBackupLimits.AUTO_SLOT])
    }

    @Test
    fun anUnknownOutcomeIsReconciledByIdAndNeverWritesTwice() = runTest {
        service.ensureControl(uid)
        val id = assertNotNull(service.newBackupId())
        store.uncertainAfterCommit = true
        val result = service.uploadAutomatic(uid, id, data, digest, null, false)
        assertTrue(result is Outcome.Success)
        assertEquals(id, storedId())
        assertEquals(1, store.control!!.revision)
    }

    @Test
    fun aListingIncludesTheAutomaticCopyAndDeletingAnAccountRemovesIt() = runTest {
        put(expected = null)
        val account = CloudAccount(uid, CloudProvider.APPLE)
        val listing = assertNotNull(service.listing(uid, account).dataOrNull())
        assertEquals(CloudBackupLimits.AUTO_SLOT, listing.automatic?.slot)
        assertEquals(1, listing.all.size)

        assertTrue(service.deleteAllBackups(uid) is Outcome.Success)
        assertNull(store.slots[CloudBackupLimits.AUTO_SLOT])
    }

    @Test
    fun aDeletingAccountRefusesAutomaticUploads() = runTest {
        service.ensureControl(uid)
        service.deleteAllBackups(uid)
        val id = assertNotNull(service.newBackupId())
        val result = service.uploadAutomatic(uid, id, data, digest, null, false)
        assertEquals(CloudError.DELETING, (result as Outcome.Failure).error)
    }
}
