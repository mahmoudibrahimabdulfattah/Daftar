package com.mk.daftar.core.security

import com.mk.daftar.core.common.Outcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** The sealed automatic-backup credential: enrollment, unsealing under a session, identity checks and erasure. */
class AutoBackupCredentialTest {
    private val password = "correct horse battery"
    private val kdf = AutoBackupKdf(KdfPolicy.MEMORY_KIB, KdfPolicy.MIN_PASSES)

    private class FakeAutoBackupStorage(override val protector: FakeProtector) : AutoBackupStorage {
        override val records = FakeRecordStore()

        override suspend fun eraseRecord(): Outcome<Unit, SecurityError> {
            records.record = null
            return Outcome.Success(Unit)
        }

        override suspend fun eraseKey(): Outcome<Unit, SecurityError> {
            protector.keyPresent = false
            return Outcome.Success(Unit)
        }
    }

    private class Fixture(val harness: VaultHarness = VaultHarness()) {
        val vault = harness.vault()

        /** The dedicated automatic-backup key is its own protector, as on Android, never the PIN envelope's. */
        val autoProtector = FakeProtector()
        val storage = FakeAutoBackupStorage(autoProtector)

        fun operations(generation: VaultGeneration = VaultGeneration.LEGACY) = AutoBackupOperations(
            generation = generation,
            storage = storage,
            session = vault,
            kdf = harness.kdf,
            random = LibsodiumSecureRandom(),
        )
    }

    private fun bytesOf(text: String): ByteArray = text.encodeToByteArray()

    private fun ByteArray.isWiped(): Boolean = all { it == 0.toByte() }

    private suspend fun Fixture.enrolled(uid: String = UID): KeyLease {
        val lease = vault.create(pin("123456")).requireSuccess()
        operations().enroll(lease, bytesOf(password), uid, kdf).requireSuccess()
        return lease
    }

    @Test
    fun enrollThenUnsealReturnsTheKeyDerivedFromThePassword() = runTest {
        val fixture = Fixture()
        val lease = fixture.vault.create(pin("123456")).requireSuccess()
        val input = bytesOf(password)
        val enrollmentId = fixture.operations().enroll(lease, input, UID, kdf).requireSuccess()

        assertEquals(32, enrollmentId.length)
        assertTrue(input.isWiped(), "the password bytes are wiped once enrollment returns")
        val derivation = fixture.operations().unseal(lease, UID).requireSuccess()
        assertEquals(kdf, derivation.kdf)
        assertEquals(KdfPolicy.SALT_BYTES, derivation.salt.size)
        val expected = fixture.harness.kdf
            .derive(bytesOf(password), derivation.salt, KdfParams(kdf.memoryKiB, kdf.passes, KdfPolicy.LANES))
            .requireSuccess()
        assertTrue(expected.use { it.copyOf() }.contentEquals(derivation.key.use { it.copyOf() }))
        derivation.close()
        assertTrue(derivation.key.isWiped)
    }

    @Test
    fun enrollmentNeedsAPinProvenSession() = runTest {
        val fixture = Fixture()
        fixture.vault.create(pin("123456")).requireSuccess()
        val biometric = KeyLease(SecretBytes.owned(ByteArray(32) { 1 }), generation = 1L, proof = UnlockProof.Biometric)
        val input = bytesOf(password)
        assertEquals(
            AutoBackupError.PinRequired,
            fixture.operations().enroll(biometric, input, UID, kdf).requireFailure(),
        )
        assertTrue(input.isWiped())
        assertEquals(null, fixture.storage.records.record)
    }

    @Test
    fun aMalformedUidIsRefusedBeforeAnyKeyIsDerived() = runTest {
        val fixture = Fixture()
        val lease = fixture.vault.create(pin("123456")).requireSuccess()
        val derivations = fixture.harness.kdf.derivations
        assertEquals(
            AutoBackupError.InvalidUid,
            fixture.operations().enroll(lease, bytesOf(password), "uid with spaces", kdf).requireFailure(),
        )
        assertEquals(derivations, fixture.harness.kdf.derivations)
    }

