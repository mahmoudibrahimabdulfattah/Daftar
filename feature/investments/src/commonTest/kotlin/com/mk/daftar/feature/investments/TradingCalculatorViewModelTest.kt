package com.mk.daftar.feature.investments

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.TradingSettingsRepository
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.trading.TradingFee
import com.mk.daftar.core.domain.trading.TradingFeeSettings
import com.mk.daftar.core.model.Decimal
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private class FakeTradingSettings(var stored: TradingFeeSettings = TradingFeeSettings()) : TradingSettingsRepository {
    var failSave = false
    val saves = mutableListOf<TradingFeeSettings>()

    override suspend fun load() = stored

    override suspend fun save(settings: TradingFeeSettings): Outcome<Unit, StorageError> = if (failSave) {
        Outcome.Failure(StorageError.Io)
    } else {
        saves += settings
        Outcome.Success(Unit)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class TradingCalculatorViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun d(text: String) = Decimal.parseCanonical(text)

    private val twoAndThree = TradingFeeSettings(
        buyFee = TradingFee.Fixed(d("2")),
        sellFee = TradingFee.Fixed(d("3")),
    )

    private fun TestScope.vm(
        repo: FakeTradingSettings = FakeTradingSettings(twoAndThree),
        quantity: String = "70",
        buy: String = "138.10",
    ): TradingCalculatorViewModel {
        val vm = TradingCalculatorViewModel(repo)
        advanceUntilIdle()
        vm.onIntent(TradingCalculatorIntent.QuantityChanged(quantity))
        vm.onIntent(TradingCalculatorIntent.BuyChanged(buy))
        return vm
    }

    @Test
    fun opensWithSellAsTheSourceAndDashesForResults() = runTest(dispatcher) {
        val state = TradingCalculatorViewModel(FakeTradingSettings()).state.value
        assertEquals(TradingSource.SELL, state.source)
        assertNull(state.calculation)
        assertNull(state.result)
        assertEquals("0.01", state.tickText)
    }

    @Test
    fun loadsTheSavedFeeSettingsOnOpen() = runTest(dispatcher) {
        val repo = FakeTradingSettings(
            TradingFeeSettings(buyFee = TradingFee.Percent(d("0.15")), otherSellFee = d("1.5"), tick = d("0.001")),
        )
        val state = vm(repo).state.value
        assertEquals(TradingFeeMode.PERCENT, state.buyFeeMode)
        assertEquals("0.15", state.buyFeeText)
        assertEquals("1.5", state.otherSellText)
        assertEquals("0.001", state.tickText)
    }

    @Test
    fun editingTheSellPriceMakesItTheSourceAndDerivesAmountAndPercent() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("138.80"))
        val state = vm.state.value
        assertEquals(TradingSource.SELL, state.source)
        assertEquals("138.80", state.sellShown)
        assertEquals("44.00", state.amountShown)
        assertEquals("0.46", state.percentShown)
        assertEquals("9,669.00", state.result?.totalCost?.tradingMoney())
    }

    @Test
    fun editingThePercentDerivesTheSellPriceAndAmount() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        val state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("2", state.percentShown)
        assertEquals("140.94", state.sellShown)
        assertEquals("193.38", state.amountShown)
        assertEquals("", state.sellText)
    }

    @Test
    fun editingTheAmountDerivesTheSellPriceAndPercent() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.AmountChanged("500"))
        val state = vm.state.value
        assertEquals(TradingSource.AMOUNT, state.source)
        assertEquals("145.32", state.sellShown)
        assertEquals("5.17", state.percentShown)
    }

    @Test
    fun changingTheQuantityKeepsTheTargetPercentAndRecomputesThePrice() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("100"))
        val state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("2", state.percentText)
        // cost 13,812; (13,812 + 276.24 + 3) / 100 = 140.9124
        assertEquals("140.92", state.sellShown)
    }

    @Test
    fun changingAFeeKeepsTheTarget() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("12"))
        val state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("2", state.percentText)
        // cost 9,679; target 193.58; (9,679 + 193.58 + 3) / 70 = 141.0797
        assertEquals("141.08", state.sellShown)
    }

    @Test
    fun aComputedFieldNeverBecomesTheSourceOrInput() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("138.80"))
        vm.onIntent(TradingCalculatorIntent.BuyChanged("139"))
        vm.onIntent(TradingCalculatorIntent.TickChanged("0.05"))
        val state = vm.state.value
        assertEquals(TradingSource.SELL, state.source)
        assertEquals("", state.amountText)
        assertEquals("", state.percentText)
        assertNotNull(state.result)
    }

    @Test
    fun resetClearsTheTradeAndKeepsTheFees() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.Reset)
        val state = vm.state.value
        assertEquals(TradingSource.SELL, state.source)
        assertEquals(
            listOf("", "", "", "", ""),
            listOf(state.quantityText, state.buyText, state.sellText, state.amountText, state.percentText),
        )
        assertEquals("2", state.buyFeeText)
        assertEquals("3", state.sellFeeText)
        assertNull(state.result)
    }

    @Test
    fun signButtonsFlipTheShownValueAndMakeTheFieldTheSource() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("138.80"))
        vm.onIntent(TradingCalculatorIntent.FlipSign(TradingSource.AMOUNT))
        var state = vm.state.value
        assertEquals(TradingSource.AMOUNT, state.source)
        assertEquals("-44.00", state.amountText)
        assertEquals("-0.46", state.percentShown)
        vm.onIntent(TradingCalculatorIntent.FlipSign(TradingSource.AMOUNT))
        assertEquals("44.00", vm.state.value.amountText)
        vm.onIntent(TradingCalculatorIntent.FlipSign(TradingSource.PERCENT))
        state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("-0.46", state.percentText)
    }

    @Test
    fun aNegativeTargetGivesAStopLossBelowTheBuyPrice() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("-2"))
        assertEquals("135.41", vm.state.value.sellShown)
        assertEquals("-193.38", vm.state.value.amountShown)
    }

    @Test
    fun emptyAndIncompleteInputsShowNoResults() = runTest(dispatcher) {
        val vm = vm(quantity = "", buy = "")
        vm.onIntent(TradingCalculatorIntent.SellChanged("138.80"))
        assertNull(vm.state.value.result)
        assertEquals("", vm.state.value.amountShown)
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("70"))
        assertNull(vm.state.value.result)
        vm.onIntent(TradingCalculatorIntent.BuyChanged("138.10"))
        assertNotNull(vm.state.value.result)
        vm.onIntent(TradingCalculatorIntent.SellChanged(""))
        assertNull(vm.state.value.result)
        assertEquals("", vm.state.value.percentShown)
    }

    @Test
    fun breakEvenShowsBeforeAnyTargetIsTyped() = runTest(dispatcher) {
        val vm = vm(quantity = "70", buy = "138.10")
        vm.onIntent(TradingCalculatorIntent.SellChanged(""))
        assertNull(vm.state.value.result)
        assertEquals(d("138.18"), vm.state.value.breakEvenBasis?.breakEvenPrice)
        vm.onIntent(TradingCalculatorIntent.QuantityChanged(""))
        assertNull(vm.state.value.breakEvenBasis)
    }

    @Test
    fun invalidInputsGiveFieldErrorsAndNoResults() = runTest(dispatcher) {
        val vm = vm(quantity = "1.5", buy = "0")
        vm.onIntent(TradingCalculatorIntent.SellChanged("abc"))
        var state = vm.state.value
        assertEquals(TradingFieldError.Quantity, state.quantityError)
        assertEquals(TradingFieldError.Positive, state.buyError)
        assertEquals(TradingFieldError.Number, state.sellError)
        assertNull(state.result)
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("70"))
        vm.onIntent(TradingCalculatorIntent.BuyChanged("138.10"))
        vm.onIntent(TradingCalculatorIntent.PercentChanged("-100"))
        state = vm.state.value
        assertEquals(TradingFieldError.Target, state.percentError)
        assertNull(state.sellError)
        assertNull(state.result)
        vm.onIntent(TradingCalculatorIntent.SellFeeModeChanged(TradingFeeMode.PERCENT))
        vm.onIntent(TradingCalculatorIntent.SellFeeChanged("100"))
        assertEquals(TradingFieldError.Rate, vm.state.value.sellFeeError)
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("-1"))
        assertEquals(TradingFieldError.Fee, vm.state.value.buyFeeError)
        vm.onIntent(TradingCalculatorIntent.TickChanged("0"))
        assertEquals(TradingFieldError.Positive, vm.state.value.tickError)
    }

    @Test
    fun switchingAFeesModeResetsItToZero() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.BuyFeeModeChanged(TradingFeeMode.PERCENT))
        assertEquals(TradingFeeMode.PERCENT, vm.state.value.buyFeeMode)
        assertEquals("0", vm.state.value.buyFeeText)
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("0.15"))
        vm.onIntent(TradingCalculatorIntent.BuyFeeModeChanged(TradingFeeMode.PERCENT))
        assertEquals("0.15", vm.state.value.buyFeeText)
    }

    @Test
    fun validSettingsSaveAfterTheDebounceAndOnlyTheLastOne() = runTest(dispatcher) {
        val repo = FakeTradingSettings(twoAndThree)
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("4"))
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("5"))
        advanceTimeBy(400)
        runCurrent()
        assertEquals(0, repo.saves.size)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(listOf(twoAndThree.copy(buyFee = TradingFee.Fixed(d("5")))), repo.saves)
    }

    @Test
    fun theTradeIsNeverSaved() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.SellChanged("138.80"))
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        advanceUntilIdle()
        assertEquals(0, repo.saves.size)
    }

    @Test
    fun invalidSettingsAreNotSaved() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.TickChanged("0"))
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("abc"))
        advanceUntilIdle()
        assertEquals(0, repo.saves.size)
        // A valid one after an invalid one does save.
        vm.onIntent(TradingCalculatorIntent.TickChanged("0.05"))
        vm.onIntent(TradingCalculatorIntent.BuyFeeChanged("1"))
        advanceUntilIdle()
        assertEquals(1, repo.saves.size)
    }

    @Test
    fun aFailedSaveIsReportedAndClearsOnTheNextGoodOne() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        repo.failSave = true
        vm.onIntent(TradingCalculatorIntent.OtherBuyChanged("1"))
        advanceUntilIdle()
        assertEquals(true, vm.state.value.saveFailed)
        repo.failSave = false
        vm.onIntent(TradingCalculatorIntent.OtherBuyChanged("2"))
        advanceUntilIdle()
        assertEquals(false, vm.state.value.saveFailed)
    }
}
