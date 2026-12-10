package com.mk.daftar.feature.gold.thndr

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.thndr.SaleComparison
import com.mk.daftar.core.domain.usecase.CreateThndrGoldTradeUseCase
import com.mk.daftar.core.domain.usecase.DeleteThndrGoldTradeUseCase
import com.mk.daftar.core.domain.usecase.UpdateThndrGoldTradeUseCase
import com.mk.daftar.core.model.GoldTradeKind.BUY
import com.mk.daftar.core.model.GoldTradeKind.SELL
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.core.ui.presentation.ValuesVisibility
import com.mk.daftar.feature.gold.GoldAction
import com.mk.daftar.feature.gold.GoldEffect
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.editor.GoldConfirmation
import com.mk.daftar.feature.gold.testing.FakePriceRepository
import com.mk.daftar.feature.gold.testing.FakeThndrRepository
import com.mk.daftar.feature.gold.testing.TestClock
import com.mk.daftar.feature.gold.testing.dec
import com.mk.daftar.feature.gold.testing.overviewOf
import com.mk.daftar.feature.gold.testing.thndrTrade
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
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
import kotlinx.datetime.LocalDate

@OptIn(ExperimentalCoroutinesApi::class)
class ThndrTradeViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Rig(
        val repository: FakeThndrRepository,
        val visibility: ValuesVisibility,
        val viewModel: ThndrTradeViewModel,
        val effects: MutableList<GoldEffect>,
    ) {
        val state get() = viewModel.state.value
    }

    // 2 g bought at 6,836 with a 1.5% fee, then 1.5 g sold: 0.5 g is left.
    private val ledger = listOf(
        thndrTrade("b", BUY, "2026-10-01", "6836", "2", "1.5"),
        thndrTrade("s", SELL, "2026-10-05", "7000", "1.5"),
    )

    private fun TestScope.rig(target: ThndrTradeTarget, trades: List<ThndrGoldTrade> = ledger): Rig {
        val repository = FakeThndrRepository(trades)
        val clock = TestClock()
        val visibility = ValuesVisibility()
        val viewModel = ThndrTradeViewModel(
            target = target,
            observeOverview = overviewOf(repository, FakePriceRepository(), clock),
            createTrade = CreateThndrGoldTradeUseCase(repository),
            updateTrade = UpdateThndrGoldTradeUseCase(repository),
            deleteTrade = DeleteThndrGoldTradeUseCase(repository),
            visibility = visibility,
            clock = clock,
        ).tracked()
        val effects = mutableListOf<GoldEffect>()
        CoroutineScope(dispatcher).launch { viewModel.effects.collect { effects += it } }
        runCurrent()
        return Rig(repository, visibility, viewModel, effects)
    }

    private fun TestScope.fill(rig: Rig, price: String, grams: String, fee: String? = null) {
        rig.viewModel.onIntent(ThndrTradeIntent.PriceChanged(price))
        rig.viewModel.onIntent(ThndrTradeIntent.GramsChanged(grams))
        if (fee != null) rig.viewModel.onIntent(ThndrTradeIntent.FeeChanged(fee))
        runCurrent()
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
    fun aNewPurchaseStartsWithTheBuyFeeAndTodayInCairo() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = false))
        assertEquals(BUY, rig.state.kind)
        assertEquals("1.5", rig.state.draft.feeText)
        assertEquals(LocalDate.parse("2026-10-12"), rig.state.draft.date)
        assertFalse(rig.state.canSave)
        assertFalse(rig.state.dirty)
    }

    @Test
    fun aNewSaleStartsWithNoFee() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = true))
        assertEquals(SELL, rig.state.kind)
        assertEquals("0", rig.state.draft.feeText)
    }

    @Test
    fun aPurchaseShowsItsResultsOnEveryKeystrokeFromArabicDigitsToo() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = false), trades = emptyList())
        fill(rig, price = "٦٨٣٦", grams = "2")
        val cost = assertNotNull(rig.state.purchase)
        assertEquals("13,672.00", cost.valueBeforeFee.thndrMoney())
        assertEquals("205.08", cost.fee.thndrMoney())
        assertEquals("13,877.08", cost.totalPaid.thndrMoney())
        assertEquals("6,938.54", cost.effectiveCostPerGram.thndrMoney())
        assertTrue(rig.state.canSave)
        assertTrue(rig.state.dirty)

        rig.viewModel.onIntent(ThndrTradeIntent.GramsChanged("2.00001"))
        assertNull(rig.state.purchase)
        assertTrue(rig.state.gramsInvalid)
        assertFalse(rig.state.canSave)
    }

    @Test
    fun aSalePreviewsAgainstWhatIsHeld() = runVmTest {
        // Without the old sale: 2 g at an average 6,938.54.
        val rig = rig(ThndrTradeTarget.New(sell = true), trades = ledger.take(1))
        fill(rig, price = "7000", grams = "1")
        assertEquals(dec("2"), rig.state.heldGrams)
        assertEquals("6,938.54", rig.state.others?.averageCostPerGram?.thndrMoney())
        val sale = assertNotNull(rig.state.sale)
        assertEquals("7,000.00", sale.proceeds.thndrMoney())
        assertEquals("6,938.54", sale.costOfSold.thndrMoney())
        assertEquals("+61.46", sale.netProfit.thndrSignedMoney())
        assertEquals("+0.89", sale.profitPercent?.thndrSignedPercent())
        assertTrue(rig.state.canSave)
    }

    @Test
    fun aSaleOfMoreThanIsHeldIsAnErrorAndCannotBeSaved() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = true), trades = ledger.take(1))
        fill(rig, price = "7000", grams = "2.0001")
        assertTrue(rig.state.oversold)
        assertNull(rig.state.sale)
        assertFalse(rig.state.canSave)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertTrue(rig.repository.createdInputs.isEmpty())
    }

    @Test
    fun editingASaleLeavesItOutOfTheHoldings() = runVmTest {
        val rig = rig(ThndrTradeTarget.Existing("s"))
        // The ledger holds 0.5 g with the sale, but 2 g without it.
        assertEquals(SELL, rig.state.kind)
        assertEquals(dec("2"), rig.state.heldGrams)
        assertEquals("1.5", rig.state.draft.gramsText)
        rig.viewModel.onIntent(ThndrTradeIntent.GramsChanged("2"))
        runCurrent()
        assertFalse(rig.state.oversold)
        rig.viewModel.onIntent(ThndrTradeIntent.GramsChanged("2.5"))
        assertTrue(rig.state.oversold)
    }

    @Test
    fun savingAPurchaseWritesItAndCompletes() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = false), trades = emptyList())
        fill(rig, price = "6,836", grams = "2")
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        val input = rig.repository.createdInputs.single()
        assertEquals(BUY, input.kind)
        assertEquals(dec("6836"), input.pricePerGram)
        assertEquals(dec("2"), input.grams)
        assertEquals(dec("1.5"), input.feePercent)
        assertEquals(LocalDate.parse("2026-10-12"), input.tradedOn)
        assertTrue(rig.state.completed)
        assertEquals(listOf<GoldEffect>(GoldEffect.Completed), rig.effects)
    }

    @Test
    fun aFutureDateIsRefused() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = false))
        rig.viewModel.onIntent(ThndrTradeIntent.DateChosen(LocalDate.parse("2026-10-13")))
        assertTrue(rig.state.dateInvalid)
        assertEquals(LocalDate.parse("2026-10-12"), rig.state.draft.date)
        rig.viewModel.onIntent(ThndrTradeIntent.DateChosen(LocalDate.parse("2026-10-10")))
        assertFalse(rig.state.dateInvalid)
        assertEquals(LocalDate.parse("2026-10-10"), rig.state.draft.date)
    }

    @Test
    fun anEditThatBreaksALaterSaleIsRefusedAndKeepsTheDraft() = runVmTest {
        val rig = rig(ThndrTradeTarget.Existing("b"))
        rig.viewModel.onIntent(ThndrTradeIntent.GramsChanged("1"))
        runCurrent()
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        val failure = assertNotNull(rig.state.failure)
        assertEquals(StorageError.InvalidInput, failure.error)
        assertEquals(GoldAction.Save, failure.action)
        assertFalse(rig.state.completed)
        assertEquals("1", rig.state.draft.gramsText)
    }

    @Test
    fun deletingAPurchaseThatALaterSaleNeedsIsRefusedButASaleCanBeDeleted() = runVmTest {
        val rig = rig(ThndrTradeTarget.Existing("b"))
        rig.viewModel.onIntent(ThndrTradeIntent.RequestDelete)
        rig.viewModel.onIntent(ThndrTradeIntent.ConfirmDelete)
        runCurrent()
        assertEquals(StorageError.InvalidInput, rig.state.failure?.error)
        assertEquals(GoldAction.Delete, rig.state.failure?.action)
        assertEquals(2, rig.repository.current.size)

        val sale = rig(ThndrTradeTarget.Existing("s"))
        sale.viewModel.onIntent(ThndrTradeIntent.RequestDelete)
        assertEquals(GoldConfirmation.Delete, sale.state.confirmation)
        sale.viewModel.onIntent(ThndrTradeIntent.ConfirmDelete)
        runCurrent()
        assertTrue(sale.state.completed)
        assertEquals(listOf("b"), sale.repository.current.map { it.value.id.value })
    }

    @Test
    fun leavingADirtyDraftAsksFirstAndDiscardingResetsIt() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = false), trades = emptyList())
        var left: Boolean? = null
        rig.viewModel.onLeaveRequested { left = it }
        assertEquals(false, left)

        left = null
        fill(rig, price = "6836", grams = "2")
        rig.viewModel.onLeaveRequested { left = it }
        assertNull(left)
        assertEquals(GoldConfirmation.Discard, rig.state.confirmation)
        rig.viewModel.onIntent(ThndrTradeIntent.ConfirmDiscard)
        assertEquals(true, left)
        assertEquals("", rig.state.draft.priceText)
        assertFalse(rig.state.dirty)
    }

    @Test
    fun aChangeUnderUnsavedEditsIsAConflictNotAMerge() = runVmTest {
        val rig = rig(ThndrTradeTarget.Existing("b"))
        rig.viewModel.onIntent(ThndrTradeIntent.GramsChanged("3"))
        rig.repository.externalGrams("b", "2.5")
        runCurrent()
        assertTrue(rig.state.conflict)
        assertEquals("3", rig.state.draft.gramsText)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertFalse(rig.state.completed)
    }

    @Test
    fun aMissingTradeShowsTheMissingState() = runVmTest {
        val rig = rig(ThndrTradeTarget.Existing("nope"))
        assertEquals(GoldPhase.Missing, rig.state.phase)
    }

    // Three buys (20 Sep, 1 Oct, 8 Oct, 1 g each at 1.5%) and room to sell; the clock reads 12 Oct.
    private val buys = listOf(
        thndrTrade("a", BUY, "2026-09-20", "6000", "1", "1.5"),
        thndrTrade("b", BUY, "2026-10-01", "6500", "1", "1.5"),
        thndrTrade("c", BUY, "2026-10-08", "7000", "1", "1.5"),
    )

    private fun ids(rig: Rig) = rig.state.eligibleBuys.map { it.id.value }

    @Test
    fun aNewSaleDefaultsToTheLatestEligibleBuyAndFollowsTheDateUntilAPick() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = true), trades = buys)
        assertEquals(listOf("c", "b", "a"), ids(rig))
        assertEquals("c", rig.state.compareBuy?.id?.value)
        assertNull(rig.state.draft.pickedBuyId)
        rig.viewModel.onIntent(ThndrTradeIntent.DateChosen(LocalDate.parse("2026-10-05")))
        assertEquals(listOf("b", "a"), ids(rig))
        assertEquals("b", rig.state.compareBuy?.id?.value)
        assertFalse(rig.state.compareInvalid)
    }

    @Test
    fun aManualPickIsKeptWhileEligibleAndBlocksSavingOnceItIsNot() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = true), trades = buys)
        fill(rig, price = "7000", grams = "1")
        rig.viewModel.onIntent(ThndrTradeIntent.CompareBuyChosen(ThndrGoldTradeId("b")))
        rig.viewModel.onIntent(ThndrTradeIntent.DateChosen(LocalDate.parse("2026-10-10")))
        assertEquals("b", rig.state.compareBuy?.id?.value)
        assertTrue(rig.state.canSave)

        rig.viewModel.onIntent(ThndrTradeIntent.DateChosen(LocalDate.parse("2026-09-25")))
        assertTrue(rig.state.compareInvalid)
        assertNull(rig.state.compareBuy)
        assertFalse(rig.state.canSave)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertTrue(rig.repository.createdInputs.isEmpty())

        // A buy dated after the sale is not accepted as a choice; an eligible one clears the block.
        rig.viewModel.onIntent(ThndrTradeIntent.CompareBuyChosen(ThndrGoldTradeId("c")))
        assertTrue(rig.state.compareInvalid)
        rig.viewModel.onIntent(ThndrTradeIntent.CompareBuyChosen(ThndrGoldTradeId("a")))
        assertFalse(rig.state.compareInvalid)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertEquals(ThndrGoldTradeId("a"), rig.repository.createdInputs.single().compareBuyId)
    }

    @Test
    fun aSaleSavesTheDefaultBuyAndTheComparisonIsExact() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = true), trades = buys)
        fill(rig, price = "7000", grams = "1")
        // Buy c costs 7000 + 1.5% = 7105 a gram, so selling 1 g at 7000 compares at -105; the average cost differs.
        val comparison = assertNotNull(rig.state.comparison) as SaleComparison.Result
        assertEquals("c", comparison.buy.id.value)
        assertEquals("−105.00", comparison.amount.thndrSignedMoney())
        assertEquals("+402.50", rig.state.sale?.netProfit?.thndrSignedMoney())
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertEquals(ThndrGoldTradeId("c"), rig.repository.createdInputs.single().compareBuyId)
    }

    @Test
    fun aSaleWithNoBuyOnOrBeforeItsDateShowsTheEmptyStateAndSavesNull() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = true), trades = buys)
        fill(rig, price = "7000", grams = "1")
        rig.viewModel.onIntent(ThndrTradeIntent.DateChosen(LocalDate.parse("2026-09-10")))
        assertTrue(rig.state.compareEmpty)
        assertFalse(rig.state.compareInvalid)
        // The ledger would oversell on that date only if the repository said so; the fake checks the whole ledger.
        assertTrue(rig.state.canSave)
        assertEquals(SaleComparison.Unavailable, rig.state.comparison)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertNull(rig.repository.createdInputs.single().compareBuyId)
    }

    @Test
    fun editingALegacySaleShowsTheDefaultPreselectedAndSavingStoresIt() = runVmTest {
        val rig = rig(ThndrTradeTarget.Existing("s"), trades = buys + thndrTrade("s", SELL, "2026-10-09", "7200", "1"))
        assertNull(rig.state.draft.pickedBuyId)
        assertEquals("c", rig.state.compareBuy?.id?.value)
        assertFalse(rig.state.dirty)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        val saved = rig.repository.current.single { it.value.id.value == "s" }.value
        assertEquals(ThndrGoldTradeId("c"), saved.compareBuyId)
    }

    @Test
    fun editingASaleWhoseChosenBuyWasDeletedRequiresAnotherChoice() = runVmTest {
        val sale = thndrTrade("s", SELL, "2026-10-09", "7200", "1", compareBuyId = "gone")
        val rig = rig(ThndrTradeTarget.Existing("s"), trades = buys + sale)
        assertEquals("gone", rig.state.draft.pickedBuyId)
        assertTrue(rig.state.compareInvalid)
        assertFalse(rig.state.canSave)
        rig.viewModel.onIntent(ThndrTradeIntent.CompareBuyChosen(ThndrGoldTradeId("b")))
        assertTrue(rig.state.canSave)
    }

    @Test
    fun aPurchaseNeverCarriesAComparisonBuy() = runVmTest {
        val rig = rig(ThndrTradeTarget.New(sell = false), trades = buys)
        fill(rig, price = "7000", grams = "1")
        assertTrue(rig.state.eligibleBuys.isEmpty())
        assertNull(rig.state.compareBuy)
        rig.viewModel.onIntent(ThndrTradeIntent.Save)
        runCurrent()
        assertNull(rig.repository.createdInputs.single().compareBuyId)
    }
}
