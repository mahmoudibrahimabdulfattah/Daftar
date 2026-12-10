package com.mk.daftar.core.backup

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.security.createPasswordCrypto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Version-seven payloads: the net-worth history round-trips (an hour and a day point may share an instant), a
 * version-six payload restores with an empty history, and a duplicate bucket, a negative total, an unknown kind or a
 * sub-millisecond time is rejected whole. Invalid cases are sealed by hand, so each is an authentic file.
 */
class BackupNetWorthTest {

    private val crypto = createPasswordCrypto()
    private val codec = BackupCodec(crypto)
    private val password = "correct horse battery"
    private val salt = ByteArray(16) { (it + 1).toByte() }
    private val nonce = ByteArray(24) { (it + 3).toByte() }

    private fun canonicalText(snapshot: BackupSnapshot): String = BackupJson.encodeToString(
        PayloadDocument.serializer(),
        snapshot.toDocument(BackupFixtures.exportedAt, "1.0"),
    )

    private suspend fun decodeText(text: String): Outcome<DecodedBackup, BackupError> {
        val key = assertIs<Outcome.Success<com.mk.daftar.core.security.SecretBytes>>(
            crypto.deriveKey(password.encodeToByteArray(), salt, BackupFormat.MEMORY_KIB, BackupFormat.PASSES),
        ).data
        val plaintext = text.encodeToByteArray()
        val header = BackupHeader(salt, nonce, plaintext.size + BackupFormat.TAG_BYTES).encode()
        return codec.decode(header + crypto.seal(key, nonce, header, plaintext), password.encodeToByteArray())
    }

    @Test
    fun thePointsRoundTripAndAreNotRecords() = runTest {
        val snapshot = BackupFixtures.snapshot()
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(decodeText(canonicalText(snapshot))).data
        assertEquals(snapshot.netWorthPoints, decoded.snapshot.netWorthPoints)
        assertEquals(3, decoded.snapshot.netWorthPoints.size)
        assertEquals(snapshot.canonicalForm(), decoded.snapshot.canonicalForm())
        assertEquals(snapshot.copy(netWorthPoints = emptyList()).recordCount, snapshot.recordCount)
    }

    @Test
    fun aVersionSixPayloadRestoresWithNoHistory() = runTest {
        val document = BackupFixtures.snapshot().toDocument(BackupFixtures.exportedAt, "1.0")
        val v6 = PayloadDocumentV6(
            schemaVersion = 6,
            exportedAt = document.exportedAt,
            appVersion = document.appVersion,
            preferences = document.preferences,
            goldHoldings = document.goldHoldings,
            banks = document.banks,
            bankAccounts = document.bankAccounts,
            cashBalances = document.cashBalances,
            zakatPayments = document.zakatPayments,
            personalNotes = document.personalNotes,
            remoteQuotes = document.remoteQuotes,
            manualQuotes = document.manualQuotes,
            zakatTrackingStartYear = document.zakatTrackingStartYear,
            zakatYears = document.zakatYears,
            investmentAccounts = document.investmentAccounts,
            thndrGoldTrades = document.thndrGoldTrades,
        )
        val text = BackupJson.encodeToString(PayloadDocumentV6.serializer(), v6)
        assertTrue("netWorthPoints" !in text)
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(decodeText(text)).data
        assertTrue(decoded.snapshot.netWorthPoints.isEmpty())
        assertEquals(BackupFixtures.snapshot().copy(netWorthPoints = emptyList()), decoded.snapshot)
    }

    @Test
    fun aDuplicateBucketIsRejected() = runTest {
        val text = canonicalText(BackupFixtures.snapshot())
            .replace("\"bucketStart\":\"2026-10-11T22:00:00Z\"", "\"bucketStart\":\"2026-10-11T21:00:00Z\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }

    @Test
    fun aNegativeTotalIsRejected() = runTest {
        val text = canonicalText(BackupFixtures.snapshot()).replace("\"total\":\"0\"", "\"total\":\"-1\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }

    @Test
    fun anUnknownKindIsRejected() = runTest {
        val text = canonicalText(BackupFixtures.snapshot()).replace("\"kind\":\"DAY\"", "\"kind\":\"WEEK\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }

    @Test
    fun aTimeBelowAMillisecondIsRejected() = runTest {
        val text = canonicalText(BackupFixtures.snapshot())
            .replace("\"recordedAt\":\"2026-10-11T21:30:00Z\"", "\"recordedAt\":\"2026-10-11T21:30:00.0000001Z\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }
}
