package com.mk.daftar.core.security

import com.mk.daftar.core.common.Outcome

/** The purpose name of the dedicated automatic-backup protector. It is never shared with the PIN or biometric keys. */
internal const val AUTO_BACKUP_PURPOSE: String = "auto-backup.v1"

/** The file that holds the sealed automatic-backup record inside a generation's security directory. */
internal const val AUTO_BACKUP_FILE: String = "auto-backup.v1.bin"

/** The KDF an automatic-backup enrollment was derived with. Only the Argon2id v1.3 policy is accepted. */
data class AutoBackupKdf(val memoryKiB: Int, val passes: Int)

/** The vault and data-key identifiers of the open session, read from the PIN envelope without the PIN. */
class VaultIdentifiers internal constructor(val vaultId: ByteArray, val dekId: ByteArray)

/**
 * The cached derivation of one automatic-backup enrollment: its salt and the 32-byte Argon2id key. It is a
 * backup-decryption credential, so it lives only for one preparation and is closed afterwards.
 */
class AutoBackupDerivation(val salt: ByteArray, val key: SecretBytes, val kdf: AutoBackupKdf) {
    /** Wipes the key. Idempotent. */
    fun close() {
        key.wipe()
    }
}

/** Why an automatic-backup credential operation failed. None of the variants carries a key, a salt or a password. */
sealed interface AutoBackupError {
    /** This platform has no automatic-backup credential in this release. */
    data object Unsupported : AutoBackupError

    /** Enrollment needs a session opened with the PIN, never with biometrics. */
    data object PinRequired : AutoBackupError

    /** The lease is not the current unlocked session. */
    data object SessionRequired : AutoBackupError

    /** The PIN given for authorization is wrong. It counts toward the persistent backoff like an unlock attempt. */
    data object WrongPin : AutoBackupError

    /** PIN attempts are blocked until [retryAfter] has elapsed. */
    data class Throttled(val retryAfter: kotlin.time.Duration) : AutoBackupError

    /** The Firebase UID is not a plausible UID. */
    data object InvalidUid : AutoBackupError

    /** No automatic-backup credential has been enrolled. */
    data object NotEnrolled : AutoBackupError

    /**
     * The dedicated hardware key is missing, invalidated or unsupported. It is never replaced to open an existing record.
     */
    data object HardwareKeyUnavailable : AutoBackupError

    /** The stored record is malformed or fails authentication. */
    data object Corrupt : AutoBackupError

    /** The record belongs to another Firebase UID, vault generation, vault or data key. */
    data object IdentityMismatch : AutoBackupError

    /** The sealed record did not unseal to the bytes that were just written. Nothing was committed. */
    data object VerificationFailed : AutoBackupError

    /** A storage or crypto failure that is not one of the cases above. */
    data class Security(val error: SecurityError) : AutoBackupError
}

/**
 * The automatic-backup credential of the active vault generation. Enrollment and unsealing both need a current session
 * lease, and no call here ever creates a replacement hardware key to open an existing record.
 */
interface AutoBackupCredentials {
    /**
     * Derives a key for [password] with a fresh random salt, seals it under the dedicated key and commits the record
     * atomically, replacing any earlier enrollment. [password] is UTF-8 bytes and is wiped before this returns. Returns
     * the enrollment ID in hex. Authorization is either a session proven with the PIN, or [pin] checked here through the
     * same attempt and backoff coordinator as unlock (a biometric session passes the PIN this way). The caller owns [pin].
     */
    suspend fun enroll(
        lease: KeyLease,
        password: ByteArray,
        uid: String,
        kdf: AutoBackupKdf,
        pin: SecretBytes? = null,
    ): Outcome<String, AutoBackupError>

    /** Unseals the cached derivation for [uid] in the session of [lease]. The caller closes it when finished. */
    suspend fun unseal(lease: KeyLease, uid: String): Outcome<AutoBackupDerivation, AutoBackupError>

    /** Removes the sealed record, then the dedicated hardware key. Needs no session, and is idempotent. */
    suspend fun erase(): Outcome<Unit, AutoBackupError>
}

/** The platform state of the automatic-backup credential of one generation. */
internal interface AutoBackupStorage {
    /** Seals with the dedicated key. [PlatformEnvelopeProtector.prepare] may create that key, and only enrollment calls it. */
    val protector: PlatformEnvelopeProtector

    /** The sealed record. It is replaced atomically and never included in a backup. */
    val records: SecurityRecordStore

    suspend fun eraseRecord(): Outcome<Unit, SecurityError>

