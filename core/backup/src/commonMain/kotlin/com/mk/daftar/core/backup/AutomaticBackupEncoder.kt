package com.mk.daftar.core.backup

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.security.AutoBackupDerivation
import kotlin.time.Instant

/**
 * Writes automatic backups from the cached derivation of an enrollment, never from a password. The container is the same
 * frozen format as a manual export: version one without a recovery key, version two with one. The enrollment salt is
 * reused across its exports, while every export draws a fresh payload nonce and, for version two, fresh backup-key and
 * wrapping nonces.
 *
 * The caller owns [AutoBackupDerivation] and closes it when the preparation ends. The encoder never keeps it.
 */
interface AutomaticBackupEncoder {
    /** Returns the complete file, or the reason nothing was written. */
    suspend fun encode(
        snapshot: BackupSnapshot,
        derivation: AutoBackupDerivation,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError>
}

/** The production encoder: the frozen `.dftar` codec, keyed by the enrollment's cached derivation. */
class CodecAutomaticBackupEncoder(private val codec: BackupCodec) : AutomaticBackupEncoder {
    override suspend fun encode(
        snapshot: BackupSnapshot,
        derivation: AutoBackupDerivation,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError> = codec.encodeWithDerivation(snapshot, derivation, exportedAt, appVersion)
}
