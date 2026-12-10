package com.mk.daftar.core.cloud.automatic

/** Which prepared file. Both hold ciphertext only. */
enum class StagedKind { STAGED, INFLIGHT }

/**
 * Private, no-backup storage for the state text and the prepared ciphertext files. Every write is atomic: a reader sees
 * the previous bytes or the new bytes, never a mix. Writes return false when they could not be made durable.
 */
interface AutomaticBackupStorage {
    suspend fun readState(): String?

    suspend fun writeState(text: String): Boolean

    suspend fun readFile(kind: StagedKind): ByteArray?

    suspend fun writeFile(kind: StagedKind, bytes: ByteArray): Boolean

    suspend fun deleteFile(kind: StagedKind)

    /** Replaces [to] with [from], atomically. */
    suspend fun moveFile(from: StagedKind, to: StagedKind): Boolean

    /** Removes the state and every file. */
    suspend fun clear()

    /** True while the sealed credential still has to be erased, so a failed erase is retried at the next start. */
    suspend fun erasePending(): Boolean

    suspend fun setErasePending(pending: Boolean)
}

/** Schedules the one unique, network-constrained upload run. */
interface AutomaticBackupScheduler {
    /** Runs the upload after [delayMillis], replacing any run already scheduled. */
    fun schedule(delayMillis: Long)

    fun cancel()
}
