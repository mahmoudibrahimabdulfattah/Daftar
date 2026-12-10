package com.mk.daftar.core.cloud.automatic

import com.mk.daftar.core.backup.AutomaticBackupEncoder
import com.mk.daftar.core.backup.BackupError
import com.mk.daftar.core.backup.BackupFormat
import com.mk.daftar.core.backup.BackupPasswordPolicy
import com.mk.daftar.core.backup.BackupSnapshot
import com.mk.daftar.core.backup.BackupSnapshotSource
import com.mk.daftar.core.backup.canonicalForm
import com.mk.daftar.core.cloud.CloudBackupService
import com.mk.daftar.core.cloud.CloudSha256
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import com.mk.daftar.core.domain.cloud.AutomaticBackupActivity
import com.mk.daftar.core.domain.cloud.AutomaticBackupError
import com.mk.daftar.core.domain.cloud.AutomaticBackupPolicy
import com.mk.daftar.core.domain.cloud.AutomaticBackupSetup
import com.mk.daftar.core.domain.cloud.AutomaticBackupStatus
import com.mk.daftar.core.domain.cloud.CloudAccountGateway
import com.mk.daftar.core.domain.cloud.CloudAvailability
import com.mk.daftar.core.domain.cloud.CloudBackupLimits
import com.mk.daftar.core.domain.cloud.CloudError
import com.mk.daftar.core.domain.session.VaultChangeSource
import com.mk.daftar.core.domain.session.VaultReplacementHook
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.security.AutoBackupCredentials
import com.mk.daftar.core.security.AutoBackupDerivation
import com.mk.daftar.core.security.AutoBackupError
import com.mk.daftar.core.security.AutoBackupKdf
import com.mk.daftar.core.security.SecretBytes
import com.mk.daftar.core.security.SecurityError
import com.mk.daftar.core.security.SessionLeases
import com.mk.daftar.core.security.UnlockProof
import kotlin.random.Random
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What one scheduled upload run did, for the worker and for tests. */
enum class UploadRun { NOTHING_DUE, UPLOADED, WAITING, PAUSED, FAILED }

/**
 * Always-on automatic backup of the signed-in account.
 *
 * The flow is: every committed change is counted ([recordChange]) and persisted; preparation encrypts the latest
 * snapshot immediately, while the vault is open and with the key sealed at enrollment, and stages only ciphertext;
 * [uploadDue], run by a unique network-constrained job, sends the staged file to the `auto` slot after a quiet period.
 * The uploader holds no capability to read the vault or unseal the key. A success acknowledges only the revision its file
 * held, so later changes stay pending. Every write to `auto` is a compare-and-set against the id this device last wrote.
 *
 * Operations are serialized by [lock]; a network call runs outside it, and its result is applied only if the enrollment
 * it started under ([epoch]) is still current, so a sign-out or a password change never has a stale upload resurrected.
 */
