package com.mk.daftar.core.domain.repository

import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class ThndrGoldLedgerTest {
    private val t0 = Instant.parse("2026-10-12T07:00:00Z")

    private fun trade(id: String, kind: GoldTradeKind, day: Int, grams: String) = ThndrGoldTrade.create(
        ThndrGoldTradeId(id),
        kind,
        LocalDate(2026, 10, day),
        Decimal.parseCanonical("5000"),
        Decimal.parseCanonical(grams),
        Decimal.ZERO,
        t0,
        t0,
    )

    @Test
    fun anEmptyLedgerHolds() = assertEquals(true, ledgerHoldsAfterEverySale(emptyList()))

    @Test
    fun sellingExactlyWhatWasBoughtHolds() {
        val ledger = listOf(trade("a", GoldTradeKind.BUY, 1, "1.0001"), trade("b", GoldTradeKind.SELL, 2, "1.0001"))
        assertEquals(true, ledgerHoldsAfterEverySale(ledger))
    }

    @Test
    fun aSaleBeforeItsPurchaseFailsEvenWhenTheTotalsBalance() {
        val ledger = listOf(trade("b", GoldTradeKind.BUY, 5, "2"), trade("a", GoldTradeKind.SELL, 1, "1"))
        assertEquals(false, ledgerHoldsAfterEverySale(ledger))
    }

    @Test
    fun oneTinyOversaleFails() {
        val ledger = listOf(trade("a", GoldTradeKind.BUY, 1, "1"), trade("b", GoldTradeKind.SELL, 2, "1.0001"))
        assertEquals(false, ledgerHoldsAfterEverySale(ledger))
    }

    @Test
    fun theSameDayIsReplayedByCreationTimeThenId() {
        val buy = trade("z", GoldTradeKind.BUY, 3, "1")
        val sell = trade("a", GoldTradeKind.SELL, 3, "1")
        // Same instant: the ID breaks the tie, so the sale ("a") replays first and oversells.
        assertEquals(false, ledgerHoldsAfterEverySale(listOf(buy, sell)))
        val later = sell.copy(
            createdAt = t0 + kotlin.time.Duration.parse("1s"),
            updatedAt =
                t0 + kotlin.time.Duration.parse("1s"),
        )
        assertEquals(true, ledgerHoldsAfterEverySale(listOf(buy, later)))
    }
}
