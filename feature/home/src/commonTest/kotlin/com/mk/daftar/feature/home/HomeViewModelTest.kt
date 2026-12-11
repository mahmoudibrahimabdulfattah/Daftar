@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.mk.daftar.feature.home

import com.mk.daftar.core.domain.refresh.PriceRefreshStatus
import com.mk.daftar.core.domain.repository.ZakatTrackingState
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.usecase.CompleteFirstRunGuideUseCase
import com.mk.daftar.core.domain.usecase.FirstRunGuideState
import com.mk.daftar.core.domain.usecase.ObserveBanksUseCase
import com.mk.daftar.core.domain.usecase.ObserveFirstRunGuideUseCase
import com.mk.daftar.core.domain.usecase.ObserveNetWorthHistoryUseCase
import com.mk.daftar.core.domain.usecase.ObservePortfolioValuationUseCase
import com.mk.daftar.core.domain.usecase.ObserveSelectedQuotesUseCase
import com.mk.daftar.core.domain.usecase.ObserveZakatTrackingUseCase
import com.mk.daftar.core.domain.valuation.NetWorthRange
import com.mk.daftar.core.domain.valuation.NetWorthRangeStore
import com.mk.daftar.core.domain.valuation.NetWorthTrend
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import com.mk.daftar.core.model.ZakatYear
import com.mk.daftar.core.navigation.BankAddRoute
import com.mk.daftar.core.navigation.CashAddRoute
import com.mk.daftar.core.navigation.GoldAddRoute
import com.mk.daftar.core.navigation.GoldRoute
import com.mk.daftar.core.navigation.InvestmentAddRoute
import com.mk.daftar.core.navigation.TopLevelDestination
import com.mk.daftar.core.navigation.ZakatCalculatorRoute
import com.mk.daftar.core.navigation.ZakatHistoryRoute
import com.mk.daftar.core.navigation.ZakatYearRoute
import com.mk.daftar.core.ui.presentation.ValuesVisibility
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

class HomeViewModelTest {

    /**
     * Main has its own scheduler, so the view model's endless clock ticks never block the test's own completion. The
     * tests settle Main explicitly with [settle].
     */
    private val dispatcher = StandardTestDispatcher(TestCoroutineScheduler())

    private fun settle() = dispatcher.scheduler.runCurrent()

    /** The effects one intent emits. The collector is started first, because effects are consumed once. */
    private fun Rig.effectOf(intent: HomeIntent): List<HomeEffect> {
        val effects = mutableListOf<HomeEffect>()
        CoroutineScope(dispatcher).launch { effects += model.effects.first() }
        settle()
        model.onIntent(intent)
        settle()
        return effects
    }

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class Rig(
        val portfolio: FakePortfolio,
        val visibility: ValuesVisibility,
        val model: HomeViewModel,
        val guide: FakeFirstRunGuide,
        val history: FakeNetWorthHistory,
    )

    private fun rig(
        tracking: VaultRead<ZakatTrackingState> = VaultRead.Ready(1, ZakatTrackingState(null, emptyList())),
        rangeStore: NetWorthRangeStore = NetWorthRangeStore.None,
    ): Rig {
        val portfolio = FakePortfolio()
        val visibility = ValuesVisibility()
        val guide = FakeFirstRunGuide()
        val journal = FakeJournal()
        val history = FakeNetWorthHistory()
        val model = HomeViewModel(
            observePortfolio = ObservePortfolioValuationUseCase(
                session = portfolio.session as VaultSession,
                gold = portfolio.gold,
                banks = portfolio.banks,
                cash = portfolio.cash,
                investments = NoInvestments(portfolio.cash.observeAll()),
                thndrGold = NoThndrGold(portfolio.cash.observeAll()),
                prices = portfolio.prices,
                clock = FixedClock,
            ),
            observeQuotes = ObserveSelectedQuotesUseCase(portfolio.session, portfolio.prices, FixedClock),
            observeBanks = ObserveBanksUseCase(portfolio.banks),
            observeTracking = ObserveZakatTrackingUseCase(FakeZakatTracking(tracking)),
            observeDay = fixedZakatDay(LocalDate(2026, 10, 13)),
            observeHistory = ObserveNetWorthHistoryUseCase(
                session = portfolio.session,
                history = history,
                portfolio = ObservePortfolioValuationUseCase(
                    session = portfolio.session as VaultSession,
                    gold = portfolio.gold,
                    banks = portfolio.banks,
                    cash = portfolio.cash,
                    investments = NoInvestments(portfolio.cash.observeAll()),
                    thndrGold = NoThndrGold(portfolio.cash.observeAll()),
                    prices = portfolio.prices,
                    clock = FixedClock,
                ),
                clock = FixedClock,
                zone = { TimeZone.UTC },
            ),
            visibility = visibility,
            refresh = portfolio.refresh,
            observeFirstRun = ObserveFirstRunGuideUseCase(
                session = portfolio.session,
                gold = portfolio.gold,
                banks = portfolio.banks,
                cash = portfolio.cash,
                investments = NoInvestments(portfolio.cash.observeAll()),
                thndrGold = NoThndrGold(portfolio.cash.observeAll()),
                journal = journal,
                zakatYears = FakeZakatTracking(tracking),
                guide = guide,
            ),
            completeFirstRun = CompleteFirstRunGuideUseCase(guide),
            rangeStore = rangeStore,
        )
        return Rig(portfolio, visibility, model, guide, history)
    }

