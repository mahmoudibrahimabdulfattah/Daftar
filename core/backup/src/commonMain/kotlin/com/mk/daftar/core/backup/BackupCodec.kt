package com.mk.daftar.core.backup

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.security.AutoBackupDerivation
import com.mk.daftar.core.security.PasswordCrypto
import com.mk.daftar.core.security.SecretBytes
import com.mk.daftar.core.security.SecurityError
import kotlin.time.Instant
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** A decrypted and validated backup. Its header-level facts are returned with the snapshot. */
class DecodedBackup(val snapshot: BackupSnapshot, val exportedAt: Instant, val appVersion: String)

/** Authenticates and decodes a complete file. [BackupCodec] is the production implementation. */
fun interface BackupDecryptor {
    /** Returns the decoded backup, or the reason it was refused. [password] is wiped before this returns. */
    suspend fun decrypt(file: ByteArray, password: ByteArray): Outcome<DecodedBackup, BackupError>

    /**
     * Opens a backup made while a recovery key existed, with that key instead of the forgotten password. A file without
     * a recovery slot, or a key that is not its own, fails with [BackupError.AuthenticationFailed].
     */
    suspend fun decryptWithRecoveryKey(file: ByteArray, recoveryKey: String): Outcome<DecodedBackup, BackupError> =
        Outcome.Failure(BackupError.AuthenticationFailed)
}

/** Encrypts one snapshot into the complete file. [BackupCodec] is the production implementation. */
interface BackupEncryptor {
    /**
     * Returns the complete file. [password] is the UTF-8 bytes of an accepted password, and the implementation wipes it
     * before returning.
     */
    suspend fun encode(
        snapshot: BackupSnapshot,
        password: ByteArray,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError>
}

/**
 * What the vault says about its recovery key when a container is written. A failed read is never treated as
 * absence: [Failed] stops the export, so recovery protection is never silently omitted.
 */
sealed interface RecoveryPublicKeyLookup {
    /** Confirmed: the vault has no recovery key, so the container is version one. */
    data object Absent : RecoveryPublicKeyLookup

    /** The vault's recovery public key: the container is version two, sealed to it. */
    class Present(val publicKey: ByteArray) : RecoveryPublicKeyLookup

    /** The lookup failed. Nothing is written, since writing version one would downgrade protection. */
    data object Failed : RecoveryPublicKeyLookup
}

/**
 * Where the password-derived key of one container comes from. A typed export derives it from the password for a fresh
 * salt; an automatic export reuses the cached derivation of its enrollment. Both feed the same writer.
 */
internal interface KeyMaterial {
    /** The salt the key is derived for. It is written in the header, so it is not secret. */
    val salt: ByteArray

    /** The Argon2id profile the key is derived with. It is written in the header. */
    val profile: BackupKdfProfile

    /** A fresh copy of the 32-byte key, which the writer wipes, or the reason it is unavailable. */
    suspend fun key(): Outcome<ByteArray, BackupError>

