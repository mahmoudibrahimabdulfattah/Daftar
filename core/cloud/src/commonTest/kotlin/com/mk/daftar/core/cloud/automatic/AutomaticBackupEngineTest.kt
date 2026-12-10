package com.mk.daftar.core.cloud.automatic

import com.mk.daftar.core.backup.AutomaticBackupEncoder
import com.mk.daftar.core.backup.BackupError
import com.mk.daftar.core.backup.BackupSnapshot
import com.mk.daftar.core.cloud.CloudBackupService
import com.mk.daftar.core.cloud.CloudSha256
import com.mk.daftar.core.cloud.CloudStoreFailure
import com.mk.daftar.core.cloud.ControlRecord
import com.mk.daftar.core.cloud.FakeAccountGateway
import com.mk.daftar.core.cloud.FakeCloudStore
import com.mk.daftar.core.cloud.FakeSnapshotSource
import com.mk.daftar.core.cloud.SlotRecord
import com.mk.daftar.core.cloud.emptySnapshot
import com.mk.daftar.core.cloud.fixedRandom
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.cloud.AutomaticBackupActivity
import com.mk.daftar.core.domain.cloud.AutomaticBackupError
import com.mk.daftar.core.domain.cloud.AutomaticBackupPolicy
import com.mk.daftar.core.domain.cloud.AutomaticBackupSetup
import com.mk.daftar.core.domain.cloud.CloudBackupLimits
import com.mk.daftar.core.domain.session.VaultChangeSource
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.model.NoteId
import com.mk.daftar.core.model.PersonalNote
import com.mk.daftar.core.security.AutoBackupCredentials
import com.mk.daftar.core.security.AutoBackupDerivation
import com.mk.daftar.core.security.AutoBackupError
import com.mk.daftar.core.security.AutoBackupKdf
import com.mk.daftar.core.security.KeyLease
import com.mk.daftar.core.security.SecretBytes
import com.mk.daftar.core.security.SessionLeases
import com.mk.daftar.core.security.UnlockProof
import com.mk.daftar.core.security.keyLeaseForTests
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val MINUTE = 60_000L
private const val PASSWORD = "correct horse battery"

private class MemoryStorage : AutomaticBackupStorage {
    var state: String? = null
    val files = mutableMapOf<StagedKind, ByteArray>()
    var erase: Boolean = false

    override suspend fun readState(): String? = state

    override suspend fun writeState(text: String): Boolean {
        state = text
        return true
    }

    override suspend fun readFile(kind: StagedKind): ByteArray? = files[kind]?.copyOf()

    override suspend fun writeFile(kind: StagedKind, bytes: ByteArray): Boolean {
        files[kind] = bytes.copyOf()
        return true
    }

    override suspend fun deleteFile(kind: StagedKind) {
        files.remove(kind)
    }

    override suspend fun moveFile(from: StagedKind, to: StagedKind): Boolean {
        val bytes = files.remove(from) ?: return false
        files[to] = bytes
        return true
    }

    override suspend fun clear() {
        state = null
        files.clear()
    }

    override suspend fun erasePending(): Boolean = erase

    override suspend fun setErasePending(pending: Boolean) {
        erase = pending
    }
}

private const val MAX_PLANNED_DELAY_MILLIS = 2L * 24 * 60 * 60 * 1000

private class RecordingScheduler : AutomaticBackupScheduler {
    var delays = mutableListOf<Long>()
    var cancelled = 0

    override fun schedule(delayMillis: Long) {
        // WorkManager refuses a delay that overflows; every plan must be a real, bounded wait.
        check(delayMillis in 0..MAX_PLANNED_DELAY_MILLIS) { "delay out of range: $delayMillis" }
        delays += delayMillis
    }

    override fun cancel() {
        cancelled += 1
    }
}

private class FakeCredentials : AutoBackupCredentials {
    var enrolled: String? = null
    var enrollments = 0
    var erased = 0
    var wrongPin = false
    var lost = false
    val seenPasswords = mutableListOf<List<Byte>>()
    var seenPin: ByteArray? = null

    override suspend fun enroll(
        lease: KeyLease,
        password: ByteArray,
        uid: String,
        kdf: AutoBackupKdf,
        pin: SecretBytes?,
    ): Outcome<String, AutoBackupError> {
        seenPasswords += password.toList()
        pin?.use { seenPin = it.copyOf() }
        password.fill(0)
        if (wrongPin) return Outcome.Failure(AutoBackupError.WrongPin)
        enrollments += 1
        enrolled = "enrollment-$enrollments"
        return Outcome.Success(enrolled!!)
    }

