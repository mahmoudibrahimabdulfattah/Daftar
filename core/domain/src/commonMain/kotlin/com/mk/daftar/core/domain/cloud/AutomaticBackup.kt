package com.mk.daftar.core.domain.cloud

import com.mk.daftar.core.common.Outcome
import kotlinx.coroutines.flow.StateFlow

// Always-on automatic encrypted backup (Android). Once an account is signed in and the backup password is set, every
// committed change reaches the `auto` slot. There is no switch: signing out is the only way to stop it.

/** The timing policy. Preparation is immediate and only the upload waits. All values are milliseconds. */
object AutomaticBackupPolicy {
    // Uploads follow a change within seconds (owner decision, 11 Dec 2026). The short quiet time folds a burst of saves
    // into one upload, and the floor keeps a long editing session to at most four uploads a minute.

    /** An upload waits for this long without a further change. */
    const val QUIET_MILLIS: Long = 3_000L

    /** Continuous editing never delays the first pending change by more than this. */
    const val MAX_WAIT_MILLIS: Long = 10_000L

    /** Minimum time between two automatic upload dispatches. */
    const val DISPATCH_FLOOR_MILLIS: Long = 15_000L

    /** Edits within this window share one preparation. */
    const val PREPARE_SETTLE_MILLIS: Long = 1_000L

    /** Retry delays after a transient failure: 1, 5, 15, then 60 minutes, each with up to 20% added jitter. */
    val RETRY_MILLIS: List<Long> = listOf(60_000L, 5 * 60_000L, 15 * 60_000L, 60 * 60_000L)

    /** A shared-quota refusal pauses uploads for at least this long. */
    const val QUOTA_PAUSE_MILLIS: Long = 24 * 60 * 60_000L

    /** A password from a completed cloud restore is kept in memory for this long, waiting for the first unlock. */
    private const val JITTER_PERCENT = 20L
    private const val PERCENT_SQUARED = 10_000L
    const val RESTORE_HANDOFF_MILLIS: Long = 15 * 60_000L

    /**
     * The delay of attempt number [attempt] (starting at one), plus [jitterPercent] (0..100) of the 20% allowance. The delay never
     * exceeds the last step by more than the jitter, so retries are bounded.
     */
    fun retryDelayMillis(attempt: Int, jitterPercent: Int): Long {
        val base = RETRY_MILLIS[(attempt - 1).coerceIn(0, RETRY_MILLIS.lastIndex)]
        return base + base * JITTER_PERCENT * jitterPercent.coerceIn(0, 100) / PERCENT_SQUARED
    }

    /**
     * When the next upload is due: after [QUIET_MILLIS] of quiet but never later than [MAX_WAIT_MILLIS] after the first
     * pending change, and never before the dispatch floor since [lastDispatchAtMillis].
     */
    fun dueAtMillis(firstPendingAtMillis: Long, lastChangeAtMillis: Long, lastDispatchAtMillis: Long?): Long {
        val debounced = minOf(lastChangeAtMillis + QUIET_MILLIS, firstPendingAtMillis + MAX_WAIT_MILLIS)
        val floor = lastDispatchAtMillis?.plus(DISPATCH_FLOOR_MILLIS) ?: Long.MIN_VALUE
        return maxOf(debounced, floor)
    }
}

/** Whether this installation can run automatic backup, and how far its setup is. */
enum class AutomaticBackupSetup {
    /** iOS and desktop: no automatic uploads in this release. */
    UNSUPPORTED,

    /** Cloud is signed out. */
    SIGNED_OUT,

    /** Signed in, but the backup password has not been set (or its credential was lost). */
    NEEDS_SETUP,

    /** Enrolled: every committed change is backed up. */
    ENROLLED,
}

/** What the uploader is doing or waiting for. Never carries a record's content. */
enum class AutomaticBackupActivity {
    IDLE,
    PREPARING,
    UPLOADING,
    WAITING_FOR_CONNECTION,

    /** Changes are pending but the vault was locked before they could be prepared. */
    UNLOCK_REQUIRED,
    QUOTA_DELAY,