    @Test
    fun aDifferentFirebaseUidIsRefused() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        assertEquals(
            AutoBackupError.IdentityMismatch,
            fixture.operations().unseal(lease, "another-uid").requireFailure(),
        )
    }

    @Test
    fun aDifferentVaultGenerationIsRefused() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        val otherGeneration = VaultGeneration.fresh(ByteArray(VaultGeneration.RANDOM_BYTES) { 2 })
        assertEquals(
            AutoBackupError.IdentityMismatch,
            fixture.operations(otherGeneration).unseal(lease, UID).requireFailure(),
        )
    }

    @Test
    fun aRecordFromAnotherVaultIsRefused() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        // A record whose vault identifier differs, sealed with the same device key, so only the identity check can refuse it.
        val plain = fixture.autoProtector.unseal(fixture.storage.records.record!!).requireSuccess()
        val record = AutoBackupRecordCodec.decode(plain).requireSuccess()
        val foreign = AutoBackupRecord(
            generation = record.generation,
            uid = record.uid,
            vaultId = ByteArray(EnvelopeCodec.ID_BYTES) { 9 },
            dekId = record.dekId,
            enrollmentId = record.enrollmentId,
            kdf = record.kdf,
            salt = record.salt,
            key = record.key,
        )
        fixture.storage.records.record = fixture.autoProtector.sealRaw(AutoBackupRecordCodec.encode(foreign))
        assertEquals(
            AutoBackupError.IdentityMismatch,
            fixture.operations().unseal(lease, UID).requireFailure(),
        )
    }

    @Test
    fun aCorruptedRecordIsRefused() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        val sealed = fixture.storage.records.record!!
        sealed[sealed.size - 1] = (sealed[sealed.size - 1].toInt() xor 1).toByte()
        fixture.storage.records.record = sealed
        assertEquals(AutoBackupError.Corrupt, fixture.operations().unseal(lease, UID).requireFailure())
    }

    @Test
    fun aMissingHardwareKeyIsReportedAndNeverRecreated() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        fixture.autoProtector.keyPresent = false
        val prepares = fixture.autoProtector.prepareCalls

        assertEquals(
            AutoBackupError.HardwareKeyUnavailable,
            fixture.operations().unseal(lease, UID).requireFailure(),
        )
        assertFalse(fixture.autoProtector.keyPresent)
        assertEquals(prepares, fixture.autoProtector.prepareCalls)
    }

    @Test
    fun aLeaseFromAClosedSessionCannotUnseal() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        fixture.vault.lock()
        assertEquals(AutoBackupError.SessionRequired, fixture.operations().unseal(lease, UID).requireFailure())
    }

    @Test
    fun unsealWithoutAnEnrollmentReportsNotEnrolled() = runTest {
        val fixture = Fixture()
        val lease = fixture.vault.create(pin("123456")).requireSuccess()
        assertEquals(AutoBackupError.NotEnrolled, fixture.operations().unseal(lease, UID).requireFailure())
    }

    @Test
    fun eraseRemovesTheRecordAndTheKeyAndIsIdempotent() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        fixture.operations().erase().requireSuccess()
        assertEquals(null, fixture.storage.records.record)
        assertFalse(fixture.autoProtector.keyPresent)
        assertEquals(AutoBackupError.NotEnrolled, fixture.operations().unseal(lease, UID).requireFailure())
        fixture.operations().erase().requireSuccess()
    }

    @Test
    fun aNewEnrollmentReplacesTheEarlierOne() = runTest {
        val fixture = Fixture()
        val lease = fixture.enrolled()
        val first = fixture.operations().unseal(lease, UID).requireSuccess()
        val firstSalt = first.salt.copyOf()
        val firstKey = first.key.use { it.copyOf() }
        first.close()

        fixture.operations().enroll(lease, bytesOf("another long password"), UID, kdf).requireSuccess()
        val second = fixture.operations().unseal(lease, UID).requireSuccess()
        assertFalse(firstSalt.contentEquals(second.salt), "a re-enrollment draws a fresh salt")
        assertFalse(firstKey.contentEquals(second.key.use { it.copyOf() }))
        second.close()
    }

    @Test
    fun theRecordRoundTripsAndRejectsDamage() {
        val record = AutoBackupRecord(
            generation = VaultGeneration.LEGACY.id,
            uid = UID,
            vaultId = ByteArray(16) { 1 },
            dekId = ByteArray(16) { 2 },
            enrollmentId = ByteArray(16) { 3 },
            kdf = kdf,
            salt = ByteArray(16) { 4 },
            key = ByteArray(32) { 5 },
        )
        val encoded = AutoBackupRecordCodec.encode(record)
        val decoded = AutoBackupRecordCodec.decode(encoded).requireSuccess()
        assertEquals(record.uid, decoded.uid)
        assertEquals(record.kdf, decoded.kdf)
        assertTrue(record.key.contentEquals(decoded.key))

        assertEquals(
            SecurityError.CorruptState,
            AutoBackupRecordCodec.decode(encoded.copyOf(encoded.size - 1)).requireFailure(),
        )
        val badMagic = encoded.copyOf().also { it[0] = 0 }
        assertEquals(SecurityError.CorruptState, AutoBackupRecordCodec.decode(badMagic).requireFailure())
        assertIs<Outcome.Failure<SecurityError>>(AutoBackupRecordCodec.decode(encoded + byteArrayOf(0)))
    }

    private companion object {
        const val UID = "firebase-uid-1"
    }
}
