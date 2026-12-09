package com.mk.daftar.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class ThndrGoldTradeTest {
    private val t0 = Instant.parse("2026-10-12T07:00:00Z")
    private val day = LocalDate(2026, 10, 12)

    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun trade(
        kind: GoldTradeKind = GoldTradeKind.BUY,
        price: String = "5000",
        grams: String = "2",
        percent: String = "1.5",
    ) = ThndrGoldTrade.create(ThndrGoldTradeId("t"), kind, day, d(price), d(grams), d(percent), t0, t0)

    @Test
    fun aBuyTotalIsValuePlusTheExactFee() {
        val buy = trade()
        assertEquals("150", buy.fee.toPlainString())
        assertEquals("10150", buy.total.toPlainString())
    }

    @Test
    fun aSaleTotalIsValueMinusTheFee() {
        val sale = trade(GoldTradeKind.SELL, percent = "0.5")
        assertEquals("50", sale.fee.toPlainString())
        assertEquals("9950", sale.total.toPlainString())
    }

    @Test
    fun theFeeIsNeverRounded() {
        val buy = trade(price = "4999.99", grams = "0.0001", percent = "1.2345")
        assertEquals("0.006172487655", buy.fee.toPlainString())
        assertEquals(buy.fee, d(buy.fee.toPlainString()))
        assertEquals(true, buy.fee.fractionDigits <= ThndrGoldTrade.MAX_STORED_FRACTION_DIGITS)
    }

    @Test
    fun theLargestValidTradeStillParsesAsStoredText() {
        val buy = trade(price = "999999999.99", grams = "999999.9999", percent = "99.9999")
        Decimal.parseCanonical(buy.fee.toPlainString())
        Decimal.parseCanonical(buy.total.toPlainString())
    }

    @Test
    fun aTamperedFeeOrTotalIsRefused() {
        val ok = trade()
        assertFailsWith<IllegalArgumentException> { ok.copy(fee = d("149")) }
        assertFailsWith<IllegalArgumentException> { ok.copy(total = d("10000")) }
    }

    @Test
    fun boundsAreEnforced() {
        assertFailsWith<IllegalArgumentException> { trade(price = "0") }
        assertFailsWith<IllegalArgumentException> { trade(price = "1.001") }
        assertFailsWith<IllegalArgumentException> { trade(price = "1000000000") }
        assertFailsWith<IllegalArgumentException> { trade(grams = "0") }
        assertFailsWith<IllegalArgumentException> { trade(grams = "1.00001") }
        assertFailsWith<IllegalArgumentException> { trade(grams = "1000000") }
        assertFailsWith<IllegalArgumentException> { trade(percent = "-0.1") }
        assertFailsWith<IllegalArgumentException> { trade(percent = "100") }
        assertFailsWith<IllegalArgumentException> { trade(percent = "1.00001") }
        assertFailsWith<IllegalArgumentException> { ThndrGoldTradeId(" ") }
        assertFailsWith<IllegalArgumentException> { trade().copy(updatedAt = Instant.parse("2026-10-12T06:00:00Z")) }
    }
}