    override suspend fun unseal(lease: KeyLease, uid: String): Outcome<AutoBackupDerivation, AutoBackupError> {
        if (lost || enrolled == null) return Outcome.Failure(AutoBackupError.NotEnrolled)
        return Outcome.Success(
            AutoBackupDerivation(ByteArray(16), SecretBytes.copyOf(ByteArray(32)), AutoBackupKdf(8, 1)),
        )
    }

    override suspend fun erase(): Outcome<Unit, AutoBackupError> {
        erased += 1
        enrolled = null
        return Outcome.Success(Unit)
    }
}

private class FakeLeases : SessionLeases {
    var locked = false
    var proof = UnlockProof.Pin

    override suspend fun <T> withLease(block: suspend (KeyLease) -> T): T? =
        if (locked) null else block(keyLeaseForTests(proof = proof))
}

private class FakeEncoder : AutomaticBackupEncoder {
    var size = 400
    var failure: BackupError? = null
    var calls = 0

    override suspend fun encode(
        snapshot: BackupSnapshot,
        derivation: AutoBackupDerivation,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError> {
        calls += 1
        failure?.let { return Outcome.Failure(it) }
        return Outcome.Success(ByteArray(size) { (it + calls).toByte() })
    }
}

private class FakeChanges : VaultChangeSource {
    val source = MutableSharedFlow<Unit>(extraBufferCapacity = 16)
    override val changes: Flow<Unit> = source
}

private class FakeSession : VaultSession {
    override val state: MutableStateFlow<VaultSessionState> = MutableStateFlow(VaultSessionState.Open(1))

    override suspend fun lock() {
        state.value = VaultSessionState.Locked
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AutomaticBackupEngineTest {
    private val pin = byteArrayOf(1, 2, 3, 4, 5, 6)
    private val uid = "uid-1"

    private class Rig(scope: TestScope, uid: String) {
        var clock = 1_000_000L
        val store = FakeCloudStore()
        val gateway = FakeAccountGateway(uid)
        val storage = MemoryStorage()
        val scheduler = RecordingScheduler()
        val credentials = FakeCredentials()
        val leases = FakeLeases()
        val encoder = FakeEncoder()
        val changes = FakeChanges()
        val session = FakeSession()
        val snapshots = FakeSnapshotSource()
        val service = CloudBackupService(store, fixedRandom())
        val engine = AutomaticBackupEngine(
            gateway = gateway,
            service = service,
            snapshots = snapshots,
            encoder = encoder,
            credentials = credentials,
            leases = leases,
            changes = changes,
            session = session,
            storage = storage,
            scheduler = scheduler,
            scope = scope.backgroundScope,
            appVersion = "1.0",
            now = { clock },
            jitterPercent = { 0 },
        )
        val status: StateFlow<com.mk.daftar.core.domain.cloud.AutomaticBackupStatus> get() = engine.status
        val state: AutoState? get() = storage.state?.let { AutoState.decode(it) }
    }

    private fun TestScope.rig() = Rig(this, uid)

    private fun nonEmptySnapshot(): BackupSnapshot {
        val at = Instant.fromEpochMilliseconds(1_000)
        return emptySnapshot().copy(
            personalNotes = listOf(PersonalNote(NoteId("note-1"), "t", "b", at, at)),
        )
    }

    private suspend fun Rig.enroll(replace: Boolean = false): Outcome<Unit, AutomaticBackupError> =
        engine.enroll(pin.copyOf(), PASSWORD.encodeToByteArray(), replace)

    /** Enrolls, prepares the first file and uploads it. */
    private suspend fun Rig.enrolledAndUploaded() {
        enroll()
        engine.prepareNow()
        engine.uploadDue()
    }

    @Test
    fun enrollmentNeedsSignInAndAValidPasswordAndKeepsNothingOfTheSecrets() = runTest {
        val rig = rig()
        rig.gateway.signedIn = false
        val signedOut = rig.engine.enroll(pin.copyOf(), PASSWORD.encodeToByteArray(), false)
        assertEquals(AutomaticBackupError.NOT_SIGNED_IN, (signedOut as Outcome.Failure).error)

        rig.gateway.signedIn = true
        val short = rig.engine.enroll(pin.copyOf(), "short".encodeToByteArray(), false)
        assertEquals(AutomaticBackupError.PASSWORD_INVALID, (short as Outcome.Failure).error)
        assertEquals(0, rig.credentials.enrollments)

        val password = PASSWORD.encodeToByteArray()
        val pinCopy = pin.copyOf()
        assertTrue(rig.engine.enroll(pinCopy, password, false) is Outcome.Success)
        assertTrue(password.all { it == 0.toByte() })
        assertTrue(pinCopy.all { it == 0.toByte() })
        assertContentEquals(pin, rig.credentials.seenPin)
        assertEquals(AutomaticBackupSetup.ENROLLED, rig.status.value.setup)
        assertTrue(rig.status.value.changesPending)
    }

    @Test
    fun aWrongPinEnrollsNothing() = runTest {
        val rig = rig()
        rig.credentials.wrongPin = true
        val result = rig.enroll()
        assertEquals(AutomaticBackupError.WRONG_PIN, (result as Outcome.Failure).error)
        assertNull(rig.state)
    }

    @Test
    fun theFirstBackupIsPreparedAndUploadedAtOnceAndAcknowledged() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll()
        rig.engine.prepareNow()
        assertTrue(rig.storage.files.containsKey(StagedKind.STAGED))
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertNotNull(rig.store.slots[CloudBackupLimits.AUTO_SLOT])
        assertFalse(rig.status.value.changesPending)
        assertTrue(rig.storage.files.isEmpty())
    }

    @Test
    fun changesStayPendingUntilTheUploadIsAcknowledged() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enrolledAndUploaded()
        rig.engine.recordChange()
        assertTrue(rig.status.value.changesPending)
        rig.engine.prepareNow()

        rig.store.failNext = CloudStoreFailure.OFFLINE
        rig.clock += 5 * MINUTE
        assertEquals(UploadRun.WAITING, rig.engine.uploadDue())
        assertTrue(rig.status.value.changesPending)
        assertEquals(AutomaticBackupActivity.WAITING_FOR_CONNECTION, rig.status.value.activity)
        assertTrue(rig.storage.files.containsKey(StagedKind.STAGED))
    }

