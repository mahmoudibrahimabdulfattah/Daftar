package com.mk.daftar.core.backup

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.security.AutoBackupDerivation
import com.mk.daftar.core.security.AutoBackupKdf
import com.mk.daftar.core.security.PasswordCrypto
import com.mk.daftar.core.security.RecoveryKeyFormat
import com.mk.daftar.core.security.createPasswordCrypto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Automatic exports: the cached enrollment derivation writes the frozen container, the salt is reused while every nonce
 * is fresh, and a failed recovery lookup writes nothing for either export path.
 */
class AutomaticBackupEncoderTest {
    private val crypto: PasswordCrypto = createPasswordCrypto()
    private val password = "correct horse battery"
    private val recoveryKey = RecoveryKeyFormat.format(ByteArray(RecoveryKeyFormat.SECRET_BYTES) { (it * 5).toByte() })
    private val otherKey = RecoveryKeyFormat.format(ByteArray(RecoveryKeyFormat.SECRET_BYTES) { 7 })

    /** A derivation as an enrollment would hold it: the password key for [salt] under the fixed v1.3 parameters. */
    private suspend fun derivation(
        salt: ByteArray = ByteArray(BackupFormat.SALT_BYTES) { (it + 1).toByte() },
    ): AutoBackupDerivation {
        val key = assertIs<Outcome.Success<com.mk.daftar.core.security.SecretBytes>>(
            crypto.deriveKey(password.encodeToByteArray(), salt, BackupFormat.MEMORY_KIB, BackupFormat.PASSES),
        ).data
        return AutoBackupDerivation(salt, key, AutoBackupKdf(BackupFormat.MEMORY_KIB, BackupFormat.PASSES))
    }

    private suspend fun recoveryCodec(): BackupCodec {
        val publicKey = crypto.recoveryPublicKeyOf(recoveryKey)
        return BackupCodec(crypto) {
            publicKey?.let { RecoveryPublicKeyLookup.Present(it) }
                ?: RecoveryPublicKeyLookup.Absent
        }
    }

    private suspend fun automatic(codec: BackupCodec, derivation: AutoBackupDerivation): ByteArray =
        assertIs<Outcome.Success<ByteArray>>(
            CodecAutomaticBackupEncoder(codec).encode(
                BackupFixtures.snapshot(),
                derivation,
                BackupFixtures.exportedAt,
                "1.0",
            ),
        ).data

    private fun ByteArray.slice(range: IntRange): ByteArray = copyOfRange(range.first, range.last + 1)

    @Test
    fun withoutARecoveryKeyTheAutomaticFileIsVersionOneAndOpensWithItsPassword() = runTest {
        val file = automatic(BackupCodec(crypto), derivation())
        assertEquals(1, containerVersionOf(file))
        val decoded = BackupCodec(crypto).decrypt(file, password.encodeToByteArray())
        assertEquals(BackupFixtures.snapshot(), assertIs<Outcome.Success<DecodedBackup>>(decoded).data.snapshot)
    }

    @Test
    fun withARecoveryKeyTheAutomaticFileIsVersionTwoAndOpensWithPasswordOrRecoveryKey() = runTest {
        val file = automatic(recoveryCodec(), derivation())
        assertEquals(2, containerVersionOf(file))
        val byPassword = BackupCodec(crypto).decrypt(file, password.encodeToByteArray())
        assertEquals(BackupFixtures.snapshot(), assertIs<Outcome.Success<DecodedBackup>>(byPassword).data.snapshot)
        val byKey = BackupCodec(crypto).decryptWithRecoveryKey(file, recoveryKey)
        assertEquals(BackupFixtures.snapshot(), assertIs<Outcome.Success<DecodedBackup>>(byKey).data.snapshot)
        assertIs<Outcome.Failure<BackupError>>(BackupCodec(crypto).decryptWithRecoveryKey(file, otherKey))
    }

    @Test
    fun exportsOfOneEnrollmentShareTheSaltButNeverAPayloadNonce() = runTest {
        val shared = derivation()
        val codec = recoveryCodec()
        val first = automatic(codec, shared)
        val second = automatic(codec, shared)

        assertTrue(first.slice(23..38).contentEquals(second.slice(23..38)), "the enrollment salt is reused")
        assertFalse(first.slice(40..63).contentEquals(second.slice(40..63)), "each payload nonce is fresh")
        assertFalse(first.slice(64..87).contentEquals(second.slice(64..87)), "each wrap nonce is fresh")
        assertFalse(first.slice(88..135).contentEquals(second.slice(88..135)), "each backup key is fresh")
        assertFalse(first.slice(137..216).contentEquals(second.slice(137..216)), "each sealed backup key is fresh")
    }