internal class AutomaticBackupEngine(
    private val gateway: CloudAccountGateway,
    private val service: CloudBackupService,
    private val snapshots: BackupSnapshotSource,
    private val encoder: AutomaticBackupEncoder,
    private val credentials: AutoBackupCredentials,
    private val leases: SessionLeases,
    private val changes: VaultChangeSource,
    private val session: VaultSession,
    private val storage: AutomaticBackupStorage,
    private val scheduler: AutomaticBackupScheduler,
    private val scope: CoroutineScope,
    private val appVersion: String,
    private val now: () -> Long,
    private val jitterPercent: () -> Int = { Random.nextInt(0, 101) },
) : AutomaticBackup,
    VaultReplacementHook {

    private val lock = Mutex()
    private var loaded = false
    private var state: AutoState? = null
    private var epoch = 0L
    private var started = false

    /** Transient, memory-only: shown while the matching work runs. */
    private var working: AutomaticBackupActivity? = null
    private var unlockRequired = false

    private var restored: ByteArray? = null
    private var restoredAt = 0L

    private val prepareRequests = Channel<Unit>(Channel.CONFLATED)
    private val mutableStatus = MutableStateFlow(AutomaticBackupStatus())
    override val status: StateFlow<AutomaticBackupStatus> = mutableStatus.asStateFlow()

    // region lifecycle

    override fun start() {
        if (started) return
        started = true
        scope.launch {
            lock.withLock { load() }
            retryPendingErase()
            lock.withLock {
                publish()
                reschedule()
            }
            launch { changes.changes.collect { recordChange() } }
            launch {
                session.state.map { it is VaultSessionState.Open }.distinctUntilChanged().collect { open ->
                    if (open) onUnlocked()
                }
            }
            launch { gateway.account.collect { onAccount(it?.uid) } }
            launch {
                for (request in prepareRequests) {
                    delay(AutomaticBackupPolicy.PREPARE_SETTLE_MILLIS)
                    prepareNow()
                }
            }
        }
    }

    private suspend fun load() {
        if (loaded) return
        loaded = true
        state = storage.readState()?.let { AutoState.decode(it) }
    }

    private suspend fun retryPendingErase() {
        if (storage.erasePending() && credentials.erase() is Outcome.Success) storage.setErasePending(false)
    }

    // endregion

    // region changes and preparation

    /** Counts one committed change durably, then asks for a preparation. */
    internal suspend fun recordChange() {
        lock.withLock {
            load()
            val current = state ?: return
            val at = now()
            commit(
                current.copy(
                    changeRevision = current.changeRevision + 1,
                    firstPendingAtMillis = current.firstPendingAtMillis ?: at,
                    lastChangeAtMillis = at,
                    pause = current.pause.takeIf { it != AutoPause.OVERSIZE },
                ),
            )
            publish()
        }
        prepareRequests.trySend(Unit)
    }

    override fun recoveryChanged() {
        // A file prepared under the previous recovery state is stale: count it as a change and rebuild.
        scope.launch { recordChange() }
    }

    private suspend fun onUnlocked() {
        val offered = lock.withLock {
            load()
            val password = restored
            restored = null
            if (password != null && now() - restoredAt > AutomaticBackupPolicy.RESTORE_HANDOFF_MILLIS) {
                password.fill(0)
                null
            } else {
                password
            }
        }
        if (offered != null) enrollFromRestore(offered)
        verifyAgainstAcknowledged()
        val needed = lock.withLock { state?.let { needsPrepare(it) } == true }
        if (needed) prepareRequests.trySend(Unit)
    }

    private fun needsPrepare(current: AutoState): Boolean = current.changesPending &&
        current.pause != AutoPause.OVERSIZE &&
        (current.staged?.revision ?: -1L) < current.changeRevision

    /** Prepares the latest snapshot while the vault is open. Coalesces: the revision is captured before the read. */
    internal suspend fun prepareNow() {
        val begin = lock.withLock {
            load()
            val current = state ?: return
            if (!needsPrepare(current)) return
            working = AutomaticBackupActivity.PREPARING
            publish()
            current to epoch
        }
        val (before, startedEpoch) = begin
        val outcome = prepareFile(before)
        lock.withLock {
            working = null
            val current = state
            if (current == null || epoch != startedEpoch) {
                publish()
                return
            }
            when (outcome) {
                is Prepared.Ready -> {
                    val meta = StagedMeta(
                        backupId = outcome.backupId,
                        enrollmentId = current.enrollmentId,
                        revision = before.changeRevision,
                        sha256 = outcome.sha256,
                        size = outcome.bytes.size,
                        empty = outcome.empty,
                        contentDigest = outcome.digest,
                    )
                    if (storage.writeFile(StagedKind.STAGED, outcome.bytes)) {
                        unlockRequired = false
                        commit(current.copy(staged = meta, notice = AutoNotice.NONE))
                    } else {
                        commit(current.copy(notice = AutoNotice.FAILED))
                    }
                }

                Prepared.Locked -> unlockRequired = true

                Prepared.Oversize -> commit(current.copy(pause = AutoPause.OVERSIZE))

                Prepared.Failed -> commit(current.copy(notice = AutoNotice.FAILED))

                Prepared.CredentialLost -> {
                    epoch += 1
                    clearLocked()
                }
            }
            publish()
            reschedule()
        }
        // Edits that arrived while this ran asked again; the channel is conflated, so one more pass covers them all.
    }

    private sealed interface Prepared {
        class Ready(
            val bytes: ByteArray,
            val sha256: String,
            val backupId: String,
            val empty: Boolean,
            val digest: String,
        ) : Prepared
        data object Locked : Prepared
        data object Oversize : Prepared
        data object Failed : Prepared
        data object CredentialLost : Prepared
    }

    private suspend fun prepareFile(current: AutoState): Prepared {
        val backupId = service.newBackupId() ?: return Prepared.Failed
        val built = leases.withLease<Any> { lease ->
            val derivation = when (val sealed = credentials.unseal(lease, current.uid)) {
                is Outcome.Success -> sealed.data
                is Outcome.Failure -> return@withLease sealed.error.toPrepared()
            }
            try {
                val snapshot = when (val read = snapshots.read()) {
                    is Outcome.Success -> read.data
                    is Outcome.Failure -> return@withLease read.error.toPrepared()
                }
                // Recovery lookup failure or any other refusal writes nothing: encryption is never downgraded.
                when (
                    val encoded = encoder.encode(
                        snapshot,
                        derivation,
                        Instant.fromEpochMilliseconds(now()),
                        appVersion,
                    )
                ) {
                    is Outcome.Failure -> encoded.error.toPrepared()

                    is Outcome.Success -> Built(
                        encoded.data,
                        snapshot.recordCount == 0,
                        contentDigest(derivation, snapshot),
                    )
                }
            } finally {
                derivation.close()
            }
        } ?: return Prepared.Locked
        return when (built) {
            is Built -> {
                val bytes = built.bytes
                when {
                    bytes.size > CloudBackupLimits.MAX_CIPHERTEXT_BYTES -> Prepared.Oversize
                    bytes.size < CloudBackupLimits.MIN_CIPHERTEXT_BYTES -> Prepared.Failed
                    else -> Prepared.Ready(bytes, CloudSha256.hexDigest(bytes), backupId, built.empty, built.digest)
                }
            }

            is Prepared -> built

            else -> Prepared.Failed
        }
    }

    private class Built(val bytes: ByteArray, val empty: Boolean, val digest: String)

    /** A digest of the vault content keyed with the enrollment key, so the stored value is not a bare hash of records. */
    private fun contentDigest(derivation: AutoBackupDerivation, snapshot: BackupSnapshot): String {
        val content = snapshot.canonicalForm().encodeToByteArray()
        val keyed = derivation.key.use { key -> key + content }
        return try {
            CloudSha256.hexDigest(keyed)
        } finally {
            keyed.fill(0)
        }
    }

    /**
     * Closes the crash window between a data commit and the persisted change counter. Every unlock compares the vault with
     * the content the last acknowledged upload held; a difference with nothing pending is a change that was lost, and it
     * is counted now.
     */
    private suspend fun verifyAgainstAcknowledged() {
        val current = lock.withLock { state }
        if (current == null || current.changesPending) return
        val digest = leases.withLease<String?> { lease ->
            val derivation = (credentials.unseal(lease, current.uid) as? Outcome.Success)?.data ?: return@withLease null
            try {
                val snapshot = (snapshots.read() as? Outcome.Success)?.data ?: return@withLease null
                contentDigest(derivation, snapshot)
            } finally {
                derivation.close()
            }
        } ?: return
        val unchanged = lock.withLock { state?.let { it.changesPending || it.ackedDigest == digest } ?: true }
        if (!unchanged) recordChange()
    }

    private fun AutoBackupError.toPrepared(): Prepared = when (this) {
        AutoBackupError.NotEnrolled,
        AutoBackupError.IdentityMismatch,
        AutoBackupError.Corrupt,
        AutoBackupError.HardwareKeyUnavailable,
        -> Prepared.CredentialLost

        AutoBackupError.SessionRequired -> Prepared.Locked

        else -> Prepared.Failed
    }

    private fun BackupError.toPrepared(): Prepared = when (this) {
        BackupError.TooLarge, BackupError.TooManyRecords -> Prepared.Oversize

        is BackupError.Storage -> when (error) {
            StorageError.Locked, StorageError.SessionEnded -> Prepared.Locked
            else -> Prepared.Failed
        }

        else -> Prepared.Failed
    }

    // endregion

    // region upload

    /**
     * One scheduled run: sends the oldest prepared file that is due. Needs no vault session and no key. Returns what it
     * did; every outcome has already rescheduled whatever remains.
     */
    internal suspend fun uploadDue(): UploadRun {
        val plan = lock.withLock {
            load()
            val current = state ?: return UploadRun.NOTHING_DUE
            val account = gateway.currentAccount()
            when {
                account == null -> {
                    commit(current.copy(pause = current.pause ?: AutoPause.SIGN_IN))
                    publish()
                    return UploadRun.PAUSED
                }

                account.uid != current.uid -> {
                    disableLocked()
                    return UploadRun.NOTHING_DUE
                }

                current.pause != null -> return UploadRun.PAUSED
            }
            val kind = if (current.inflight != null) StagedKind.INFLIGHT else StagedKind.STAGED
            val meta = (if (kind == StagedKind.INFLIGHT) current.inflight else current.staged)
                ?: return UploadRun.NOTHING_DUE
            if (meta.enrollmentId != current.enrollmentId) {
                storage.deleteFile(kind)
                commit(if (kind == StagedKind.INFLIGHT) current.copy(inflight = null) else current.copy(staged = null))
                return UploadRun.NOTHING_DUE
            }
            val at = now()
            val due = dueAt(current, meta, kind)
            if (at < due) {
                reschedule()
                return UploadRun.WAITING
            }
            val bytes = storage.readFile(kind)
            if (bytes == null || bytes.size != meta.size || CloudSha256.hexDigest(bytes) != meta.sha256) {
                // A damaged file is never sent. The next change prepares a new one.
                storage.deleteFile(kind)
                commit(
                    if (kind == StagedKind.INFLIGHT) {
                        current.copy(inflight = null, notice = AutoNotice.FAILED)
                    } else {
                        current.copy(
                            staged = null,
                            notice = AutoNotice.FAILED,
                            changeRevision =
                                current.changeRevision + 1,
                        )
                    },
                )
                publish()
                prepareRequests.trySend(Unit)
                return UploadRun.FAILED
            }
            commit(current.copy(lastDispatchAtMillis = at))
            working = AutomaticBackupActivity.UPLOADING
            publish()
            Dispatch(current, meta, kind, bytes, epoch)
        }
        val result = try {
            val control = service.ensureControl(plan.state.uid)
            if (control is Outcome.Failure) {
                Outcome.Failure(control.error)
            } else {
                service.uploadAutomatic(
                    uid = plan.state.uid,
                    backupId = plan.meta.backupId,
                    ciphertext = plan.bytes,
                    sha256 = plan.meta.sha256,
                    expectedBackupId = plan.state.ackedBackupId,
                    takeover = plan.state.takeover && !plan.meta.empty,
                )
            }
        } finally {
            plan.bytes.fill(0)
        }
        return lock.withLock {
            working = null
            if (epoch != plan.epoch) {
                publish()
                return UploadRun.NOTHING_DUE
            }
            val current = state ?: return UploadRun.NOTHING_DUE
            val run = apply(current, plan, result)
            publish()
            reschedule()
            run
        }
    }

    private class Dispatch(
        val state: AutoState,
        val meta: StagedMeta,
        val kind: StagedKind,
        val bytes: ByteArray,
        val epoch: Long,
    )

    /** Applies one upload outcome under the lock. */
    private suspend fun apply(
        current: AutoState,
        plan: Dispatch,
        result: Outcome<com.mk.daftar.core.domain.cloud.CloudBackupVersion, CloudError>,
    ): UploadRun {
        val at = now()
        // The state may have moved on while the upload ran (new edits, a newer staged file): merge into the latest.
        when (result) {
            is Outcome.Success -> {
                storage.deleteFile(plan.kind)
                val acked = maxOf(current.ackedRevision, plan.meta.revision)
                val stillPending = current.changeRevision > acked
                commit(
                    current.copy(
                        ackedRevision = acked,
                        ackedBackupId = plan.meta.backupId,
                        ackedAtMillis = result.data.createdAtMillis ?: at,
                        ackedDigest = plan.meta.contentDigest.ifEmpty { null },
                        takeover = false,
                        staged = if (plan.kind == StagedKind.STAGED) null else current.staged,
                        inflight = if (plan.kind == StagedKind.INFLIGHT) null else current.inflight,
                        attempts = 0,
                        nextAttemptAtMillis = null,
                        notice = AutoNotice.NONE,
                        firstPendingAtMillis = if (stillPending) current.lastChangeAtMillis ?: at else null,
                    ),
                )
                return UploadRun.UPLOADED
            }

            is Outcome.Failure -> when (result.error) {
                CloudError.OTHER_WRITER -> {
                    commit(current.copy(pause = AutoPause.OTHER_WRITER))
                    return UploadRun.PAUSED
                }

                CloudError.NOT_SIGNED_IN, CloudError.UNAVAILABLE -> {
                    commit(current.copy(pause = AutoPause.SIGN_IN))
                    return UploadRun.PAUSED
                }

                CloudError.DELETING -> {
                    epoch += 1
                    clearLocked()
                    return UploadRun.PAUSED
                }

                CloudError.QUOTA_EXCEEDED -> {
                    commit(
                        current.copy(
                            attempts = current.attempts + 1,
                            nextAttemptAtMillis = at + AutomaticBackupPolicy.QUOTA_PAUSE_MILLIS,
                            notice = AutoNotice.QUOTA,
                        ),
                    )
                    return UploadRun.WAITING
                }

                CloudError.UNKNOWN_OUTCOME -> {
                    // The file may be stored. It keeps its id and bytes and is reconciled before anything newer is sent.
                    val moved =
                        plan.kind == StagedKind.INFLIGHT || storage.moveFile(StagedKind.STAGED, StagedKind.INFLIGHT)
                    val base = if (plan.kind == StagedKind.STAGED && moved) {
                        current.copy(
                            inflight = plan.meta,
                            staged = current.staged?.takeIf { it.backupId != plan.meta.backupId },
                        )
                    } else {
                        current
                    }
                    commit(retryLater(base, AutoNotice.FAILED, at))
                    return UploadRun.WAITING
                }

                CloudError.OFFLINE -> {
                    commit(retryLater(current, AutoNotice.OFFLINE, at))
                    return UploadRun.WAITING
                }

                else -> {
                    commit(retryLater(current, AutoNotice.FAILED, at))
                    return UploadRun.FAILED
                }
            }
        }
    }

    private fun retryLater(current: AutoState, notice: AutoNotice, at: Long): AutoState {
        val attempts = current.attempts + 1
        return current.copy(
            attempts = attempts,
            nextAttemptAtMillis = at + AutomaticBackupPolicy.retryDelayMillis(attempts, jitterPercent()),
            notice = notice,
        )
    }

    private fun dueAt(current: AutoState, meta: StagedMeta, kind: StagedKind): Long {
        // A retry time already encodes its own back-off; the dispatch floor would only stretch the short steps.
        current.nextAttemptAtMillis?.let { return it }
        // A deliberate takeover is one explicit action by the owner and does not wait for the floor.
        if (current.takeover) return Long.MIN_VALUE
        if (kind == StagedKind.INFLIGHT || current.ackedRevision == 0L) {
            // A file that was already sent once, a deliberate takeover and the first backup do not wait for a quiet period.
            return floorAt(current)
        }
        val first = current.firstPendingAtMillis ?: now()
        val last = current.lastChangeAtMillis ?: first
        return AutomaticBackupPolicy.dueAtMillis(first, last, current.lastDispatchAtMillis)
    }

    private fun floorAt(current: AutoState): Long =
        current.lastDispatchAtMillis?.plus(AutomaticBackupPolicy.DISPATCH_FLOOR_MILLIS) ?: Long.MIN_VALUE

    /** Plans the next run from the persisted state. Called after every state change, under the lock. */
    private fun reschedule() {
        val current = state
        val target = current?.inflight ?: current?.staged
        if (current == null || target == null || current.pause != null) {
            scheduler.cancel()
            return
        }
        val kind = if (current.inflight != null) StagedKind.INFLIGHT else StagedKind.STAGED
        // Compared before subtracting: "due now" is Long.MIN_VALUE, and MIN_VALUE - now overflows to a huge delay.
        val due = dueAt(current, target, kind)
        val clock = now()
        scheduler.schedule(if (due <= clock) 0 else due - clock)
    }

    // endregion

    // region setup and transitions

    override suspend fun enroll(
        pin: ByteArray,
        password: ByteArray,
        replaceExisting: Boolean,
    ): Outcome<Unit, AutomaticBackupError> = enrollWith(pin, password, replaceExisting, keepAcknowledged = false)

    override suspend fun changePassword(pin: ByteArray, password: ByteArray): Outcome<Unit, AutomaticBackupError> =
        enrollWith(pin, password, takeover = false, keepAcknowledged = true)

    private suspend fun enrollWith(
        pin: ByteArray,
        password: ByteArray,
        takeover: Boolean,
        keepAcknowledged: Boolean,
    ): Outcome<Unit, AutomaticBackupError> {
        val secret = SecretBytes.copyOf(pin)
        try {
            val account = gateway.currentAccount() ?: return failure(AutomaticBackupError.NOT_SIGNED_IN)
            if (BackupPasswordPolicy.problem(password.decodeToString()) != null) {
                return failure(AutomaticBackupError.PASSWORD_INVALID)
            }
            val enrolled = enrollCredential(secret, password, account.uid)
            val enrollmentId = when (enrolled) {
                is Outcome.Failure -> return Outcome.Failure(enrolled.error)
                is Outcome.Success -> enrolled.data
            }
            lock.withLock {
                load()
                val previous = state
                val kept = previous?.takeIf { keepAcknowledged && it.uid == account.uid }
                epoch += 1
                storage.deleteFile(StagedKind.STAGED)
                storage.deleteFile(StagedKind.INFLIGHT)
                val at = now()
                commit(
                    AutoState(
                        uid = account.uid,
                        enrollmentId = enrollmentId,
                        changeRevision = 1,
                        firstPendingAtMillis = at,
                        lastChangeAtMillis = at,
                        ackedBackupId = kept?.ackedBackupId,
                        ackedAtMillis = kept?.ackedAtMillis,
                        takeover = takeover && kept == null,
                    ),
                )
                publish()
            }
            prepareRequests.trySend(Unit)
            return Outcome.Success(Unit)
        } finally {
            pin.fill(0)
            password.fill(0)
            secret.wipe()
        }
    }

    private suspend fun enrollCredential(
        pin: SecretBytes?,
        password: ByteArray,
        uid: String,
    ): Outcome<String, AutomaticBackupError> {
        for (profile in listOf(STANDARD_KDF, LOW_MEMORY_KDF)) {
            val copy = password.copyOf()
            val sealed = leases.withLease { lease -> credentials.enroll(lease, copy, uid, profile, pin) }
                ?: return failure(AutomaticBackupError.LOCKED)
            when (sealed) {
                is Outcome.Success -> return Outcome.Success(sealed.data)

                is Outcome.Failure -> {
                    val error = sealed.error
                    // Only a memory shortage retries, once, with the smaller profile the format also reads.
                    val memory = error is AutoBackupError.Security && error.error == SecurityError.InsufficientMemory
                    if (!memory) return Outcome.Failure(error.toSetupError())
                }
            }
        }
        return failure(AutomaticBackupError.INSUFFICIENT_MEMORY)
    }

    private fun AutoBackupError.toSetupError(): AutomaticBackupError = when (this) {
        AutoBackupError.WrongPin -> AutomaticBackupError.WRONG_PIN
        is AutoBackupError.Throttled -> AutomaticBackupError.PIN_THROTTLED
        AutoBackupError.Unsupported -> AutomaticBackupError.UNSUPPORTED
        AutoBackupError.HardwareKeyUnavailable -> AutomaticBackupError.HARDWARE_UNAVAILABLE
        AutoBackupError.SessionRequired -> AutomaticBackupError.LOCKED
        else -> AutomaticBackupError.FAILED
    }

    private fun failure(error: AutomaticBackupError): Outcome.Failure<AutomaticBackupError> = Outcome.Failure(error)

    override suspend fun takeOver() {
        lock.withLock {
            load()
            val current = state ?: return
            if (current.pause != AutoPause.OTHER_WRITER) return
            commit(current.copy(pause = null, takeover = true, attempts = 0, nextAttemptAtMillis = null))
            publish()
            reschedule()
        }
        prepareRequests.trySend(Unit)
    }

    override fun offerRestoredPassword(password: ByteArray) {
        restored?.fill(0)
        restored = password.copyOf()
        restoredAt = now()
        password.fill(0)
    }

    /** The first PIN unlock after a cloud restore enrolls with the password the owner just typed. */
    private suspend fun enrollFromRestore(password: ByteArray) {
        try {
            val account = gateway.currentAccount() ?: return
            // No PIN is passed: the lease itself must be proven with the PIN, so a biometric session never enrolls.
            val sealed = leases.withLease { lease ->
                if (lease.proof != UnlockProof.Pin) {
                    null
                } else {
                    credentials.enroll(lease, password.copyOf(), account.uid, STANDARD_KDF, null)
                }
            }
            val id = (sealed as? Outcome.Success)?.data ?: return
            lock.withLock {
                epoch += 1
                storage.deleteFile(StagedKind.STAGED)
                storage.deleteFile(StagedKind.INFLIGHT)
                val at = now()
                // The owner just restored this account's data on purpose, so the new copy may replace the stored one.
                commit(
                    AutoState(
                        uid = account.uid,
                        enrollmentId = id,
                        changeRevision = 1,
                        firstPendingAtMillis = at,
                        lastChangeAtMillis = at,
                        takeover = true,
                    ),
                )
                publish()
            }
            prepareRequests.trySend(Unit)
        } finally {
            password.fill(0)
        }
    }

    private suspend fun onAccount(uid: String?) {
        lock.withLock {
            load()
            val current = state
            when {
                current == null -> Unit

                uid == null -> commit(current.copy(pause = current.pause ?: AutoPause.SIGN_IN))

                uid != current.uid -> {
                    disableLocked()
                    return
                }

                current.pause == AutoPause.SIGN_IN -> commit(current.copy(pause = null, attempts = 0))
            }
            publish()
            reschedule()
        }
    }

    override suspend fun disable() {
        lock.withLock {
            load()
            disableLocked()
        }
    }

    override suspend fun vaultReplaced() {
        // The restored vault starts with automatic backup off, and nothing of the previous vault is uploaded afterwards.
        disable()
    }

    private suspend fun disableLocked() {
        epoch += 1
        clearLocked()
        storage.setErasePending(true)
        if (credentials.erase() is Outcome.Success) storage.setErasePending(false)
    }

    private suspend fun clearLocked() {
        scheduler.cancel()
        storage.clear()
        state = null
        working = null
        unlockRequired = false
        publish()
    }

    // endregion

    // region state

    private suspend fun commit(next: AutoState) {
        state = next
        storage.writeState(next.encode())
    }

    private fun publish() {
        val current = state
        val account = gateway.currentAccount()
        val setup = when {
            gateway.availability == CloudAvailability.UNAVAILABLE -> AutomaticBackupSetup.UNSUPPORTED
            current != null -> AutomaticBackupSetup.ENROLLED
            account == null -> AutomaticBackupSetup.SIGNED_OUT
            else -> AutomaticBackupSetup.NEEDS_SETUP
        }
        mutableStatus.value = AutomaticBackupStatus(
            setup = setup,
            activity = if (current == null) AutomaticBackupActivity.IDLE else activityOf(current),
            lastUploadedAtMillis = current?.ackedAtMillis,
            changesPending = current?.changesPending == true,
        )
    }

    private fun activityOf(current: AutoState): AutomaticBackupActivity = working ?: when {
        current.pause == AutoPause.OTHER_WRITER -> AutomaticBackupActivity.OTHER_WRITER
        current.pause == AutoPause.OVERSIZE -> AutomaticBackupActivity.OVERSIZE
        current.pause == AutoPause.SIGN_IN -> AutomaticBackupActivity.SIGN_IN_REQUIRED
        current.notice == AutoNotice.QUOTA -> AutomaticBackupActivity.QUOTA_DELAY
        current.notice == AutoNotice.OFFLINE -> AutomaticBackupActivity.WAITING_FOR_CONNECTION
        current.notice == AutoNotice.FAILED -> AutomaticBackupActivity.FAILED
        unlockRequired && current.changesPending -> AutomaticBackupActivity.UNLOCK_REQUIRED
        else -> AutomaticBackupActivity.IDLE
    }

    // endregion

    private companion object {
        val STANDARD_KDF = AutoBackupKdf(BackupFormat.MEMORY_KIB, BackupFormat.PASSES)
        val LOW_MEMORY_KDF = AutoBackupKdf(BackupFormat.LOW_MEMORY_KIB, BackupFormat.PASSES)
    }
}
