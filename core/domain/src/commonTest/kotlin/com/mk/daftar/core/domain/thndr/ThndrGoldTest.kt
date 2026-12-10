package com.mk.daftar.core.domain.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ThndrGoldTest {
    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun Decimal.r2() = roundToScale(2, DecimalRounding.HALF_UP).toPlainString()

    private fun input(
        price: String = "6836",
        fee: String = "1.5",
        grams: String? = null,
        sell: String? = null,
        spread: String = "1.3233",
    ) = CalculatorInput(d(price), d(fee), grams?.let(::d), sell?.let(::d), d(spread))

    private fun calc(input: CalculatorInput): Calculation = (ThndrGold.calculate(input) as Outcome.Success).data

    private fun error(input: CalculatorInput): ThndrGoldInputError =
        (ThndrGold.calculate(input) as Outcome.Failure).error

    @Test
    fun acceptanceExample() {
        val c = calc(input())
        assertEquals(d("102.54"), c.feePerGram)
        assertEquals(d("6938.54"), c.actualCostPerGram)
        assertEquals(d("6938.54"), c.breakEvenSellPrice)
        assertEquals("7031.59", c.estimatedBreakEvenAskPrice.r2())
        // Relative to the 6,836 purchase/ask price; relative to break-even it would be 1.34%, so the base is the purchase price.
        assertEquals("2.86", c.requiredRisePercent.r2())
        assertNull(c.sell)
    }

    @Test
    fun profitWithGrams() {
        val s = calc(input(grams = "2", sell = "7050")).sell!!
        assertEquals(d("111.46"), s.profitPerGram)
        assertEquals(d("222.92"), s.netProfit)
        assertEquals("1.61", s.profitPercent.r2())
    }

    @Test
    fun lossAndBreakEven() {
        val loss = calc(input(grams = "2", sell = "6900")).sell!!
        assertEquals(d("-38.54"), loss.profitPerGram)
        assertEquals(d("-77.08"), loss.netProfit)
        assertEquals("-0.56", loss.profitPercent.r2())
        val even = calc(input(grams = "2", sell = "6938.54")).sell!!
        assertEquals(Decimal.ZERO, even.profitPerGram)
        assertEquals(Decimal.ZERO, even.netProfit)
        assertEquals(Decimal.ZERO, even.profitPercent)
    }

    @Test
    fun sellWithoutGramsHasNoNetProfit() {
        assertNull(calc(input(sell = "7050")).sell!!.netProfit)
    }

    @Test
    fun targetTable() {
        val expected = listOf(
            listOf("6938.54", "7031.59", "0"),
            listOf("7007.93", "7101.9", "138.77"),
            listOf("7077.31", "7172.22", "277.54"),
            listOf("7146.7", "7242.54", "416.31"),
            listOf("7285.47", "7383.17", "693.85"),
            listOf("7632.39", "7734.75", "1387.71"),
            listOf("7979.32", "8086.33", "2081.56"),
            listOf("8326.25", "8437.91", "2775.42"),
        )
        val rows = calc(input(grams = "2")).targets
        assertEquals(ThndrGold.TARGET_PROFIT_PERCENTS, rows.map { it.profitPercent })
        rows.zip(expected).forEach { (row, e) ->
            assertEquals(e, listOf(row.targetSellPrice.r2(), row.estimatedAskPrice.r2(), row.targetNetProfit!!.r2()))
        }
        assertEquals(List(8) { null }, calc(input()).targets.map { it.targetNetProfit })
    }

    @Test
    fun validation() {
        assertEquals(ThndrGoldInputError.PriceNotPositive, error(input(price = "0")))
        assertEquals(ThndrGoldInputError.PriceNotPositive, error(input(price = "-1")))
        assertEquals(ThndrGoldInputError.FeeOutOfRange, error(input(fee = "-0.1")))
        assertEquals(ThndrGoldInputError.FeeOutOfRange, error(input(fee = "100")))
        assertEquals(ThndrGoldInputError.SpreadOutOfRange, error(input(spread = "100")))
        assertEquals(ThndrGoldInputError.SpreadOutOfRange, error(input(spread = "-1")))
        assertEquals(ThndrGoldInputError.GramsNotPositive, error(input(grams = "0")))
        assertEquals(ThndrGoldInputError.SellPriceNotPositive, error(input(sell = "0")))
    }

    @Test
    fun zeroSpreadAskEqualsBreakEven() {
        val c = calc(input(spread = "0"))
        assertEquals(c.breakEvenSellPrice, c.estimatedBreakEvenAskPrice)
        assertEquals(Decimal.ZERO, c.requiredRisePercent.minus(d("1.5")))
    }

    @Test
    fun purchaseCost() {
        val p = (ThndrGold.purchaseCost(d("6836"), d("2"), d("1.5")) as Outcome.Success).data
        assertEquals(d("13672"), p.valueBeforeFee)
        assertEquals(d("205.08"), p.fee)
        assertEquals(d("13877.08"), p.totalPaid)
        assertEquals(d("6938.54"), p.effectiveCostPerGram)
    }

    @Test
    fun purchaseKeepsFourDecimalGramsExact() {
        val p = (ThndrGold.purchaseCost(d("6836"), d("0.1234"), d("1.5")) as Outcome.Success).data
        assertEquals(d("843.5624"), p.valueBeforeFee)
        assertEquals(d("12.653436"), p.fee)
        assertEquals(d("856.215836"), p.totalPaid)
    }

    @Test
    fun purchaseValidation() {
        fun e(p: String, g: String, f: String) = (ThndrGold.purchaseCost(d(p), d(g), d(f)) as Outcome.Failure).error
        assertEquals(ThndrGoldInputError.PriceNotPositive, e("0", "1", "1"))
        assertEquals(ThndrGoldInputError.GramsNotPositive, e("1", "0", "1"))
        assertEquals(ThndrGoldInputError.FeeOutOfRange, e("1", "1", "100"))
        assertEquals(ThndrGoldInputError.FeeOutOfRange, e("1", "1", "-1"))
    }
}
