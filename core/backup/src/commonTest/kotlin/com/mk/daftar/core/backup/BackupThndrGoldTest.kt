package com.mk.daftar.core.backup

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.security.createPasswordCrypto
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/**
 * Version-six payloads: the Thndr gold ledger round-trips with its exact fee, total and comparison buy, a version-four
 * payload restores with no trades, a version-five payload restores with no comparison buys, and an oversold ledger, a tampered fee or a duplicate ID is rejected whole. The invalid
 * cases are sealed by hand, with the primitives the codec uses, so each one is an authentic file with wrong content.
 */
class BackupThndrGoldTest {

    private val crypto = createPasswordCrypto()
    private val codec = BackupCodec(crypto)
    private val password = "correct horse battery"
    private val salt = ByteArray(16) { (it + 1).toByte() }
    private val nonce = ByteArray(24) { (it + 3).toByte() }

    private fun canonicalText(snapshot: BackupSnapshot): String = BackupJson.encodeToString(
        PayloadDocument.serializer(),
        snapshot.toDocument(BackupFixtures.exportedAt, "1.0"),
    )

    private suspend fun sealed(text: String): ByteArray {
        val key = assertIs<Outcome.Success<com.mk.daftar.core.security.SecretBytes>>(
            crypto.deriveKey(password.encodeToByteArray(), salt, BackupFormat.MEMORY_KIB, BackupFormat.PASSES),
        ).data
        val plaintext = text.encodeToByteArray()
        val header = BackupHeader(salt, nonce, plaintext.size + BackupFormat.TAG_BYTES).encode()
        return header + crypto.seal(key, nonce, header, plaintext)
    }

    private suspend fun decodeText(text: String): Outcome<DecodedBackup, BackupError> =
        codec.decode(sealed(text), password.encodeToByteArray())

    @Test
    fun theLedgerRoundTripsExactly() = runTest {
        val snapshot = BackupFixtures.snapshot()
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(decodeText(canonicalText(snapshot))).data
        assertEquals(snapshot.thndrGoldTrades, decoded.snapshot.thndrGoldTrades)
        assertEquals(2, decoded.snapshot.thndrGoldTrades.size)
        assertEquals(2L, decoded.snapshot.thndrGoldTrades.first().revision)
    }

    @Test
    fun aVersionFourPayloadRestoresWithAnEmptyLedger() = runTest {
        val snapshot = BackupFixtures.snapshot()
        val document = snapshot.toDocument(BackupFixtures.exportedAt, "1.0")
        val v4 = PayloadDocumentV4(
            schemaVersion = 4,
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
        )
        val text = BackupJson.encodeToString(PayloadDocumentV4.serializer(), v4)
        assertTrue("thndrGoldTrades" !in text)
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(decodeText(text)).data
        assertTrue(decoded.snapshot.thndrGoldTrades.isEmpty())
        assertEquals(snapshot.investmentAccounts, decoded.snapshot.investmentAccounts)
    }

    @Test
    fun aLedgerThatSellsMoreThanItHoldsIsRejected() = runTest {
        val base = BackupFixtures.snapshot()
        // The 0.5 g sale becomes a 2.5 g sale against 2 g bought. Fee and total follow, so only the ledger is wrong.
        val oversold = base.copy(
            thndrGoldTrades = base.thndrGoldTrades.map { stored ->
                val trade = stored.value
                if (trade.id.value != "trade-2") {
                    stored
                } else {
                    stored.copy(
                        value = com.mk.daftar.core.model.ThndrGoldTrade.create(
                            trade.id,
                            trade.kind,
                            trade.tradedOn,
                            trade.pricePerGram,
                            com.mk.daftar.core.model.Decimal.parseCanonical("2.5"),
                            trade.feePercent,
                            trade.createdAt,
                            trade.updatedAt,
                        ),
                    )
                }
            },
        )
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(canonicalText(oversold)))
    }

    @Test
    fun aTamperedFeeIsRejected() = runTest {
        // trade-1: 2 g x 6185.5 x 1.5 % = 185.565
        val text = canonicalText(BackupFixtures.snapshot()).replace("\"185.565\"", "\"185.56\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }

    @Test
    fun aDuplicateIdIsRejected() = runTest {
        val text = canonicalText(BackupFixtures.snapshot()).replace("\"trade-2\"", "\"trade-1\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }

    @Test
    fun theComparisonBuyRoundTrips() = runTest {
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(
            decodeText(canonicalText(BackupFixtures.snapshot())),
        ).data
        assertEquals(
            listOf(null, com.mk.daftar.core.model.ThndrGoldTradeId("trade-1")),
            decoded.snapshot.thndrGoldTrades.map { it.value.compareBuyId },
        )
    }

    @Test
    fun aVersionFivePayloadRestoresWithNoComparisonBuy() = runTest {
        val snapshot = BackupFixtures.snapshot()
        val document = snapshot.toDocument(BackupFixtures.exportedAt, "1.0")
        val v5 = PayloadDocumentV5(
            schemaVersion = 5,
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
            thndrGoldTrades = document.thndrGoldTrades.map {
                ThndrGoldTradePayloadV5(
                    it.id, it.createdAt, it.updatedAt, it.revision, it.kind, it.tradedOn, it.pricePerGram, it.grams,
                    it.feePercent, it.fee, it.total,
                )
            },
        )
        val text = BackupJson.encodeToString(PayloadDocumentV5.serializer(), v5)
        assertTrue("compareBuyId" !in text)
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(decodeText(text)).data
        assertEquals(2, decoded.snapshot.thndrGoldTrades.size)
        assertTrue(decoded.snapshot.thndrGoldTrades.all { it.value.compareBuyId == null })
        assertEquals(
            snapshot.thndrGoldTrades.map { it.value.copy(compareBuyId = null) },
            decoded.snapshot.thndrGoldTrades.map { it.value },
        )
    }

    @Test
    fun aComparisonBuyThatNoLongerExistsIsAllowed() = runTest {
        val text = canonicalText(
            BackupFixtures.snapshot(),
        ).replace("\"compareBuyId\":\"trade-1\"", "\"compareBuyId\":\"deleted-buy\"")
        val decoded = assertIs<Outcome.Success<DecodedBackup>>(decodeText(text)).data
        assertEquals("deleted-buy", decoded.snapshot.thndrGoldTrades.last().value.compareBuyId?.value)
    }

    @Test
    fun aBuyWithAComparisonBuyIsRejected() = runTest {
        // The buy's own entry gets an id: "compareBuyId":null follows its total in the canonical text.
        val text = canonicalText(
            BackupFixtures.snapshot(),
        ).replaceFirst("\"compareBuyId\":null", "\"compareBuyId\":\"trade-2\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }

    @Test
    fun aMalformedComparisonBuyIdIsRejected() = runTest {
        val text = canonicalText(
            BackupFixtures.snapshot(),
        ).replace("\"compareBuyId\":\"trade-1\"", "\"compareBuyId\":\"not portable!\"")
        assertEquals(Outcome.Failure(BackupError.CorruptPayload), decodeText(text))
    }
}