    /** An open vault with no record of any kind. */
    private fun Rig.openEmptyVault() {
        portfolio.gold.data.value = VaultRead.Ready(1, emptyList())
        portfolio.banks.banks.value = VaultRead.Ready(1, emptyList())
        portfolio.banks.accounts.value = VaultRead.Ready(1, emptyList())
        portfolio.cash.data.value = VaultRead.Ready(1, emptyList())
        portfolio.prices.quotes.value = VaultRead.Ready(1, readySnapshot())
        portfolio.session.set(VaultSessionState.Open(1))
        settle()
    }

    @Test
    fun readyValuesAppearOnceTheSessionOpens() {
        val rig = rig()
        rig.portfolio.load(1)
        assertIs<HomeLoad.Loading>(rig.model.state.value.load, "nothing shows before a session opens")
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()
        val ready = assertIs<HomeLoad.Ready>(rig.model.state.value.load)
        assertEquals("1076212.74", ready.figures.total!!.toPlainString())
    }

    private fun dayPoint(daysAgo: Int, total: String) = NetWorthPoint(
        bucket = NetWorthBucket.DAY,
        bucketStart = FIXTURE_NOW - kotlin.time.Duration.parse("${daysAgo * 24}h"),
        total = Decimal.parseCanonical(total),
        recordedAt = FIXTURE_NOW - kotlin.time.Duration.parse("${daysAgo * 24}h"),
    )

    private fun Rig.openWithHistory() {
        portfolio.load(1)
        history.points.value = VaultRead.Ready(1, listOf(dayPoint(3, "1000000"), dayPoint(2, "1010000")))
        portfolio.session.set(VaultSessionState.Open(1))
        settle()
    }

    @Test
    fun theChartStartsOnTheDayWhenNoRangeWasChosen() {
        val rig = rig()
        rig.openWithHistory()
        assertEquals(NetWorthRange.DAY, rig.model.state.value.range)
    }

    @Test
    fun theChartOpensOnTheRememberedRangeAndEndsAtTheLiveTotal() {
        val rig = rig(rangeStore = MemoryRangeStore(NetWorthRange.MONTH))
        rig.openWithHistory()
        val state = rig.model.state.value
        assertEquals(NetWorthRange.MONTH, state.range)
        val series = assertIs<com.mk.daftar.core.domain.valuation.NetWorthSeries>(state.chartSeries)
        assertEquals(NetWorthTrend.UP, series.trend)
        assertEquals("1076212.74", series.points.last().total.toPlainString())
    }

    @Test
    fun choosingARangeRemembersIt() {
        val store = MemoryRangeStore(null)
        val rig = rig(rangeStore = store)
        rig.openWithHistory()
        rig.model.onIntent(HomeIntent.SelectRange(NetWorthRange.YEAR))
        settle()
        assertEquals(NetWorthRange.YEAR, store.saved)
    }

    private class MemoryRangeStore(var saved: NetWorthRange?) : NetWorthRangeStore {
        override suspend fun range(): NetWorthRange? = saved

        override suspend fun setRange(range: NetWorthRange) {
            saved = range
        }
    }