    @Test
    fun aChangeDuringUploadStaysPendingAfterTheEarlierFileIsAcknowledged() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enrolledAndUploaded()
        rig.engine.recordChange()
        rig.engine.prepareNow()
        // A later change lands before the staged file is sent: it must not be acknowledged by that upload.
        rig.engine.recordChange()
        rig.clock += 5 * MINUTE
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertTrue(rig.status.value.changesPending)
    }

    @Test
    fun manyChangesCoalesceIntoOneUploadAtTheMaximumWait() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enrolledAndUploaded()
        // Past the dispatch floor, so only the debounce decides.
        rig.clock += AutomaticBackupPolicy.DISPATCH_FLOOR_MILLIS
        val first = rig.clock
        // A change every 2 s never leaves the 3 s quiet time, so the 10 s maximum wait governs.
        repeat(5) {
            rig.clock += 2_000
            rig.engine.recordChange()
        }
        rig.engine.prepareNow()
        assertEquals(2, rig.encoder.calls)
        // The last scheduled delay targets first change + maximum wait, not last change + quiet time.
        val due = rig.scheduler.delays.last()
        val expected = first + 2_000 + AutomaticBackupPolicy.MAX_WAIT_MILLIS - rig.clock
        assertEquals(expected, due)

        rig.clock += due - 1
        assertEquals(UploadRun.WAITING, rig.engine.uploadDue())
        rig.clock += 1
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertFalse(rig.status.value.changesPending)
    }

    @Test
    fun theChangeSignalMarksPendingAndAskForPreparation() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.engine.start()
        runCurrent()
        rig.enroll()
        advanceTimeBy(AutomaticBackupPolicy.PREPARE_SETTLE_MILLIS + 10)
        runCurrent()
        val before = rig.state!!.changeRevision
        rig.changes.source.tryEmit(Unit)
        rig.changes.source.tryEmit(Unit)
        advanceTimeBy(AutomaticBackupPolicy.PREPARE_SETTLE_MILLIS + 10)
        runCurrent()
        assertEquals(before + 2, rig.state!!.changeRevision)
        assertEquals(rig.state!!.changeRevision, rig.state!!.staged?.revision)
    }

    @Test
    fun aLockedVaultKeepsChangesPendingAndAsksForUnlockInsteadOfPreparing() = runTest {
        val rig = rig()
        rig.enroll()
        rig.leases.locked = true
        rig.engine.prepareNow()
        assertNull(rig.storage.files[StagedKind.STAGED])
        assertEquals(AutomaticBackupActivity.UNLOCK_REQUIRED, rig.status.value.activity)
        assertTrue(rig.status.value.changesPending)

        rig.leases.locked = false
        rig.engine.prepareNow()
        assertNotNull(rig.storage.files[StagedKind.STAGED])
    }

    @Test
    fun anEncoderRefusalAfterARecoveryLookupFailureStagesNothing() = runTest {
        val rig = rig()
        rig.enroll()
        rig.encoder.failure = BackupError.ResourceUnavailable
        rig.engine.prepareNow()
        assertTrue(rig.storage.files.isEmpty())
        assertNull(rig.state?.staged)
        assertEquals(AutoNotice.FAILED, rig.state?.notice)
        assertEquals(UploadRun.NOTHING_DUE, rig.engine.uploadDue())
        assertNull(rig.store.slots[CloudBackupLimits.AUTO_SLOT])
    }

    @Test
    fun anOversizeFilePausesUntilTheNextChange() = runTest {
        val rig = rig()
        rig.enroll()
        rig.encoder.size = CloudBackupLimits.MAX_CIPHERTEXT_BYTES + 1
        rig.engine.prepareNow()
        assertEquals(AutomaticBackupActivity.OVERSIZE, rig.status.value.activity)
        assertTrue(rig.storage.files.isEmpty())
        assertEquals(UploadRun.PAUSED, rig.engine.uploadDue())

        rig.encoder.size = 400
        rig.engine.recordChange()
        rig.engine.prepareNow()
        assertNotNull(rig.storage.files[StagedKind.STAGED])
    }

    @Test
    fun aFreshEmptyVaultNeverReplacesAnExistingAutomaticCopy() = runTest {
        val rig = rig()
        val seeded = ByteArray(200) { 9 }
        rig.store.control = ControlRecord("active", 4)
        rig.store.slots[CloudBackupLimits.AUTO_SLOT] = SlotRecord(
            "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            1,
            200,
            CloudSha256.hexDigest(seeded),
            5,
            seeded,
        )
        // A reinstalled device, an empty vault, and even an explicit "replace" choice: the empty file never wins.
        rig.enroll(replace = true)
        rig.engine.prepareNow()
        assertTrue(rig.state!!.staged!!.empty)
        assertEquals(UploadRun.PAUSED, rig.engine.uploadDue())
        assertEquals("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", rig.store.slots[CloudBackupLimits.AUTO_SLOT]!!.backupId)
        assertEquals(AutomaticBackupActivity.OTHER_WRITER, rig.status.value.activity)
    }

    @Test
    fun aNonEmptyVaultReplacesAnExistingCopyOnlyAfterAnExplicitChoice() = runTest {
        val rig = rig()
        val seeded = ByteArray(200) { 9 }
        rig.store.control = ControlRecord("active", 4)
        rig.store.slots[CloudBackupLimits.AUTO_SLOT] = SlotRecord(
            "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
            1,
            200,
            CloudSha256.hexDigest(seeded),
            5,
            seeded,
        )
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll(replace = false)
        rig.engine.prepareNow()
        assertEquals(UploadRun.PAUSED, rig.engine.uploadDue())
        assertEquals("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", rig.store.slots[CloudBackupLimits.AUTO_SLOT]!!.backupId)

        rig.engine.takeOver()
        rig.engine.prepareNow()
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertTrue(rig.store.slots[CloudBackupLimits.AUTO_SLOT]!!.backupId != "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa")
    }

    @Test
    fun anotherDeviceReplacingTheCopyPausesUploads() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enrolledAndUploaded()
        val ours = rig.store.slots[CloudBackupLimits.AUTO_SLOT]!!
        rig.store.slots[CloudBackupLimits.AUTO_SLOT] = SlotRecord(
            "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb",
            ours.formatVersion,
            ours.size,
            ours.sha256,
            ours.createdAtMillis,
            ours.ciphertext,
        )
        rig.engine.recordChange()
        rig.engine.prepareNow()
        rig.clock += 5 * MINUTE
        assertEquals(UploadRun.PAUSED, rig.engine.uploadDue())
        assertEquals(AutomaticBackupActivity.OTHER_WRITER, rig.status.value.activity)
        assertTrue(rig.scheduler.cancelled > 0)
    }

    @Test
    fun retriesBackOffOneFiveFifteenThenSixtyMinutesAndNeverGiveUp() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll()
        rig.engine.prepareNow()
        val expected = listOf(1, 5, 15, 60, 60, 60)
        expected.forEachIndexed { index, minutes ->
            rig.store.failNext = CloudStoreFailure.OFFLINE
            assertEquals(UploadRun.WAITING, rig.engine.uploadDue())
            assertEquals(index + 1, rig.state!!.attempts)
            assertEquals(rig.clock + minutes * MINUTE, rig.state!!.nextAttemptAtMillis)
            // Not due yet.
            assertEquals(UploadRun.WAITING, rig.engine.uploadDue())
            rig.clock += minutes * MINUTE
        }
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertEquals(0, rig.state!!.attempts)
    }

    @Test
    fun aQuotaRefusalPausesForADay() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll()
        rig.engine.prepareNow()
        rig.store.failNext = CloudStoreFailure.QUOTA
        assertEquals(UploadRun.WAITING, rig.engine.uploadDue())
        assertEquals(rig.clock + AutomaticBackupPolicy.QUOTA_PAUSE_MILLIS, rig.state!!.nextAttemptAtMillis)
        assertEquals(AutomaticBackupActivity.QUOTA_DELAY, rig.status.value.activity)
    }

    @Test
    fun anUncertainCommitIsReconciledWithoutDuplicatingTheCopy() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll()
        rig.engine.prepareNow()
        val stagedId = rig.state!!.staged!!.backupId
        rig.store.control = ControlRecord("active", 0)
        rig.store.uncertainAfterCommit = true
        // The service retries once and finds its own id already stored.
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertEquals(stagedId, rig.store.slots[CloudBackupLimits.AUTO_SLOT]!!.backupId)
        assertEquals(stagedId, rig.state!!.ackedBackupId)
    }

    @Test
    fun signingOutErasesTheCredentialAndTheQueueButNotTheUploadedCopy() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enrolledAndUploaded()
        rig.engine.recordChange()
        rig.engine.prepareNow()
        rig.engine.disable()
        assertNull(rig.storage.state)
        assertTrue(rig.storage.files.isEmpty())
        assertNull(rig.credentials.enrolled)
        assertFalse(rig.storage.erase)
        assertNotNull(rig.store.slots[CloudBackupLimits.AUTO_SLOT])
        assertEquals(AutomaticBackupSetup.NEEDS_SETUP, rig.status.value.setup)
        assertEquals(UploadRun.NOTHING_DUE, rig.engine.uploadDue())
        assertTrue(rig.scheduler.cancelled > 0)
    }

    @Test
    fun aDifferentAccountDisablesTheEnrollment() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll()
        rig.engine.prepareNow()
        // The state belongs to uid-1; an engine whose current account is uid-2 erases it instead of uploading.
        val switched = Rig(this, "uid-2")
        switched.storage.state = rig.storage.state
        switched.storage.files.putAll(rig.storage.files)
        assertEquals(UploadRun.NOTHING_DUE, switched.engine.uploadDue())
        assertNull(switched.storage.state)
        assertTrue(switched.storage.files.isEmpty())
        assertNull(switched.store.slots[CloudBackupLimits.AUTO_SLOT])
    }

    @Test
    fun changingThePasswordCreatesANewEnrollmentAndKeepsTheAcknowledgedCopy() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enrolledAndUploaded()
        val acked = rig.state!!.ackedBackupId
        val firstEnrollment = rig.state!!.enrollmentId

        assertTrue(
            rig.engine.changePassword(pin.copyOf(), "another long password".encodeToByteArray()) is Outcome.Success,
        )
        assertTrue(rig.state!!.enrollmentId != firstEnrollment)
        assertEquals(acked, rig.state!!.ackedBackupId)
        assertTrue(rig.state!!.changesPending)
        assertTrue(rig.storage.files.isEmpty())

        rig.engine.prepareNow()
        rig.clock += 5 * MINUTE
        assertEquals(UploadRun.UPLOADED, rig.engine.uploadDue())
        assertTrue(rig.state!!.ackedBackupId != acked)
    }

    @Test
    fun aFileFromAnOlderEnrollmentIsNeverUploaded() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.enroll()
        rig.engine.prepareNow()
        val current = rig.state!!
        // A restarted engine reads the stored state, whose staged file belongs to an earlier enrollment.
        val restarted = Rig(this, uid)
        restarted.storage.state =
            current.copy(staged = current.staged!!.copy(enrollmentId = "an-older-enrollment")).encode()
        restarted.storage.files.putAll(rig.storage.files)
        assertEquals(UploadRun.NOTHING_DUE, restarted.engine.uploadDue())
        assertNull(restarted.store.slots[CloudBackupLimits.AUTO_SLOT])
        assertTrue(restarted.storage.files.isEmpty())
    }

    @Test
    fun aLostCredentialClearsTheQueueAndAsksForSetupAgain() = runTest {
        val rig = rig()
        rig.enroll()
        rig.credentials.lost = true
        rig.engine.prepareNow()
        assertNull(rig.storage.state)
        assertEquals(AutomaticBackupSetup.NEEDS_SETUP, rig.status.value.setup)
    }

    @Test
    fun aRestoreStartsWithAutomaticBackupOffAndAPasswordOfferedAfterwardsEnrollsOnUnlock() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.engine.start()
        runCurrent()
        rig.enroll()
        rig.engine.vaultReplaced()
        assertNull(rig.storage.state)
        assertEquals(AutomaticBackupSetup.NEEDS_SETUP, rig.status.value.setup)

        rig.engine.offerRestoredPassword(PASSWORD.encodeToByteArray())
        rig.session.state.value = VaultSessionState.Locked
        runCurrent()
        rig.session.state.value = VaultSessionState.Open(2)
        runCurrent()
        assertEquals(AutomaticBackupSetup.ENROLLED, rig.status.value.setup)
        assertTrue(rig.state!!.takeover)
        assertContentEquals(PASSWORD.encodeToByteArray().toList(), rig.credentials.seenPasswords.last())
    }

    @Test
    fun anExpiredRestoredPasswordIsDroppedAtUnlock() = runTest {
        val rig = rig()
        rig.engine.start()
        runCurrent()
        rig.engine.offerRestoredPassword(PASSWORD.encodeToByteArray())
        rig.clock += AutomaticBackupPolicy.RESTORE_HANDOFF_MILLIS + 1
        rig.session.state.value = VaultSessionState.Locked
        runCurrent()
        rig.session.state.value = VaultSessionState.Open(2)
        runCurrent()
        assertEquals(0, rig.credentials.enrollments)
        assertEquals(AutomaticBackupSetup.NEEDS_SETUP, rig.status.value.setup)
    }

    @Test
    fun aChangeLostInTheCrashWindowIsFoundAtTheNextUnlock() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.engine.start()
        runCurrent()
        rig.enrolledAndUploaded()
        assertFalse(rig.status.value.changesPending)

        // The data changed and the process died before the change counter was written: nothing marks it pending.
        val at = Instant.fromEpochMilliseconds(2_000)
        rig.snapshots.result = Outcome.Success(
            emptySnapshot().copy(personalNotes = listOf(PersonalNote(NoteId("note-2"), "other", "text", at, at))),
        )
        val restarted = Rig(this, uid)
        restarted.storage.state = rig.storage.state
        restarted.snapshots.result = rig.snapshots.result
        restarted.credentials.enrolled = rig.credentials.enrolled
        // The restarted engine finds the vault already open, which counts as an unlock.
        restarted.engine.start()
        runCurrent()
        assertTrue(restarted.status.value.changesPending)
    }

    @Test
    fun anUnchangedVaultIsNotMarkedPendingAtUnlock() = runTest {
        val rig = rig()
        rig.snapshots.result = Outcome.Success(nonEmptySnapshot())
        rig.engine.start()
        runCurrent()
        rig.enrolledAndUploaded()
        rig.session.state.value = VaultSessionState.Locked
        runCurrent()
        rig.session.state.value = VaultSessionState.Open(2)
        runCurrent()
        assertFalse(rig.status.value.changesPending)
    }

    @Test
    fun aBiometricUnlockNeverEnrollsFromARestoredPassword() = runTest {
        val rig = rig()
        rig.engine.start()
        runCurrent()
        rig.leases.proof = UnlockProof.Biometric
        rig.engine.offerRestoredPassword(PASSWORD.encodeToByteArray())
        rig.session.state.value = VaultSessionState.Locked
        runCurrent()
        rig.session.state.value = VaultSessionState.Open(2)
        runCurrent()
        assertEquals(0, rig.credentials.enrollments)
    }
}
