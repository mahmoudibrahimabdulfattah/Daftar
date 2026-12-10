package com.mk.daftar.feature.investments

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.TradingSettingsRepository
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.trading.SettlementType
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

    private val twoAndThree = TradingFeeSettings(buyBrokerage = d("2"), sellBrokerage = d("3"))
    private val noBrokerage = TradingFeeSettings()

    private fun TestScope.vm(
        repo: FakeTradingSettings = FakeTradingSettings(),
        quantity: String = "100",
        buy: String = "50",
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
    fun loadsTheSavedSettingsOnOpen() = runTest(dispatcher) {
        val repo = FakeTradingSettings(
            TradingFeeSettings(
                buyBrokerage = d("1.5"),
                settlement = SettlementType.T0,
                tick = d("0.001"),
            ),
        )
        val state = vm(repo).state.value
        assertEquals("1.5", state.buyBrokerageText)
        assertEquals("0", state.sellBrokerageText)
        assertEquals(SettlementType.T0, state.settlement)
        assertEquals("0.001", state.tickText)
    }

    @Test
    fun editingTheSellPriceMakesItTheSourceAndDerivesAmountAndPercent() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        val state = vm.state.value
        assertEquals(TradingSource.SELL, state.source)
        assertEquals("60", state.sellShown)
        assertEquals("989.75", state.amountShown)
        assertEquals("19.78", state.percentShown)
        assertEquals("5,004.75", state.result?.totalCost?.tradingMoney())
        assertEquals("4.75", state.buyThirdPartyShown)
        assertEquals("5.50", state.sellThirdPartyShown)
    }

    @Test
    fun editingThePercentDerivesTheSellPriceAndAmount() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        val state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("2", state.percentShown)
        assertEquals("51.10", state.sellShown)
        assertEquals("100.10", state.amountShown)
        assertEquals("", state.sellText)
    }

    @Test
    fun editingTheAmountDerivesTheSellPriceAndPercent() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.AmountChanged("500"))
        val state = vm.state.value
        assertEquals(TradingSource.AMOUNT, state.source)
        assertEquals("55.10", state.sellShown)
        assertEquals("9.99", state.percentShown)
    }

    @Test
    fun changingTheQuantityKeepsTheTargetPercentAndRecomputesThePrice() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("200"))
        val state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("2", state.percentText)
        assertEquals("51.09", state.sellShown)
    }

    @Test
    fun changingBrokerageKeepsTheTarget() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("12"))
        val state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("2", state.percentText)
        assertEquals("51.22", state.sellShown)
    }

    @Test
    fun aComputedFieldNeverBecomesTheSourceOrInput() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        vm.onIntent(TradingCalculatorIntent.BuyChanged("51"))
        vm.onIntent(TradingCalculatorIntent.TickChanged("0.05"))
        val state = vm.state.value
        assertEquals(TradingSource.SELL, state.source)
        assertEquals("", state.amountText)
        assertEquals("", state.percentText)
        assertNotNull(state.result)
    }

    @Test
    fun signButtonsFlipTheShownValueAndMakeTheFieldTheSource() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        vm.onIntent(TradingCalculatorIntent.FlipSign(TradingSource.AMOUNT))
        var state = vm.state.value
        assertEquals(TradingSource.AMOUNT, state.source)
        assertEquals("-989.75", state.amountText)
        assertEquals("-19.78", state.percentShown)
        vm.onIntent(TradingCalculatorIntent.FlipSign(TradingSource.AMOUNT))
        assertEquals("989.75", vm.state.value.amountText)
        vm.onIntent(TradingCalculatorIntent.FlipSign(TradingSource.PERCENT))
        state = vm.state.value
        assertEquals(TradingSource.PERCENT, state.source)
        assertEquals("-19.78", state.percentText)
    }

    @Test
    fun aNegativeTargetGivesAStopLossBelowTheBuyPrice() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("-2"))
        assertEquals("49.10", vm.state.value.sellShown)
    }

    @Test
    fun emptyAndIncompleteInputsShowNoResults() = runTest(dispatcher) {
        val vm = vm(quantity = "", buy = "")
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        assertNull(vm.state.value.result)
        assertEquals("", vm.state.value.amountShown)
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("100"))
        assertNull(vm.state.value.result)
        vm.onIntent(TradingCalculatorIntent.BuyChanged("50"))
        assertNotNull(vm.state.value.result)
        vm.onIntent(TradingCalculatorIntent.SellChanged(""))
        assertNull(vm.state.value.result)
        assertEquals("", vm.state.value.percentShown)
        assertEquals("", vm.state.value.sellThirdPartyShown)
    }

    @Test
    fun breakEvenShowsBeforeAnyTargetIsTyped() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged(""))
        assertNull(vm.state.value.result)
        assertNotNull(vm.state.value.breakEvenBasis?.breakEvenPrice)
        assertEquals("4.75", vm.state.value.buyThirdPartyShown)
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
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("100"))
        vm.onIntent(TradingCalculatorIntent.BuyChanged("50"))
        vm.onIntent(TradingCalculatorIntent.PercentChanged("-100"))
        state = vm.state.value
        assertEquals(TradingFieldError.Target, state.percentError)
        assertNull(state.sellError)
        assertNull(state.result)
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("-1"))
        assertEquals(TradingFieldError.Fee, vm.state.value.buyBrokerageError)
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.SELL, "-1"))
        assertEquals(TradingFieldError.Fee, vm.state.value.thirdPartyError(TradingSide.SELL))
        assertNull(vm.state.value.thirdPartyError(TradingSide.BUY))
        vm.onIntent(TradingCalculatorIntent.TickChanged("0"))
        assertEquals(TradingFieldError.Positive, vm.state.value.tickError)
    }

    @Test
    fun brokerageAddsToTheFeesOnTheirSides() = runTest(dispatcher) {
        val vm = vm(FakeTradingSettings(twoAndThree))
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        val result = vm.state.value.result
        assertEquals(d("5006.75"), result?.totalCost)
        assertEquals(d("5"), result?.totalBrokerage)
    }

    @Test
    fun typingInAThirdPartyFieldMakesThatSideManualAndNeverTheOther() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        assertNull(vm.state.value.buyManualText)
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.BUY, "10"))
        var state = vm.state.value
        assertEquals("10", state.buyThirdPartyShown)
        assertNull(state.sellManualText)
        assertEquals("5.50", state.sellThirdPartyShown)
        assertEquals(d("5010"), state.result?.totalCost)
        assertEquals(d("4.75"), state.result?.buyFees?.total)
        vm.onIntent(TradingCalculatorIntent.ReturnToAutomatic(TradingSide.BUY))
        state = vm.state.value
        assertNull(state.buyManualText)
        assertEquals("4.75", state.buyThirdPartyShown)
    }

    @Test
    fun aTradeChangeFlagsEveryManualSideAndNeverOverwritesIt() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.BUY, "10"))
        assertEquals(false, vm.state.value.buyManualWarning)
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("200"))
        var state = vm.state.value
        assertEquals(true, state.buyManualWarning)
        assertEquals(false, state.sellManualWarning)
        assertEquals("10", state.buyManualText)
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.BUY, "11"))
        assertEquals(false, vm.state.value.buyManualWarning)
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.SELL, "7"))
        vm.onIntent(TradingCalculatorIntent.BuyChanged("51"))
        state = vm.state.value
        assertEquals(true, state.buyManualWarning)
        assertEquals(true, state.sellManualWarning)
        vm.onIntent(TradingCalculatorIntent.ReturnToAutomatic(TradingSide.BUY))
        assertEquals(false, vm.state.value.buyManualWarning)
        assertEquals(true, vm.state.value.sellManualWarning)
    }

    @Test
    fun settlementAndTargetDrivenPriceChangesAlsoWarn() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.SELL, "7"))
        vm.onIntent(TradingCalculatorIntent.PercentChanged("3"))
        assertEquals(true, vm.state.value.sellManualWarning)
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.SELL, "7"))
        vm.onIntent(TradingCalculatorIntent.SettlementChanged(SettlementType.T0))
        assertEquals(true, vm.state.value.sellManualWarning)
        assertEquals("7", vm.state.value.sellManualText)
    }

    @Test
    fun anUnchangedTradeDoesNotWarn() = runTest(dispatcher) {
        val vm = vm()
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.BUY, "10"))
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("100"))
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("1"))
        assertEquals(false, vm.state.value.buyManualWarning)
    }

    @Test
    fun resetClearsTheTradeTargetsAndOverridesAndKeepsTheSettings() = runTest(dispatcher) {
        val vm = vm(FakeTradingSettings(twoAndThree.copy(settlement = SettlementType.T1, tick = d("0.05"))))
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.BUY, "10"))
        vm.onIntent(TradingCalculatorIntent.QuantityChanged("5"))
        vm.onIntent(TradingCalculatorIntent.Reset)
        val state = vm.state.value
        assertEquals(TradingSource.SELL, state.source)
        assertEquals(
            listOf("", "", "", "", ""),
            listOf(state.quantityText, state.buyText, state.sellText, state.amountText, state.percentText),
        )
        assertNull(state.buyManualText)
        assertNull(state.sellManualText)
        assertEquals(false, state.buyManualWarning)
        assertEquals("2", state.buyBrokerageText)
        assertEquals("3", state.sellBrokerageText)
        assertEquals(SettlementType.T1, state.settlement)
        assertEquals("0.05", state.tickText)
        assertNull(state.result)
    }

    @Test
    fun validSettingsSaveAfterTheDebounceAndOnlyTheLastOne() = runTest(dispatcher) {
        val repo = FakeTradingSettings(twoAndThree)
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("4"))
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("5"))
        advanceTimeBy(400)
        runCurrent()
        assertEquals(0, repo.saves.size)
        advanceTimeBy(200)
        runCurrent()
        assertEquals(listOf(twoAndThree.copy(buyBrokerage = d("5"))), repo.saves)
    }

    @Test
    fun theSettlementTypeIsSaved() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.SettlementChanged(SettlementType.T0))
        advanceUntilIdle()
        assertEquals(listOf(noBrokerage.copy(settlement = SettlementType.T0)), repo.saves)
    }

    @Test
    fun theTradeAndManualFeesAreNeverSaved() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.SellChanged("60"))
        vm.onIntent(TradingCalculatorIntent.PercentChanged("2"))
        vm.onIntent(TradingCalculatorIntent.ThirdPartyChanged(TradingSide.BUY, "10"))
        vm.onIntent(TradingCalculatorIntent.ReturnToAutomatic(TradingSide.BUY))
        advanceUntilIdle()
        assertEquals(0, repo.saves.size)
    }

    @Test
    fun invalidSettingsAreNotSaved() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        vm.onIntent(TradingCalculatorIntent.TickChanged("0"))
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("abc"))
        advanceUntilIdle()
        assertEquals(0, repo.saves.size)
        // A valid one after an invalid one does save.
        vm.onIntent(TradingCalculatorIntent.TickChanged("0.05"))
        vm.onIntent(TradingCalculatorIntent.BuyBrokerageChanged("1"))
        advanceUntilIdle()
        assertEquals(1, repo.saves.size)
    }

    @Test
    fun aFailedSaveIsReportedAndClearsOnTheNextGoodOne() = runTest(dispatcher) {
        val repo = FakeTradingSettings()
        val vm = vm(repo)
        repo.failSave = true
        vm.onIntent(TradingCalculatorIntent.SellBrokerageChanged("1"))
        advanceUntilIdle()
        assertEquals(true, vm.state.value.saveFailed)
        repo.failSave = false
        vm.onIntent(TradingCalculatorIntent.SellBrokerageChanged("2"))
        advanceUntilIdle()
        assertEquals(false, vm.state.value.saveFailed)
    }
}