    @Test
    fun switchingTheRangeResubscribesAndNeverShowsTheOldRangeAsTheNewOne() {
        val rig = rig()
        rig.openWithHistory()
        rig.model.onIntent(HomeIntent.SelectRange(NetWorthRange.MONTH))
        settle()
        rig.model.onIntent(HomeIntent.SelectRange(NetWorthRange.DAY))
        assertEquals(NetWorthRange.DAY, rig.model.state.value.range)
        assertEquals(null, rig.model.state.value.chartSeries, "the month's series is not the day's until it arrives")
        settle()
        val series = assertIs<com.mk.daftar.core.domain.valuation.NetWorthSeries>(rig.model.state.value.chartSeries)
        assertEquals(NetWorthRange.DAY, series.range)
        // Day points are hourly: the two daily points do not belong to it, so only the live total remains.
        assertEquals(NetWorthTrend.SINGLE, series.trend)
    }

    @Test
    fun hidingValuesKeepsTheSeriesAndTheRangeForTheMaskedPresentation() {
        val rig = rig()
        rig.openWithHistory()
        rig.model.onIntent(HomeIntent.SelectRange(NetWorthRange.WEEK))
        settle()
        rig.model.onIntent(HomeIntent.ToggleValues)
        settle()
        val state = rig.model.state.value
        assertTrue(state.valuesHidden)
        assertEquals(NetWorthRange.WEEK, state.range)
        assertIs<com.mk.daftar.core.domain.valuation.NetWorthSeries>(state.chartSeries)
    }

    @Test
    fun lockingClearsTheSeries() {
        val rig = rig()
        rig.openWithHistory()
        rig.portfolio.session.set(VaultSessionState.Locked)
        settle()
        assertEquals(null, rig.model.state.value.chartSeries)
    }

    @Test
    fun togglingMaskingHidesValuesWithoutDroppingThem() {
        val rig = rig()
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        rig.model.onIntent(HomeIntent.ToggleValues)
        settle()
        assertTrue(rig.model.state.value.valuesHidden)
        assertFalse(rig.visibility.visible.value)
        assertIs<HomeLoad.Ready>(rig.model.state.value.load, "masking keeps the figures for the masked presentation")

        rig.model.onIntent(HomeIntent.ToggleValues)
        settle()
        assertFalse(rig.model.state.value.valuesHidden)
    }

    @Test
    fun aNewGenerationNeverShowsTheOldGenerationsValues() {
        val rig = rig()
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()
        assertIs<HomeLoad.Ready>(rig.model.state.value.load)

        // The records still belong to generation 1 while generation 2 is open: no mixed state may be shown.
        rig.portfolio.session.set(VaultSessionState.Open(2))
        settle()
        assertEquals(HomeLoad.Loading, rig.model.state.value.load)
    }

    @Test
    fun lockingShowsNoValuesAndNoRefreshState() {
        val rig = rig()
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()
        rig.portfolio.refresh.current.value = PriceRefreshStatus.Refreshing(1)
        settle()
        assertTrue(rig.model.state.value.refreshing)

        rig.portfolio.session.set(VaultSessionState.Locked)
        settle()
        assertEquals(HomeLoad.Loading, rig.model.state.value.load)
        assertFalse(rig.model.state.value.refreshing)
    }

    @Test
    fun refreshIntentOnlyForwardsToTheController() {
        val rig = rig()
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        rig.model.onIntent(HomeIntent.Refresh)
        rig.model.onIntent(HomeIntent.Refresh)
        assertEquals(2, rig.portfolio.refresh.refreshCalls, "each tap is forwarded; coalescing lives in the controller")
    }

    @Test
    fun openingACategoryEmitsItsRoute() {
        val rig = rig()
        val effects = mutableListOf<HomeEffect>()
        CoroutineScope(dispatcher).launch { effects += rig.model.effects.first() }
        settle()
        rig.model.onIntent(HomeIntent.OpenCategory(HomeCategory.GOLD))
        settle()
        assertEquals(listOf<HomeEffect>(HomeEffect.Open(GoldRoute)), effects)
    }

    @Test
    fun aNeutralZakatEntryOpensTheCalculatorWhenNothingIsDue() {
        val rig = rig(VaultRead.Ready(1, ZakatTrackingState(1448, listOf(ZakatYear.unchecked(1448)))))
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()
        assertTrue(rig.model.state.value.zakatDue.isEmpty(), "2027-02-08 is still upcoming on 2026-10-13")

        assertEquals(
            listOf<HomeEffect>(HomeEffect.Open(ZakatCalculatorRoute)),
            rig.effectOf(HomeIntent.OpenZakatCalculator),
        )
    }

