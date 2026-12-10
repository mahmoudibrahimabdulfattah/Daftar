package com.mk.daftar.core.domain.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.datetime.LocalDate

class SaleComparisonTest {
    private val at = Instant.fromEpochSeconds(1_700_000_000)

    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun buy(id: String, date: LocalDate, grams: String, price: String) =
        ThndrGoldTrade.create(ThndrGoldTradeId(id), GoldTradeKind.BUY, date, d(price), d(grams), d("1.5"), at, at)

    private fun sale(date: LocalDate, grams: String, price: String, compareBuyId: String? = null) =
        ThndrGoldTrade.create(
            ThndrGoldTradeId("sale"),
            GoldTradeKind.SELL,
            date,
            d(price),
            d(grams),
            Decimal.ZERO,
            at,
            at,
            compareBuyId?.let { ThndrGoldTradeId(it) },
        )

    private val sep = buy("sep", LocalDate(2026, 9, 8), "3.9996", "7231.38")
    private val oct = buy("oct", LocalDate(2026, 10, 7), "2.9947", "7020.24")
    private val nov12 = buy("nov12", LocalDate(2026, 11, 12), "3.6948", "6935.34")
    private val nov19 = buy("nov19", LocalDate(2026, 11, 19), "3.6358", "6600.84")
    private val buys = listOf(sep, oct, nov12, nov19)
    private val dec9 = LocalDate(2026, 12, 9)

    private fun rounded(value: Decimal) = value.roundToScale(2, DecimalRounding.HALF_UP).toPlainString()

    private fun amount(result: SaleComparison) = rounded((result as SaleComparison.Result).amount)

    @Test
    fun ownersCaseAtAverageCostAndAgainstTheLatestBuy() {
        val sale = sale(dec9, "3.6358", "6745.54")
        val replay = (buys + sale).map {
            if (it.kind == GoldTradeKind.BUY) {
                GoldTrade.Purchase(it.pricePerGram, it.grams, it.feePercent)
            } else {
                GoldTrade.Sale(it.pricePerGram, it.grams, it.feePercent)
            }
        }
        val position = (ThndrGold.position(replay) as Outcome.Success).data
        assertEquals("-1125.53", rounded(position.saleResults.single().netProfit))

        val result = saleComparison(sale, buys + sale) as SaleComparison.Result
        assertEquals(nov19, result.buy)
        assertEquals("166.11", rounded(result.amount))
    }

    @Test
    fun aLegacyNullUsesTheLatestBuyOnOrBeforeTheSaleDate() {
        val sale = sale(LocalDate(2026, 11, 15), "1", "7000")
        assertEquals(nov12, (saleComparison(sale, buys + sale) as SaleComparison.Result).buy)
    }

    @Test
    fun anExplicitPickIsUsed() {
        val sale = sale(dec9, "1", "7000", compareBuyId = "sep")
        val result = saleComparison(sale, buys + sale) as SaleComparison.Result
        assertEquals(sep, result.buy)
        assertEquals(sale.total - sep.total.divide(sep.grams), result.amount)
    }

    @Test
    fun aDeletedPickIsUnavailableAndNeverReplaced() {
        val sale = sale(dec9, "1", "7000", compareBuyId = "gone")
        assertEquals(SaleComparison.Unavailable, saleComparison(sale, buys + sale))
    }

    @Test
    fun aBuyAfterTheSaleDateIsUnavailable() {
        val sale = sale(LocalDate(2026, 11, 1), "1", "7000", compareBuyId = "nov19")
        assertEquals(SaleComparison.Unavailable, saleComparison(sale, buys + sale))
    }

    @Test
    fun differingGramsScaleTheBuyCost() {
        // Sell 1 g for 7000 against nov19 (6600.84 + 1.5% = 6699.8526 per gram): 7000 - 6699.8526 = 300.1474.
        val sale = sale(dec9, "1", "7000")
        assertEquals("300.15", amount(saleComparison(sale, buys + sale)))
    }

    @Test
    fun noEligibleBuyIsUnavailable() {
        val sale = sale(LocalDate(2026, 9, 1), "1", "7000")
        assertEquals(emptyList(), eligibleCompareBuys(buys, sale.tradedOn))
        assertNull(defaultCompareBuy(buys, sale.tradedOn))
        assertEquals(SaleComparison.Unavailable, saleComparison(sale, buys + sale))
    }

    @Test
    fun eligibleBuysAreNewestFirstAndOnOrBeforeTheDate() {
        assertEquals(listOf(oct, sep), eligibleCompareBuys(buys, LocalDate(2026, 11, 11)))
        assertEquals(nov12, defaultCompareBuy(buys, LocalDate(2026, 11, 12)))
        assertEquals(listOf(nov19, nov12, oct, sep), eligibleCompareBuys(buys + sale(dec9, "1", "7000"), dec9))
    }
}