    /** Another device replaced or deleted the automatic copy. Uploads are paused until the owner decides. */
    OTHER_WRITER,
    OVERSIZE,

    /** Sign-in was refused or lost. Uploads wait for an explicit sign-in. */
    SIGN_IN_REQUIRED,
    FAILED,
}

/** The state the UI shows. [lastUploadedAtMillis] is kept next to every pending or error state. */
data class AutomaticBackupStatus(
    val setup: AutomaticBackupSetup = AutomaticBackupSetup.UNSUPPORTED,
    val activity: AutomaticBackupActivity = AutomaticBackupActivity.IDLE,
    val lastUploadedAtMillis: Long? = null,
    val changesPending: Boolean = false,
)

/** Why setting up or changing the automatic backup password failed. None of the variants carries a secret. */
enum class AutomaticBackupError {
    NOT_SIGNED_IN,
    WRONG_PIN,
    PIN_THROTTLED,
    PASSWORD_INVALID,
    UNSUPPORTED,
    HARDWARE_UNAVAILABLE,
    INSUFFICIENT_MEMORY,

    /** The vault is locked or was locked while the action ran. */
    LOCKED,
    FAILED,
}

/**
 * The automatic backup of the signed-in account. Features see this contract only. Secrets cross it as byte arrays the
 * implementation wipes before it returns.
 */
interface AutomaticBackup {
    val status: StateFlow<AutomaticBackupStatus>

    /** Starts watching changes, the session and the account. Safe to call more than once. */
    fun start()

    /**
     * Sets the backup password: verifies [pin], derives the key with a fresh salt, seals it under the dedicated hardware
     * key and starts the first upload. With [replaceExisting] the automatic copy already stored for this account is
     * replaced; without it an existing copy pauses the upload until the owner chooses. [pin] and [password] are wiped.
     */
    suspend fun enroll(
        pin: ByteArray,
        password: ByteArray,
        replaceExisting: Boolean,
    ): Outcome<Unit, AutomaticBackupError>

    /**
     * Replaces the enrollment with a new salt and key, after [pin] is verified. The previous uploads stay as they are,
     * still opened by their own password; a replacement is scheduled at once.
     */
    suspend fun changePassword(pin: ByteArray, password: ByteArray): Outcome<Unit, AutomaticBackupError>

    /** After [AutomaticBackupActivity.OTHER_WRITER]: this device takes over the automatic copy and resumes. */
    suspend fun takeOver()

    /**
     * A cloud restore just opened a backup with [password]. Kept in memory only, wiped on use, on a lock without an unlock
     * and after [AutomaticBackupPolicy.RESTORE_HANDOFF_MILLIS]; the first PIN unlock after the restore enrolls with it.
     */
    fun offerRestoredPassword(password: ByteArray)

    /** The recovery key was created or replaced: a file prepared under the old state is stale and is rebuilt. */
    fun recoveryChanged()

    /** Stops uploads and erases the credential and queue. Uploaded backups stay. Used on sign-out and account switch. */
    suspend fun disable()
}

/** The default on platforms without automatic backup. */
object UnsupportedAutomaticBackup : AutomaticBackup {
    private val unsupported = kotlinx.coroutines.flow.MutableStateFlow(AutomaticBackupStatus())

    override val status: StateFlow<AutomaticBackupStatus> get() = unsupported

    override fun start() = Unit

    override suspend fun enroll(
        pin: ByteArray,
        password: ByteArray,
        replaceExisting: Boolean,
    ): Outcome<Unit, AutomaticBackupError> {
        pin.fill(0)
        password.fill(0)
        return Outcome.Failure(AutomaticBackupError.UNSUPPORTED)
    }

    override suspend fun changePassword(pin: ByteArray, password: ByteArray): Outcome<Unit, AutomaticBackupError> =
        enroll(pin, password, replaceExisting = false)

    override suspend fun takeOver() = Unit

    override fun offerRestoredPassword(password: ByteArray) = password.fill(0)

    override fun recoveryChanged() = Unit

    override suspend fun disable() = Unit
}