    /** Releases any input the material holds. Called exactly once, when the writer finishes. */
    fun release()
}

/**
 * Encrypts a snapshot into the `.dftar` bytes and back. A typed export draws a fresh salt and nonce for every export,
 * and derives the Argon2id key from the password for that salt only. The codec never writes a file and never keeps the
 * password, the key or the plaintext after it returns.
 */
class BackupCodec(
    private val crypto: PasswordCrypto,
    /**
     * Read at export time. [RecoveryPublicKeyLookup.Present] gives the version-two container; [RecoveryPublicKeyLookup.Failed]
     * stops the export.
     */
    private val recoveryLookup: suspend () -> RecoveryPublicKeyLookup = { RecoveryPublicKeyLookup.Absent },
) : BackupEncryptor,
    BackupDecryptor {

    override suspend fun decrypt(file: ByteArray, password: ByteArray): Outcome<DecodedBackup, BackupError> =
        decode(file, password)

    override suspend fun encode(
        snapshot: BackupSnapshot,
        password: ByteArray,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError> {
        try {
            val salt = random(BackupFormat.SALT_BYTES) ?: return Outcome.Failure(BackupError.ResourceUnavailable)
            val nonce = random(BackupFormat.NONCE_BYTES) ?: return Outcome.Failure(BackupError.ResourceUnavailable)
            val lookup = recoveryLookup()
            val standard = writeContainer(
                snapshot,
                PasswordKeyMaterial(salt, password.copyOf(), BackupKdfProfile.STANDARD),
                nonce,
                exportedAt,
                appVersion,
                lookup,
            )
            if (standard !is Outcome.Failure || standard.error != BackupError.InsufficientMemory) return standard
            // Standard could not allocate its memory: one LowMemory attempt with the same salt and nonce. The file
            // records the profile it was written with, so the reader derives with exactly that profile.
            return writeContainer(
                snapshot,
                PasswordKeyMaterial(salt, password.copyOf(), BackupKdfProfile.LOW_MEMORY),
                nonce,
                exportedAt,
                appVersion,
                lookup,
            )
        } finally {
            password.fill(0)
        }
    }

    /**
     * Encrypts with a cached derivation, for automatic backups. The salt and profile are the enrollment's, and the
     * payload nonce is fresh. The container is the same frozen format, so it opens with the password reader or the
     * recovery key.
     */
    internal suspend fun encodeWithDerivation(
        snapshot: BackupSnapshot,
        derivation: AutoBackupDerivation,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError> {
        if (derivation.salt.size != BackupFormat.SALT_BYTES ||
            !BackupFormat.isReadableProfile(derivation.kdf.memoryKiB.toLong(), derivation.kdf.passes.toLong()) ||
            derivation.key.isWiped
        ) {
            return Outcome.Failure(BackupError.ResourceUnavailable)
        }
        val nonce = random(BackupFormat.NONCE_BYTES) ?: return Outcome.Failure(BackupError.ResourceUnavailable)
        return writeContainer(
            snapshot,
            CachedKeyMaterial(derivation),
            nonce,
            exportedAt,
            appVersion,
            recoveryLookup(),
        )
    }

    /**
     * The one writer of both export paths: version one or version two by [lookup]. A failed lookup writes nothing. The
     * material is released when the write ends.
     */
    private suspend fun writeContainer(
        snapshot: BackupSnapshot,
        material: KeyMaterial,
        nonce: ByteArray,
        exportedAt: Instant,
        appVersion: String,
        lookup: RecoveryPublicKeyLookup,
    ): Outcome<ByteArray, BackupError> = try {
        when (lookup) {
            RecoveryPublicKeyLookup.Absent -> writeVersionOne(snapshot, material, nonce, exportedAt, appVersion)

            is RecoveryPublicKeyLookup.Present ->
                writeVersionTwo(snapshot, material, nonce, exportedAt, appVersion, lookup.publicKey)

            RecoveryPublicKeyLookup.Failed -> Outcome.Failure(BackupError.ResourceUnavailable)
        }
    } finally {
        material.release()
    }

    /** The version-one container: the payload is encrypted under the password-derived key. */
    private suspend fun writeVersionOne(
        snapshot: BackupSnapshot,
        material: KeyMaterial,
        nonce: ByteArray,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError> {
        val plaintext = when (val payload = payloadOf(snapshot, exportedAt, appVersion)) {
            is Outcome.Failure -> return Outcome.Failure(payload.error)
            is Outcome.Success -> payload.data
        }
        try {
            val key = when (val derived = material.key()) {
                is Outcome.Failure -> return Outcome.Failure(derived.error)
                is Outcome.Success -> derived.data
            }
            try {
                val header = BackupHeader(
                    salt = material.salt,
                    nonce = nonce,
                    ciphertextLength = plaintext.size + BackupFormat.TAG_BYTES,
                    memoryKiB = material.profile.memoryKiB,
                    passes = material.profile.passes,
                ).encode()
                val ciphertext = crypto.sealWithKey(key, nonce, header, plaintext)
                return Outcome.Success(header + ciphertext)
            } finally {
                key.fill(0)
            }
        } finally {
            plaintext.fill(0)
        }
    }

    /**
     * The version-two container: a random backup key encrypts the payload, and is wrapped under the password key and
     * sealed to the recovery public key. Each unwrap is proved before the file is returned.
     */
    private suspend fun writeVersionTwo(
        snapshot: BackupSnapshot,
        material: KeyMaterial,
        nonce: ByteArray,
        exportedAt: Instant,
        appVersion: String,
        publicKey: ByteArray,
    ): Outcome<ByteArray, BackupError> {
        val plaintext = when (val payload = payloadOf(snapshot, exportedAt, appVersion)) {
            is Outcome.Failure -> return Outcome.Failure(payload.error)
            is Outcome.Success -> payload.data
        }
        try {
            val backupKey = random(BackupFormat.KEY_BYTES) ?: return Outcome.Failure(BackupError.ResourceUnavailable)
            try {
                val wrapNonce =
                    random(BackupFormat.NONCE_BYTES) ?: return Outcome.Failure(BackupError.ResourceUnavailable)
                val passwordKey = when (val derived = material.key()) {
                    is Outcome.Failure -> return Outcome.Failure(derived.error)
                    is Outcome.Success -> derived.data
                }
                val prefix = BackupHeaderV2(
                    salt = material.salt,
                    nonce = nonce,
                    wrapNonce = wrapNonce,
                    wrappedKey = ByteArray(0),
                    recoverySealed = null,
                    ciphertextLength = 0,
                    memoryKiB = material.profile.memoryKiB,
                    passes = material.profile.passes,
                ).prefix()
                val wrapped = try {
                    crypto.sealWithKey(passwordKey, wrapNonce, prefix, backupKey)
                } finally {
                    passwordKey.fill(0)
                }
                val sealed = when (val result = crypto.sealToRecovery(backupKey, publicKey)) {
                    is Outcome.Failure -> return Outcome.Failure(BackupError.ResourceUnavailable)
                    is Outcome.Success -> result.data
                }
                if (sealed.size != BackupHeaderV2.SEALED_KEY_BYTES) {
                    return Outcome.Failure(BackupError.ResourceUnavailable)
                }
                val header = BackupHeaderV2(
                    salt = material.salt,
                    nonce = nonce,
                    wrapNonce = wrapNonce,
                    wrappedKey = wrapped,
                    recoverySealed = sealed,
                    ciphertextLength = plaintext.size + BackupFormat.TAG_BYTES,
                    memoryKiB = material.profile.memoryKiB,
                    passes = material.profile.passes,
                ).encode()
                val ciphertext = crypto.sealWithKey(backupKey, nonce, header, plaintext)
                return Outcome.Success(header + ciphertext)
            } finally {
                backupKey.fill(0)
            }
        } finally {
            plaintext.fill(0)
        }
    }

    /** The canonical JSON payload of [snapshot], with its limits checked before anything is encrypted. */
    private fun payloadOf(
        snapshot: BackupSnapshot,
        exportedAt: Instant,
        appVersion: String,
    ): Outcome<ByteArray, BackupError> {
        if (snapshot.recordCount > BackupFormat.MAX_RECORDS) return Outcome.Failure(BackupError.TooManyRecords)
        val json = BackupJson.encodeToString(PayloadDocument.serializer(), snapshot.toDocument(exportedAt, appVersion))
        val plaintext = json.encodeToByteArray()
        if (plaintext.size > BackupFormat.MAX_PLAINTEXT_BYTES) {
            plaintext.fill(0)
            return Outcome.Failure(BackupError.TooLarge)
        }
        return Outcome.Success(plaintext)
    }

    /** Key material from a password: each key call derives for the salt and returns a copy the writer wipes. */
    private inner class PasswordKeyMaterial(
        override val salt: ByteArray,
        private val password: ByteArray,
        override val profile: BackupKdfProfile,
    ) : KeyMaterial {
        override suspend fun key(): Outcome<ByteArray, BackupError> =
            when (val derived = deriveKey(password, salt, profile)) {
                is Outcome.Failure -> Outcome.Failure(derived.error)

                is Outcome.Success -> try {
                    Outcome.Success(derived.data.use { it.copyOf() })
                } finally {
                    derived.data.wipe()
                }
            }

        override fun release() {
            password.fill(0)
        }
    }

    /** Key material from a cached derivation. The enrollment keeps its key; only per-export copies are wiped. */
    private inner class CachedKeyMaterial(private val derivation: AutoBackupDerivation) : KeyMaterial {
        override val salt: ByteArray = derivation.salt
        override val profile: BackupKdfProfile = BackupKdfProfile(derivation.kdf.memoryKiB, derivation.kdf.passes)

        override suspend fun key(): Outcome<ByteArray, BackupError> = if (derivation.key.isWiped) {
            Outcome.Failure(BackupError.ResourceUnavailable)
        } else {
            Outcome.Success(derivation.key.use { it.copyOf() })
        }

        override fun release() = Unit
    }

    override suspend fun decryptWithRecoveryKey(
        file: ByteArray,
        recoveryKey: String,
    ): Outcome<DecodedBackup, BackupError> {
        if (containerVersionOf(file) != BackupHeaderV2.VERSION) {
            return Outcome.Failure(
                if (containerVersionOf(file) == null) BackupError.NotABackup else BackupError.AuthenticationFailed,
            )
        }
        val header = when (val parsed = BackupHeaderV2.decode(file)) {
            is Outcome.Failure -> return Outcome.Failure(parsed.error)
            is Outcome.Success -> parsed.data
        }
        val sealed = header.recoverySealed ?: return Outcome.Failure(BackupError.AuthenticationFailed)
        val backupKey = when (val opened = crypto.openWithRecovery(sealed, recoveryKey)) {
            is Outcome.Failure -> return Outcome.Failure(BackupError.AuthenticationFailed)
            is Outcome.Success -> opened.data
        }
        return openPayloadV2(file, header, backupKey)
    }

    /** Decrypts a version-two payload with its unwrapped [backupKey], which is wiped here. */
    private fun openPayloadV2(
        file: ByteArray,
        header: BackupHeaderV2,
        backupKey: ByteArray,
    ): Outcome<DecodedBackup, BackupError> {
        try {
            if (backupKey.size != BackupFormat.KEY_BYTES) return Outcome.Failure(BackupError.AuthenticationFailed)
            val associatedData = file.copyOfRange(0, BackupHeaderV2.HEADER_BYTES)
            val ciphertext = file.copyOfRange(BackupHeaderV2.HEADER_BYTES, file.size)
            val plaintext = crypto.openWithKey(backupKey, header.nonce, associatedData, ciphertext)
                ?: return Outcome.Failure(BackupError.AuthenticationFailed)
            try {
                return parse(plaintext)
            } finally {
                plaintext.fill(0)
            }
        } finally {
            backupKey.fill(0)
        }
    }

    /** A version-two file opened with its password: the password key unwraps the backup key. */
    private suspend fun decodeV2(file: ByteArray, password: ByteArray): Outcome<DecodedBackup, BackupError> {
        val header = when (val parsed = BackupHeaderV2.decode(file)) {
            is Outcome.Failure -> return Outcome.Failure(parsed.error)
            is Outcome.Success -> parsed.data
        }
        val passwordKey = when (val derived = deriveKey(password, header.salt, header.profile)) {
            is Outcome.Failure -> return Outcome.Failure(derived.error)
            is Outcome.Success -> derived.data
        }
        val backupKey = try {
            crypto.open(
                passwordKey,
                header.wrapNonce,
                file.copyOfRange(0, BackupHeaderV2.PREFIX_BYTES),
                header.wrappedKey,
            )
                ?: return Outcome.Failure(BackupError.AuthenticationFailed)
        } finally {
            passwordKey.wipe()
        }
        return openPayloadV2(file, header, backupKey)
    }

    /**
     * Encodes a password-only file with the given salt and nonce at [profile]. Production always draws them fresh through
     * [encode]. This entry point exists so the format tests can pin known-answer vectors, and it rejects any salt or nonce
     * of the wrong length.
     */
    internal suspend fun encodeWith(
        snapshot: BackupSnapshot,
        password: ByteArray,
        exportedAt: Instant,
        appVersion: String,
        salt: ByteArray,
        nonce: ByteArray,
        profile: BackupKdfProfile = BackupKdfProfile.STANDARD,
    ): Outcome<ByteArray, BackupError> {
        try {
            require(salt.size == BackupFormat.SALT_BYTES && nonce.size == BackupFormat.NONCE_BYTES)
            return writeContainer(
                snapshot,
                PasswordKeyMaterial(salt, password.copyOf(), profile),
                nonce,
                exportedAt,
                appVersion,
                RecoveryPublicKeyLookup.Absent,
            )
        } finally {
            password.fill(0)
        }
    }

    /**
     * Authenticates and decodes a whole file. The header is validated before the KDF runs. A wrong password and a
     * modified header or ciphertext both return [BackupError.AuthenticationFailed].
     */
    suspend fun decode(file: ByteArray, password: ByteArray): Outcome<DecodedBackup, BackupError> {
        try {
            if (containerVersionOf(file) == BackupHeaderV2.VERSION) return decodeV2(file, password)
            val header = when (val parsed = BackupHeader.decode(file)) {
                is Outcome.Failure -> return Outcome.Failure(parsed.error)
                is Outcome.Success -> parsed.data
            }
            val key = when (val derived = deriveKey(password, header.salt, header.profile)) {
                is Outcome.Failure -> return Outcome.Failure(derived.error)
                is Outcome.Success -> derived.data
            }
            try {
                val associatedData = file.copyOfRange(0, BackupFormat.HEADER_BYTES)
                val ciphertext = file.copyOfRange(BackupFormat.HEADER_BYTES, file.size)
                val plaintext = crypto.open(key, header.nonce, associatedData, ciphertext)
                    ?: return Outcome.Failure(BackupError.AuthenticationFailed)
                try {
                    return parse(plaintext)
                } finally {
                    plaintext.fill(0)
                }
            } finally {
                key.wipe()
            }
        } finally {
            password.fill(0)
        }
    }

    /**
     * Routes by the payload's own schema version before any record is read. A newer version is refused as unsupported;
     * versions one to seven each have their own exact shape, and only the canonical encoding of that shape is accepted.
     */
    private fun parse(plaintext: ByteArray): Outcome<DecodedBackup, BackupError> {
        val text = plaintext.decodeToString()
        val version = schemaVersionOf(text) ?: return Outcome.Failure(BackupError.CorruptPayload)
        return when {
            version > BackupFormat.PAYLOAD_SCHEMA_VERSION -> Outcome.Failure(BackupError.UnsupportedFormat)
            version == 1 -> parseVersionOne(text)
            version == 2 -> parseVersionTwo(text)
            version == 3 -> parseVersionThree(text)
            version == 4 -> parseVersionFour(text)
            version == 5 -> parseVersionFive(text)
            version == 6 -> parseVersionSix(text)
            version == BackupFormat.PAYLOAD_SCHEMA_VERSION -> parseCurrent(text)
            else -> Outcome.Failure(BackupError.CorruptPayload)
        }
    }

    private fun parseVersionSix(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocumentV6.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (BackupJson.encodeToString(PayloadDocumentV6.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document.toCurrent())
    }

    private fun parseCurrent(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocument.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        // Only the one canonical encoding is accepted: re-encoding must reproduce the authenticated bytes exactly.
        if (BackupJson.encodeToString(PayloadDocument.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document)
    }

    private fun parseVersionOne(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocumentV1.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (BackupJson.encodeToString(PayloadDocumentV1.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document.toV2().toV3().toV4().toV5().toV6().toCurrent())
    }

    private fun parseVersionTwo(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocumentV2.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (BackupJson.encodeToString(PayloadDocumentV2.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document.toV3().toV4().toV5().toV6().toCurrent())
    }

    private fun parseVersionThree(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocumentV3.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (BackupJson.encodeToString(PayloadDocumentV3.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document.toV4().toV5().toV6().toCurrent())
    }

    private fun parseVersionFour(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocumentV4.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (BackupJson.encodeToString(PayloadDocumentV4.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document.toV5().toV6().toCurrent())
    }

    private fun parseVersionFive(text: String): Outcome<DecodedBackup, BackupError> {
        val document = try {
            BackupJson.decodeFromString(PayloadDocumentV5.serializer(), text)
        } catch (failure: SerializationException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (BackupJson.encodeToString(PayloadDocumentV5.serializer(), document) != text) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        return finish(document.toV6().toCurrent())
    }

    /** The shared tail: the export time, the model values, the record limit and the cross-record rules. */
    private fun finish(document: PayloadDocument): Outcome<DecodedBackup, BackupError> {
        val exportedAt = try {
            Instant.parse(document.exportedAt)
        } catch (failure: IllegalArgumentException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        val snapshot = try {
            document.toSnapshot()
        } catch (failure: CorruptPayloadException) {
            return Outcome.Failure(BackupError.CorruptPayload)
        }
        if (snapshot.recordCount > BackupFormat.MAX_RECORDS) return Outcome.Failure(BackupError.TooManyRecords)
        if (!snapshot.isConsistent()) return Outcome.Failure(BackupError.CorruptPayload)
        return Outcome.Success(DecodedBackup(snapshot, exportedAt, document.appVersion))
    }

    /** The payload's declared schema version, or null when the text is not a JSON object carrying one. */
    private fun schemaVersionOf(text: String): Int? = try {
        BackupJson.parseToJsonElement(text).jsonObject["schemaVersion"]?.jsonPrimitive?.intOrNull
    } catch (failure: SerializationException) {
        null
    } catch (failure: IllegalArgumentException) {
        null
    }

    private suspend fun random(size: Int): ByteArray? = when (val result = crypto.randomBytes(size)) {
        is Outcome.Failure -> null
        is Outcome.Success -> result.data
    }

    /** Argon2id v1.3 of [password] at [profile]. Parameters are validated by the security layer before allocation. */
    private suspend fun deriveKey(
        password: ByteArray,
        salt: ByteArray,
        profile: BackupKdfProfile,
    ): Outcome<SecretBytes, BackupError> =
        when (val derived = crypto.deriveKey(password, salt, profile.memoryKiB, profile.passes)) {
            is Outcome.Failure -> Outcome.Failure(
                if (derived.error == SecurityError.InsufficientMemory) {
                    BackupError.InsufficientMemory
                } else {
                    BackupError.ResourceUnavailable
                },
            )

            is Outcome.Success -> Outcome.Success(derived.data)
        }
}

/** The one JSON configuration of the format: no pretty printing, no unknown keys, and explicit nulls. */
internal val BackupJson: Json = Json {
    encodeDefaults = true
    explicitNulls = true
    ignoreUnknownKeys = false
    prettyPrint = false
}