    suspend fun eraseKey(): Outcome<Unit, SecurityError>
}

/** The decoded automatic-backup record. [key] and [salt] are secret-bearing and wiped by their owner. */
internal class AutoBackupRecord(
    val generation: String,
    val uid: String,
    val vaultId: ByteArray,
    val dekId: ByteArray,
    val enrollmentId: ByteArray,
    val kdf: AutoBackupKdf,
    val salt: ByteArray,
    val key: ByteArray,
)

/**
 * The canonical binary encoding of the automatic-backup record, sealed by the dedicated protector before it is stored.
 *
 * ```
 * magic "DFAB" | record version 1 | purpose 1 (automatic backup = 2) | kdf 1 (Argon2id v1.3 = 1)
 * generation length 1 | generation (ASCII) | uid length 1 | uid (printable ASCII, 1 to 128 bytes)
 * vaultId 16 | dekId 16 | enrollmentId 16
 * memoryKiB u32 | passes 1 | lanes 1 | salt length 1 (16) | salt 16
 * key length 1 (32) | key 32
 * ```
 */
internal object AutoBackupRecordCodec {
    const val VERSION: Int = 1
    const val PURPOSE_AUTOMATIC_BACKUP: Int = 2
    private const val KDF_ARGON2ID13: Int = 1
    private const val ID_BYTES: Int = 16
    private const val KEY_BYTES: Int = 32
    private const val MAX_UID_BYTES: Int = 128
    private const val MAX_GENERATION_BYTES: Int = 64
    private val MAGIC: ByteArray = byteArrayOf(0x44, 0x46, 0x41, 0x42)

    fun isValidUid(uid: String): Boolean =
        uid.isNotEmpty() && uid.length <= MAX_UID_BYTES && uid.all { it.code in 0x21..0x7E }

    fun encode(record: AutoBackupRecord): ByteArray {
        val generation = record.generation.encodeToByteArray()
        val uid = record.uid.encodeToByteArray()
        require(generation.size in 1..MAX_GENERATION_BYTES && isValidUid(record.uid))
        require(
            record.vaultId.size == ID_BYTES && record.dekId.size == ID_BYTES && record.enrollmentId.size == ID_BYTES,
        )
        require(record.salt.size == KdfPolicy.SALT_BYTES && record.key.size == KEY_BYTES)
        val kdfFields = byteArrayOf(
            (record.kdf.memoryKiB ushr 24).toByte(),
            (record.kdf.memoryKiB ushr 16).toByte(),
            (record.kdf.memoryKiB ushr 8).toByte(),
            record.kdf.memoryKiB.toByte(),
            record.kdf.passes.toByte(),
            KdfPolicy.LANES.toByte(),
            KdfPolicy.SALT_BYTES.toByte(),
        )
        return MAGIC +
            byteArrayOf(VERSION.toByte(), PURPOSE_AUTOMATIC_BACKUP.toByte(), KDF_ARGON2ID13.toByte()) +
            byteArrayOf(generation.size.toByte()) + generation +
            byteArrayOf(uid.size.toByte()) + uid +
            record.vaultId + record.dekId + record.enrollmentId +
            kdfFields + record.salt +
            byteArrayOf(KEY_BYTES.toByte()) + record.key
    }

    /** Parses and validates every field. Any deviation from the canonical layout is [SecurityError.CorruptState]. */
    fun decode(bytes: ByteArray): Outcome<AutoBackupRecord, SecurityError> = try {
        decodeFields(bytes)
    } catch (truncated: IllegalArgumentException) {
        corrupt()
    }

    private fun decodeFields(bytes: ByteArray): Outcome<AutoBackupRecord, SecurityError> {
        val reader = Reader(bytes)
        if (!reader.take(MAGIC.size).contentEquals(MAGIC)) return corrupt()
        if (reader.byte() != VERSION) return Outcome.Failure(SecurityError.UnsupportedFormat)
        if (reader.byte() != PURPOSE_AUTOMATIC_BACKUP) return corrupt()
        if (reader.byte() != KDF_ARGON2ID13) return Outcome.Failure(SecurityError.UnsupportedFormat)
        val generationLength = reader.byte()
        if (generationLength !in 1..MAX_GENERATION_BYTES) return corrupt()
        val generation = reader.take(generationLength).decodeToString()
        val uidLength = reader.byte()
        if (uidLength !in 1..MAX_UID_BYTES) return corrupt()
        val uid = reader.take(uidLength).decodeToString()
        if (!isValidUid(uid)) return corrupt()
        val vaultId = reader.take(ID_BYTES)
        val dekId = reader.take(ID_BYTES)
        val enrollmentId = reader.take(ID_BYTES)
        val memoryKiB = reader.u32()
        val passes = reader.byte()
        val lanes = reader.byte()
        val kdf = AutoBackupKdf(memoryKiB, passes)
        if (!KdfPolicy.allows(
                KdfParams(memoryKiB, passes, lanes),
            )
        ) {
            return Outcome.Failure(SecurityError.UnsupportedFormat)
        }
        if (reader.byte() != KdfPolicy.SALT_BYTES) return corrupt()
        val salt = reader.take(KdfPolicy.SALT_BYTES)
        if (reader.byte() != KEY_BYTES) return corrupt()
        val key = reader.take(KEY_BYTES)
        if (!reader.finished()) return corrupt()
        return Outcome.Success(
            AutoBackupRecord(generation, uid, vaultId, dekId, enrollmentId, kdf, salt, key),
        )
    }

