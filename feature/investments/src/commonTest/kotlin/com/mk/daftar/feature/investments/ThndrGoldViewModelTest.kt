package com.mk.daftar.feature.investments

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.domain.usecase.ObserveInvestmentsUseCase
import com.mk.daftar.core.model.GoldTradeKind.BUY
import com.mk.daftar.core.model.GoldTradeKind.SELL
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.core.navigation.ThndrGoldCalculatorRoute
import com.mk.daftar.core.navigation.ThndrGoldRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeAddRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeEditRoute
import com.mk.daftar.core.ui.presentation.ValuesVisibility
import com.mk.daftar.feature.investments.testing.FakeInvestmentRepository
import com.mk.daftar.feature.investments.testing.FakePriceRepository
import com.mk.daftar.feature.investments.testing.FakeThndrRepository
import com.mk.daftar.feature.investments.testing.TestClock
import com.mk.daftar.feature.investments.testing.account
import com.mk.daftar.feature.investments.testing.dec
import com.mk.daftar.feature.investments.testing.emptyQuotes
import com.mk.daftar.feature.investments.testing.k24Quote
import com.mk.daftar.feature.investments.testing.overviewOf
import com.mk.daftar.feature.investments.testing.thndrTrade
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * The Investments list's Gold card and the Thndr gold screen. The overview use case keeps a re-evaluation ticker, so these
 * tests run the current time only and never wait for idle.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ThndrGoldViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    // Two purchases and a sale: 2 g at 6,836 and 1.5 g at 6,950 (1.5% fee), then 1 g sold at 7,000.
    private val ledger = listOf(
        thndrTrade("b1", BUY, "2026-10-01", "6836", "2", "1.5"),
        thndrTrade("b2", BUY, "2026-10-03", "6950", "1.5", "1.5"),
        thndrTrade("s1", SELL, "2026-10-05", "7000", "1"),
    )

    private fun listVm(
        trades: List<ThndrGoldTrade> = ledger,
        quote: String? = "7080",
        accounts: FakeInvestmentRepository = FakeInvestmentRepository(),
        visibility: ValuesVisibility = ValuesVisibility(),
    ): InvestmentListViewModel {
        val clock = TestClock()
        val prices = FakePriceRepository(if (quote == null) emptyQuotes() else k24Quote(quote))
        return InvestmentListViewModel(
            ObserveInvestmentsUseCase(accounts),
            overviewOf(FakeThndrRepository(trades), prices, clock),
            visibility,
            clock,
        ).tracked()
    }

    /** View models whose Thndr overview re-evaluates on a ticker that never idles; runTest waits for idle, so stop them first. */
    private val live = mutableListOf<ViewModel>()

    private fun <T : ViewModel> T.tracked(): T = also { live += it }

    private fun runVmTest(body: suspend TestScope.() -> Unit) = runTest(dispatcher) {
        try {
            body()
        } finally {
            live.forEach { it.viewModelScope.cancel() }
        }
    }

    @Test
    fun anEmptyLedgerStillShowsTheGoldCardWithAFirstPurchasePrompt() = runVmTest {
        val vm = listVm(trades = emptyList())
        runCurrent()
        val gold = vm.state.value.gold
        assertEquals(InvestmentPhase.Empty, vm.state.value.phase)
        assertTrue(gold.isEmpty)
        assertEquals(dec("0"), vm.state.value.total)
    }

    @Test
    fun theCardCountsOperationsAndValuesTheRemainingGramsAt24k() = runVmTest {
        val vm = listVm()
        runCurrent()
        val gold = vm.state.value.gold
        // Held: 2 + 1.5 - 1 = 2.5 g. Value 2.5 x 7,080.
        assertEquals(dec("2.5"), gold.grams)
        assertEquals(2, gold.buyCount)
        assertEquals(1, gold.sellCount)
        assertEquals("17,700.00", gold.value?.thndrMoney())
        // Remaining cost 17,470.325 (the design's figures): profit 229.675.
        assertEquals("+229.68", gold.profit?.thndrSignedMoney())
        assertEquals("+1.31", gold.profitPercent?.thndrSignedPercent())
        assertEquals(ResultSign.Profit, gold.profit?.resultSign())
    }

    @Test
    fun theTotalIsTheAccountsPlusTheGoldValue() = runVmTest {
        val vm = listVm(accounts = FakeInvestmentRepository(listOf(account("a", "1000.50"))))
        runCurrent()
        assertEquals(InvestmentPhase.Ready, vm.state.value.phase)
        assertEquals("18,700.50", vm.state.value.total.thndrMoney())
    }

    @Test
    fun withoutA24kPriceTheGoldIsUnvaluedAndLeftOutOfTheTotal() = runVmTest {
        val vm = listVm(quote = null, accounts = FakeInvestmentRepository(listOf(account("a", "1000"))))
        runCurrent()
        val gold = vm.state.value.gold
        assertNull(gold.value)
        assertNull(gold.profit)
        assertEquals("1,000.00", vm.state.value.total.thndrMoney())
    }

    @Test
    fun theCardOpensTheThndrGoldScreenAndWaitsForARevealWhileHidden() = runVmTest {
        val visibility = ValuesVisibility()
        val vm = listVm(visibility = visibility)
        val effects = mutableListOf<InvestmentEffect>()
        CoroutineScope(dispatcher).launch { vm.effects.collect { effects += it } }
        runCurrent()
        vm.onIntent(InvestmentListIntent.OpenThndrGold)
        runCurrent()
        assertEquals(listOf<InvestmentEffect>(InvestmentEffect.Navigate(ThndrGoldRoute)), effects)

        vm.onIntent(InvestmentListIntent.ToggleHidden)
        runCurrent()
        vm.onIntent(InvestmentListIntent.OpenThndrGold)
        runCurrent()
        assertEquals(1, effects.size)
        assertEquals(ThndrGoldRoute, vm.state.value.pendingRoute)
    }

    @Test
    fun theScreenShowsBreakEvenCostRealizedProfitAndTheLedgerNewestFirst() = runVmTest {
        val clock = TestClock()
        val vm = ThndrGoldViewModel(
            overviewOf(FakeThndrRepository(ledger), FakePriceRepository(k24Quote("7080")), clock),
            ValuesVisibility(),
        ).tracked()
        runCurrent()
        val state = vm.state.value
        assertEquals(InvestmentPhase.Ready, state.phase)
        assertEquals(listOf("s1", "b2", "b1"), state.trades.map { it.id.value })
        assertEquals(listOf(SELL, BUY, BUY), state.trades.map { it.kind })
        // The sale realized 7,000 less 1 g of the average cost 6,988.13.
        assertEquals("+11.87", state.realizedProfit.thndrSignedMoney())
        assertEquals("+11.87", state.trades.first().profit?.thndrSignedMoney())
        assertNull(state.trades.last().profit)
        assertEquals("6,988.13", state.breakEven?.thndrMoney())
        assertEquals("17,470.33", state.remainingCost.thndrMoney())
        assertEquals("17,700.00", state.value?.thndrMoney())
        assertEquals("7,080.00", state.quotePrice?.thndrMoney())
    }

    @Test
    fun theScreenEmitsTheRoutesOfItsActions() = runVmTest {
        val clock = TestClock()
        val vm = ThndrGoldViewModel(
            overviewOf(FakeThndrRepository(ledger), FakePriceRepository(k24Quote("7080")), clock),
            ValuesVisibility(),
        ).tracked()
        val effects = mutableListOf<InvestmentEffect>()
        CoroutineScope(dispatcher).launch { vm.effects.collect { effects += it } }
        runCurrent()
        vm.onIntent(ThndrGoldIntent.RecordTrade(sell = false))
        vm.onIntent(ThndrGoldIntent.RecordTrade(sell = true))
        vm.onIntent(ThndrGoldIntent.OpenTrade(ThndrGoldTradeId("b1")))
        vm.onIntent(ThndrGoldIntent.OpenCalculator)
        runCurrent()
        assertEquals(
            listOf<InvestmentEffect>(
                InvestmentEffect.Navigate(ThndrGoldTradeAddRoute(sell = false)),
                InvestmentEffect.Navigate(ThndrGoldTradeAddRoute(sell = true)),
                InvestmentEffect.Navigate(ThndrGoldTradeEditRoute("b1")),
                InvestmentEffect.Navigate(ThndrGoldCalculatorRoute),
            ),
            effects,
        )
    }

    @Test
    fun anEmptyLedgerShowsAZeroPositionWithoutABreakEven() = runVmTest {
        val clock = TestClock()
        val vm = ThndrGoldViewModel(
            overviewOf(FakeThndrRepository(), FakePriceRepository(k24Quote("7080")), clock),
            ValuesVisibility(),
        ).tracked()
        runCurrent()
        assertEquals(InvestmentPhase.Ready, vm.state.value.phase)
        assertTrue(vm.state.value.trades.isEmpty())
        assertNull(vm.state.value.breakEven)
    }
}