    @Test
    fun versionOneExportsOfOneEnrollmentDifferInNonceOnly() = runTest {
        val shared = derivation()
        val first = automatic(BackupCodec(crypto), shared)
        val second = automatic(BackupCodec(crypto), shared)
        assertTrue(first.slice(23..38).contentEquals(second.slice(23..38)))
        assertFalse(first.slice(40..63).contentEquals(second.slice(40..63)))
        assertFalse(first.contentEquals(second))
    }

    @Test
    fun manualExportsStillDrawAFreshSalt() = runTest {
        val codec = BackupCodec(crypto)
        val first = assertIs<Outcome.Success<ByteArray>>(
            codec.encode(BackupFixtures.snapshot(), password.encodeToByteArray(), BackupFixtures.exportedAt, "1.0"),
        ).data
        val second = assertIs<Outcome.Success<ByteArray>>(
            codec.encode(BackupFixtures.snapshot(), password.encodeToByteArray(), BackupFixtures.exportedAt, "1.0"),
        ).data
        assertFalse(first.slice(23..38).contentEquals(second.slice(23..38)), "a manual export never reuses a salt")
    }

    @Test
    fun aWrongPasswordAndAnyTamperedByteFail() = runTest {
        val file = automatic(BackupCodec(crypto), derivation())
        assertEquals(
            BackupError.AuthenticationFailed,
            assertIs<Outcome.Failure<BackupError>>(
                BackupCodec(crypto).decrypt(file, "wrong password here".encodeToByteArray()),
            ).error,
        )
        val tamperedHeader = file.copyOf().also { it[30] = (it[30].toInt() xor 1).toByte() }
        assertIs<Outcome.Failure<BackupError>>(
            BackupCodec(crypto).decrypt(tamperedHeader, password.encodeToByteArray()),
        )
        val tamperedPayload = file.copyOf().also { it[it.size - 1] = (it[it.size - 1].toInt() xor 1).toByte() }
        assertIs<Outcome.Failure<BackupError>>(
            BackupCodec(crypto).decrypt(tamperedPayload, password.encodeToByteArray()),
        )
    }

    @Test
    fun aFailedRecoveryLookupStopsBothExportPaths() = runTest {
        val failing = BackupCodec(crypto) { RecoveryPublicKeyLookup.Failed }
        assertEquals(
            BackupError.ResourceUnavailable,
            assertIs<Outcome.Failure<BackupError>>(
                failing.encode(
                    BackupFixtures.snapshot(),
                    password.encodeToByteArray(),
                    BackupFixtures.exportedAt,
                    "1.0",
                ),
            ).error,
        )
        assertEquals(
            BackupError.ResourceUnavailable,
            assertIs<Outcome.Failure<BackupError>>(
                CodecAutomaticBackupEncoder(
                    failing,
                ).encode(BackupFixtures.snapshot(), derivation(), BackupFixtures.exportedAt, "1.0"),
            ).error,
        )
    }

    @Test
    fun aDerivationWithOtherParametersOrAWipedKeyIsRefused() = runTest {
        val wrongParameters = AutoBackupDerivation(
            ByteArray(BackupFormat.SALT_BYTES),
            derivation().key,
            AutoBackupKdf(BackupFormat.MEMORY_KIB, BackupFormat.PASSES + 1),
        )
        assertEquals(
            BackupError.ResourceUnavailable,
            assertIs<Outcome.Failure<BackupError>>(
                CodecAutomaticBackupEncoder(
                    BackupCodec(crypto),
                ).encode(BackupFixtures.snapshot(), wrongParameters, BackupFixtures.exportedAt, "1.0"),
            ).error,
        )
        val closed = derivation()
        closed.close()
        assertEquals(
            BackupError.ResourceUnavailable,
            assertIs<Outcome.Failure<BackupError>>(
                CodecAutomaticBackupEncoder(
                    BackupCodec(crypto),
                ).encode(BackupFixtures.snapshot(), closed, BackupFixtures.exportedAt, "1.0"),
            ).error,
        )
    }
}
