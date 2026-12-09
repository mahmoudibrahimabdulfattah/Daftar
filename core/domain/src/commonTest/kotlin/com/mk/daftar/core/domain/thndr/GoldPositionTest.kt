package com.mk.daftar.core.domain.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class GoldPositionTest {
    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun buy(price: String, grams: String, fee: String = "1.5") = GoldTrade.Purchase(d(price), d(grams), d(fee))

    private fun sell(price: String, grams: String, fee: String = "0") = GoldTrade.Sale(d(price), d(grams), d(fee))

    private fun pos(vararg trades: GoldTrade) = (ThndrGold.position(trades.toList()) as Outcome.Success).data

    private val twoBuys = arrayOf(buy("6836", "2"), buy("6950", "1.5"))

    @Test
    fun weightedAverageIncludesFees() {
        val p = pos(*twoBuys)
        assertEquals(d("3.5"), p.remainingGrams)
        assertEquals(d("24458.455"), p.remainingCost)
        assertEquals(d("6988.13"), p.averageCostPerGram)
        assertEquals(d("3.5"), p.totalPurchasedGrams)
        assertEquals(Decimal.ZERO, p.realizedProfit)
    }

    @Test
    fun partialSale() {
        val p = pos(*twoBuys, sell("7120", "1"))
        val s = p.saleResults.single()
        assertEquals(d("7120"), s.proceeds)
        assertEquals(d("6988.13"), s.costOfSold)
        assertEquals(d("131.87"), s.netProfit)
        assertEquals("1.89", s.profitPercent!!.roundToScale(2, DecimalRounding.HALF_UP).toPlainString())
        assertEquals(d("2.5"), p.remainingGrams)
        assertEquals(d("17470.325"), p.remainingCost)
        assertEquals(d("6988.13"), p.averageCostPerGram)
        assertEquals(d("131.87"), p.realizedProfit)
    }

    @Test
    fun sellAllZeroesCostAndAverage() {
        val p = pos(*twoBuys, sell("7120", "3.5"))
        assertEquals(Decimal.ZERO, p.remainingGrams)
        assertEquals(Decimal.ZERO, p.remainingCost)
        assertNull(p.averageCostPerGram)
    }

    @Test
    fun oversellFailsWithIndex() {
        val r = ThndrGold.position(listOf(buy("6836", "1"), sell("7000", "1"), sell("7000", "0.1")))
        assertEquals(Outcome.Failure(ThndrGoldLedgerError.Oversold(2)), r)
    }

    @Test
    fun saleAtLoss() {
        val s = pos(*twoBuys, sell("6900", "1")).saleResults.single()
        assertEquals(d("-88.13"), s.netProfit)
    }

    @Test
    fun saleWithFee() {
        val s = pos(*twoBuys, sell("7120", "1", "0.5")).saleResults.single()
        assertEquals(d("7084.4"), s.proceeds)
        assertEquals(d("96.27"), s.netProfit)
    }

    @Test
    fun previewMatchesRealSaleAndRejectsOversell() {
        val before = pos(*twoBuys)
        val preview = (ThndrGold.previewSale(before, d("7120"), d("1"), d("0")) as Outcome.Success).data
        assertEquals(pos(*twoBuys, sell("7120", "1")).saleResults.single(), preview)
        assertEquals(
            Outcome.Failure(ThndrGoldLedgerError.Oversold(0)),
            ThndrGold.previewSale(before, d("7120"), d("4"), d("0")),
        )
    }

    @Test
    fun unrealizedProfit() {
        val u = ThndrGold.unrealized(pos(*twoBuys, sell("7120", "1")), d("7080"))
        assertEquals(d("17700"), u.value)
        assertEquals(d("229.675"), u.profit)
        assertEquals(
            "1.31",
            u.profitPercent!!.roundToScale(2, DecimalRounding.HALF_UP).toPlainString(),
        )
        assertNull(ThndrGold.unrealized(pos(), d("7080")).profitPercent)
    }
}
