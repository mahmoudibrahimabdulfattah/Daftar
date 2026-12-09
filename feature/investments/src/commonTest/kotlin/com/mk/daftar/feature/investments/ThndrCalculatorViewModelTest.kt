package com.mk.daftar.feature.investments

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ThndrCalculatorViewModelTest {
    private fun vm(
        price: String = "",
        fee: String? = null,
        grams: String = "",
        sell: String = "",
        spread: String? = null,
    ) = ThndrCalculatorViewModel().also { vm ->
        vm.onIntent(ThndrCalculatorIntent.PriceChanged(price))
        fee?.let { vm.onIntent(ThndrCalculatorIntent.FeeChanged(it)) }
        vm.onIntent(ThndrCalculatorIntent.GramsChanged(grams))
        vm.onIntent(ThndrCalculatorIntent.SellChanged(sell))
        spread?.let { vm.onIntent(ThndrCalculatorIntent.SpreadChanged(it)) }
    }

    @Test
    fun startsWithThndrsDefaultsAndNoResults() {
        val state = ThndrCalculatorViewModel().state.value
        assertEquals("1.5", state.feeText)
        assertEquals("1.3233", state.spreadText)
        assertNull(state.calculation)
    }

    @Test
    fun theAcceptanceExample() {
        val state = vm(price = "6836").state.value
        val calculation = assertNotNull(state.calculation)
        assertEquals("102.54", calculation.feePerGram.thndrMoney())
        assertEquals("6,938.54", calculation.actualCostPerGram.thndrMoney())
        assertEquals("6,938.54", calculation.breakEvenSellPrice.thndrMoney())
        assertEquals("7,031.59", calculation.estimatedBreakEvenAskPrice.thndrMoney())
        assertEquals("2.86", calculation.requiredRisePercent.thndrPercent())
        assertEquals(8, calculation.targets.size)
        assertEquals("0.00", calculation.targets.first().targetNetProfit?.thndrMoney() ?: "0.00")
        assertNull(calculation.sell)
    }

    @Test
    fun aTargetRowShowsItsSellAskAndNetProfitOnceGramsAreEntered() {
        val calculation = assertNotNull(vm(price = "6836", grams = "2").state.value.calculation)
        val one = calculation.targets[1]
        assertEquals(1, one.profitPercent)
        assertEquals("7,007.93", one.targetSellPrice.thndrMoney())
        assertEquals("7,101.90", one.estimatedAskPrice.thndrMoney())
        assertEquals("138.77", one.targetNetProfit?.thndrMoney())
    }

    @Test
    fun arabicDigitsAreAccepted() {
        assertNotNull(vm(price = "٦٨٣٦").state.value.calculation)
    }

    @Test
    fun emptyInvalidAndZeroInputsLeaveEveryResultEmptyWithoutFailing() {
        assertNull(vm(price = "").state.value.calculation)
        assertNull(vm(price = "abc").state.value.calculation)
        assertNull(vm(price = "0").state.value.calculation)
        assertNull(vm(price = "6836", fee = "").state.value.calculation)
        assertNull(vm(price = "6836", fee = "100").state.value.calculation)
        assertNull(vm(price = "6836", spread = "100").state.value.calculation)
        assertNull(vm(price = "6836", grams = "0").state.value.calculation)
        assertNull(vm(price = "6836", sell = "0").state.value.calculation)
        assertNull(vm(price = "6836", grams = "x").state.value.calculation)
        assertTrue(vm(price = "abc").state.value.priceInvalid)
        assertTrue(vm(price = "6836", grams = "0").state.value.gramsInvalid)
    }

    @Test
    fun aSellPriceBelowBreakEvenIsALoss() {
        val sell = assertNotNull(vm(price = "6836", grams = "2", sell = "6900").state.value.calculation?.sell)
        assertEquals("-38.54", sell.profitPerGram.thndrMoney())
        assertEquals("−77.08", sell.netProfit?.thndrSignedMoney())
        assertEquals("−0.56", sell.profitPercent.thndrSignedPercent())
        assertEquals(ResultSign.Loss, sell.profitPerGram.resultSign())
    }

    @Test
    fun aSellPriceAboveBreakEvenIsAProfitAndAnEqualOneIsNeutral() {
        val up = assertNotNull(vm(price = "6836", sell = "7000").state.value.calculation?.sell)
        assertEquals(ResultSign.Profit, up.profitPerGram.resultSign())
        assertNull(up.netProfit)
        val even = assertNotNull(vm(price = "6836", sell = "6938.54").state.value.calculation?.sell)
        assertEquals(ResultSign.Neutral, even.profitPerGram.resultSign())
    }

    @Test
    fun theSpreadIsNeverDeductedFromAnEnteredSellPrice() {
        val a = assertNotNull(vm(price = "6836", sell = "7000", spread = "1.3233").state.value.calculation?.sell)
        val b = assertNotNull(vm(price = "6836", sell = "7000", spread = "5").state.value.calculation?.sell)
        assertEquals(a.profitPerGram, b.profitPerGram)
    }
}