    @Test
    fun aSingleDueYearShowsItsOwnReview() {
        val rig = rig(VaultRead.Ready(1, ZakatTrackingState(1447, listOf(ZakatYear.unchecked(1447)))))
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        assertEquals(listOf(ZakatDueYear(1447, 2026)), rig.model.state.value.zakatDue)
        assertEquals(
            listOf<HomeEffect>(HomeEffect.Open(ZakatYearRoute(1447))),
            rig.effectOf(HomeIntent.OpenZakatReview),
        )
    }

    @Test
    fun severalDueYearsOpenTheHistoryOldestFirst() {
        val rig = rig(
            VaultRead.Ready(
                1,
                ZakatTrackingState(1446, listOf(ZakatYear.unchecked(1446), ZakatYear.unchecked(1447))),
            ),
        )
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        assertEquals(listOf(1446, 1447), rig.model.state.value.zakatDue.map { it.hijriYear })
        assertEquals(listOf<HomeEffect>(HomeEffect.Open(ZakatHistoryRoute)), rig.effectOf(HomeIntent.OpenZakatReview))
    }

    @Test
    fun aPaidYearIsNeverAReminder() {
        val paid = ZakatYear(1447, paid = true, markedAt = FIXTURE_NOW, overrideDays = 0, userAdjusted = false)
        val rig = rig(VaultRead.Ready(1, ZakatTrackingState(1447, listOf(paid))))
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        assertTrue(rig.model.state.value.zakatDue.isEmpty())
    }

    @Test
    fun anEmptyVaultThatNeverDismissedTheGuideShowsIt() {
        val rig = rig()
        rig.openEmptyVault()

        assertEquals(FirstRunGuideState.Pending, rig.model.state.value.firstRun)
        assertEquals(0, rig.guide.marks, "an empty vault is not completed by being shown")
    }

    @Test
    fun theGuideStaysHiddenWhileReadsAreUnsettled() {
        val rig = rig()
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        assertEquals(FirstRunGuideState.Unknown, rig.model.state.value.firstRun)
    }

    @Test
    fun aDismissedEmptyVaultShowsThePlainEmptyStateInstead() {
        val rig = rig()
        rig.guide.done.value = true
        rig.openEmptyVault()

        assertEquals(FirstRunGuideState.Dismissed, rig.model.state.value.firstRun)
    }

    @Test
    fun anyRecordHidesTheGuideAndCompletesItOnce() {
        val rig = rig()
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        assertEquals(FirstRunGuideState.HasRecords(doneRecorded = true), rig.model.state.value.firstRun)
        assertEquals(1, rig.guide.marks)
    }

    @Test
    fun aRecordThatAlreadyCompletedTheGuideWritesNothingMore() {
        val rig = rig()
        rig.guide.done.value = true
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()

        assertEquals(FirstRunGuideState.HasRecords(doneRecorded = true), rig.model.state.value.firstRun)
        assertEquals(0, rig.guide.marks)
    }

    @Test
    fun emptyingTheVaultAfterRecordsDoesNotBringTheGuideBack() {
        val rig = rig()
        rig.portfolio.load(1)
        rig.portfolio.session.set(VaultSessionState.Open(1))
        settle()
        rig.openEmptyVault()

        assertEquals(FirstRunGuideState.Dismissed, rig.model.state.value.firstRun)
    }

    @Test
    fun hidingTheGuideMarksItDoneForThisVault() {
        val rig = rig()
        rig.openEmptyVault()
        rig.model.onIntent(HomeIntent.DismissFirstRunGuide)
        settle()

        assertEquals(1, rig.guide.marks)
        assertEquals(FirstRunGuideState.Dismissed, rig.model.state.value.firstRun)
    }

    @Test
    fun eachGuideEntryOpensItsExistingAddFlow() {
        val rig = rig()
        rig.openEmptyVault()

        assertEquals(
            listOf<HomeEffect>(HomeEffect.Open(GoldAddRoute)),
            rig.effectOf(HomeIntent.OpenFirstRunEntry(FirstRunEntry.GOLD)),
        )
        assertEquals(
            listOf<HomeEffect>(HomeEffect.Open(BankAddRoute)),
            rig.effectOf(HomeIntent.OpenFirstRunEntry(FirstRunEntry.BANK)),
        )
        assertEquals(
            listOf<HomeEffect>(HomeEffect.Open(CashAddRoute)),
            rig.effectOf(HomeIntent.OpenFirstRunEntry(FirstRunEntry.CASH)),
        )
        assertEquals(
            listOf<HomeEffect>(HomeEffect.Open(InvestmentAddRoute)),
            rig.effectOf(HomeIntent.OpenFirstRunEntry(FirstRunEntry.INVESTMENT)),
        )
    }
}
