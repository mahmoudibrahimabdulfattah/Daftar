package com.mk.daftar.feature.gold.thndr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.domain.thndr.SaleComparison
import com.mk.daftar.core.model.GoldTradeKind.BUY
import com.mk.daftar.core.model.GoldTradeKind.SELL
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.core.navigation.ThndrGoldCalculatorRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeAddRoute
import com.mk.daftar.core.navigation.ThndrGoldTradeEditRoute
import com.mk.daftar.core.ui.presentation.ValuesVisibility
import com.mk.daftar.feature.gold.GoldEffect
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.testing.FakePriceRepository
import com.mk.daftar.feature.gold.testing.FakeThndrRepository
import com.mk.daftar.feature.gold.testing.TestClock
import com.mk.daftar.feature.gold.testing.dec
import com.mk.daftar.feature.gold.testing.k24Quote
import com.mk.daftar.feature.gold.testing.overviewOf
import com.mk.daftar.feature.gold.testing.thndrTrade
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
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
 * The Thndr gold screen. The overview use case keeps a re-evaluation ticker, so these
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
    fun theScreenShowsBreakEvenCostRealizedProfitAndTheLedgerNewestFirst() = runVmTest {
        val clock = TestClock()
        val vm = ThndrGoldViewModel(
            overviewOf(FakeThndrRepository(ledger), FakePriceRepository(k24Quote("7080")), clock),
            ValuesVisibility(),
        ).tracked()
        runCurrent()
        val state = vm.state.value
        assertEquals(GoldPhase.Ready, state.phase)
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
    fun eachSaleRowCarriesItsAverageCostResultAndItsComparisonWithoutChangingTheTotals() = runVmTest {
        val withSales = ledger + listOf(
            thndrTrade("s2", SELL, "2026-10-06", "7000", "0.5", compareBuyId = "gone"),
            thndrTrade("s3", SELL, "2026-10-07", "7100", "0.5", compareBuyId = "b1"),
        )
        val vm = ThndrGoldViewModel(
            overviewOf(FakeThndrRepository(withSales), FakePriceRepository(k24Quote("7080")), TestClock()),
            ValuesVisibility(),
        ).tracked()
        runCurrent()
        val rows = vm.state.value.trades.associateBy { it.id.value }
        // s1 was saved before the feature: it compares with the latest buy on or before 5 Oct, b2 (7,054.25 a gram).
        val legacy = assertIs<SaleComparison.Result>(rows.getValue("s1").comparison)
        assertEquals("b2", legacy.buy.id.value)
        assertEquals("−54.25", legacy.amount.thndrSignedMoney())
        assertEquals("+11.87", rows.getValue("s1").profit?.thndrSignedMoney())
        assertEquals(SaleComparison.Unavailable, rows.getValue("s2").comparison)
        // b1 costs 6,938.54 a gram: 7,100 x 0.5 - 0.5 x 6,938.54 = 80.73.
        val picked = assertIs<SaleComparison.Result>(rows.getValue("s3").comparison)
        assertEquals("b1", picked.buy.id.value)
        assertEquals("+80.73", picked.amount.thndrSignedMoney())
        assertNull(rows.getValue("b1").comparison)
        // The summary stays average-only: the realized profit is the sum of the three average-cost results.
        val averageSum = vm.state.value.trades.mapNotNull { it.profit }.reduce { a, b -> a + b }
        assertEquals(averageSum, vm.state.value.realizedProfit)
    }

    @Test
    fun theScreenEmitsTheRoutesOfItsActions() = runVmTest {
        val clock = TestClock()
        val vm = ThndrGoldViewModel(
            overviewOf(FakeThndrRepository(ledger), FakePriceRepository(k24Quote("7080")), clock),
            ValuesVisibility(),
        ).tracked()
        val effects = mutableListOf<GoldEffect>()
        CoroutineScope(dispatcher).launch { vm.effects.collect { effects += it } }
        runCurrent()
        vm.onIntent(ThndrGoldIntent.RecordTrade(sell = false))
        vm.onIntent(ThndrGoldIntent.RecordTrade(sell = true))
        vm.onIntent(ThndrGoldIntent.OpenTrade(ThndrGoldTradeId("b1")))
        vm.onIntent(ThndrGoldIntent.OpenCalculator)
        runCurrent()
        assertEquals(
            listOf<GoldEffect>(
                GoldEffect.Navigate(ThndrGoldTradeAddRoute(sell = false)),
                GoldEffect.Navigate(ThndrGoldTradeAddRoute(sell = true)),
                GoldEffect.Navigate(ThndrGoldTradeEditRoute("b1")),
                GoldEffect.Navigate(ThndrGoldCalculatorRoute),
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
        assertEquals(GoldPhase.Ready, vm.state.value.phase)
        assertTrue(vm.state.value.trades.isEmpty())
        assertNull(vm.state.value.breakEven)
    }
}