    private fun corrupt(): Outcome<AutoBackupRecord, SecurityError> = Outcome.Failure(SecurityError.CorruptState)

    /** A bounds-checked cursor. Reads past the end fail the whole decode instead of returning partial fields. */
    private class Reader(private val bytes: ByteArray) {
        private var offset = 0

        fun take(count: Int): ByteArray {
            if (count < 0 || offset + count > bytes.size) throw IllegalArgumentException("truncated record")
            val out = bytes.copyOfRange(offset, offset + count)
            offset += count
            return out
        }

        fun byte(): Int = take(1)[0].toInt() and 0xFF

        fun u32(): Int {
            val raw = take(4)
            return ((raw[0].toInt() and 0xFF) shl 24) or ((raw[1].toInt() and 0xFF) shl 16) or
                ((raw[2].toInt() and 0xFF) shl 8) or (raw[3].toInt() and 0xFF)
        }

        fun finished(): Boolean = offset == bytes.size
    }
}

/**
 * The credential operations over one generation's storage and its current session. The session [VaultSecurity] proves
 * the vault identity from the open lease; the storage holds only the sealed record and the dedicated key.
 */
internal class AutoBackupOperations(
    private val generation: VaultGeneration,
    private val storage: AutoBackupStorage,
    private val session: VaultSecurity,
    private val kdf: PinKdf,
    private val random: SecureRandom,
) : AutoBackupCredentials {

    override suspend fun enroll(
        lease: KeyLease,
        password: ByteArray,
        uid: String,
        kdf: AutoBackupKdf,
        pin: SecretBytes?,
    ): Outcome<String, AutoBackupError> {
        try {
            if (pin != null) {
                when (val checked = session.verifyCurrentPin(pin)) {
                    is Outcome.Failure -> return Outcome.Failure(checked.error.toAutoBackupError())
                    is Outcome.Success -> Unit
                }
            } else if (lease.proof != UnlockProof.Pin) {
                return Outcome.Failure(AutoBackupError.PinRequired)
            }
            if (!AutoBackupRecordCodec.isValidUid(uid)) return Outcome.Failure(AutoBackupError.InvalidUid)
            val params = KdfParams(kdf.memoryKiB, kdf.passes, KdfPolicy.LANES)
            if (!KdfPolicy.allows(
                    params,
                )
            ) {
                return Outcome.Failure(AutoBackupError.Security(SecurityError.UnsupportedFormat))
            }
            val identity = when (val identified = identityOf(lease)) {
                is Outcome.Failure -> return Outcome.Failure(identified.error)
                is Outcome.Success -> identified.data
            }
            when (val ready = Libsodium.ensureReady()) {
                is Outcome.Failure -> return Outcome.Failure(ready.error.toAutoBackupError())
                is Outcome.Success -> Unit
            }
            val salt = random.bytes(KdfPolicy.SALT_BYTES)
            val derived = when (val result = this.kdf.derive(password, salt, params)) {
                is Outcome.Failure -> return Outcome.Failure(result.error.toAutoBackupError())
                is Outcome.Success -> result.data
            }
            val key = try {
                derived.use { it.copyOf() }
            } finally {
                derived.wipe()
            }
            val enrollmentId = random.bytes(EnvelopeCodec.ID_BYTES)
            val plain = AutoBackupRecordCodec.encode(
                AutoBackupRecord(
                    generation = generation.id,
                    uid = uid,
                    vaultId = identity.vaultId,
                    dekId = identity.dekId,
                    enrollmentId = enrollmentId,
                    kdf = kdf,
                    salt = salt,
                    key = key,
                ),
            )
            key.fill(0)
            var opened: ByteArray? = null
            try {
                when (val prepared = storage.protector.prepare()) {
                    is Outcome.Failure -> return Outcome.Failure(prepared.error.toAutoBackupError())
                    is Outcome.Success -> Unit
                }
                val sealed = when (val result = storage.protector.seal(plain)) {
                    is Outcome.Failure -> return Outcome.Failure(result.error.toAutoBackupError())
                    is Outcome.Success -> result.data
                }
                // The round trip proves the sealed bytes open to exactly what was written, before anything is committed.
                opened = when (val result = storage.protector.unseal(sealed)) {
                    is Outcome.Failure -> return Outcome.Failure(result.error.toAutoBackupError())
                    is Outcome.Success -> result.data
                }
                if (!opened.contentEquals(plain)) return Outcome.Failure(AutoBackupError.VerificationFailed)
                when (val written = storage.records.replace(sealed)) {
                    is Outcome.Failure -> return Outcome.Failure(written.error.toAutoBackupError())
                    is Outcome.Success -> Unit
                }
                return Outcome.Success(
                    enrollmentId.joinToString("") {
                        (it.toInt() and 0xFF).toString(16).padStart(2, '0')
                    },
                )
            } finally {
                plain.fill(0)
                opened?.fill(0)
            }
        } finally {
            password.fill(0)
        }
    }

    override suspend fun unseal(lease: KeyLease, uid: String): Outcome<AutoBackupDerivation, AutoBackupError> {
        val identity = when (val identified = identityOf(lease)) {
            is Outcome.Failure -> return Outcome.Failure(identified.error)
            is Outcome.Success -> identified.data
        }
        val sealed = when (val read = storage.records.read()) {
            is Outcome.Failure -> return Outcome.Failure(read.error.toAutoBackupError())
            is Outcome.Success -> read.data ?: return Outcome.Failure(AutoBackupError.NotEnrolled)
        }
        if (sealed.size > EnvelopeCodec.MAX_SEALED_BYTES) return Outcome.Failure(AutoBackupError.Corrupt)
        val plain = when (val opened = storage.protector.unseal(sealed)) {
            is Outcome.Failure -> return Outcome.Failure(opened.error.toAutoBackupError())
            is Outcome.Success -> opened.data
        }
        val record = try {
            AutoBackupRecordCodec.decode(plain)
        } finally {
            plain.fill(0)
        }
        val decoded = when (record) {
            is Outcome.Failure -> return Outcome.Failure(record.error.toAutoBackupError())
            is Outcome.Success -> record.data
        }
        val matches = decoded.generation == generation.id &&
            decoded.uid == uid &&
            decoded.vaultId.contentEquals(identity.vaultId) &&
            decoded.dekId.contentEquals(identity.dekId)
        if (!matches) {
            decoded.key.fill(0)
            return Outcome.Failure(AutoBackupError.IdentityMismatch)
        }
        return Outcome.Success(AutoBackupDerivation(decoded.salt, SecretBytes.owned(decoded.key), decoded.kdf))
    }

    override suspend fun erase(): Outcome<Unit, AutoBackupError> {
        when (val record = storage.eraseRecord()) {
            is Outcome.Failure -> return Outcome.Failure(record.error.toAutoBackupError())
            is Outcome.Success -> Unit
        }
        return when (val key = storage.eraseKey()) {
            is Outcome.Failure -> Outcome.Failure(key.error.toAutoBackupError())
            is Outcome.Success -> Outcome.Success(Unit)
        }
    }

    private suspend fun identityOf(lease: KeyLease): Outcome<VaultIdentifiers, AutoBackupError> =
        when (val identified = session.vaultIdentity(lease)) {
            is Outcome.Failure -> Outcome.Failure(identified.error.toAutoBackupError())
            is Outcome.Success -> identified
        }
}

/** Maps a security failure to the credential's typed error. Missing or unsupported keys are never repaired here. */
internal fun SecurityError.toAutoBackupError(): AutoBackupError = when (this) {
    SecurityError.DeviceKeyUnavailable, SecurityError.UnsupportedHardware -> AutoBackupError.HardwareKeyUnavailable
    SecurityError.CorruptState -> AutoBackupError.Corrupt
    SecurityError.SessionSuperseded -> AutoBackupError.SessionRequired
    SecurityError.AuthenticationFailed -> AutoBackupError.WrongPin
    is SecurityError.Throttled -> AutoBackupError.Throttled(retryAfter)
    else -> AutoBackupError.Security(this)
}
