@file:OptIn(ExperimentalCoroutinesApi::class)

package com.mk.daftar.core.domain.usecase

import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.testing.FakeBankRepository
import com.mk.daftar.core.domain.testing.FakeCashRepository
import com.mk.daftar.core.domain.testing.FakeClock
import com.mk.daftar.core.domain.testing.FakeGoldRepository
import com.mk.daftar.core.domain.testing.FakeInvestmentRepository
import com.mk.daftar.core.domain.testing.FakeNetWorthHistoryRepository
import com.mk.daftar.core.domain.testing.FakePriceRepository
import com.mk.daftar.core.domain.testing.FakeSession
import com.mk.daftar.core.domain.testing.FakeThndrGoldRepository
import com.mk.daftar.core.domain.testing.NOW
import com.mk.daftar.core.domain.testing.USD_EGP
import com.mk.daftar.core.domain.testing.dec
import com.mk.daftar.core.domain.testing.designInput
import com.mk.daftar.core.domain.testing.remote
import com.mk.daftar.core.domain.testing.sell
import com.mk.daftar.core.domain.testing.snapshot
import com.mk.daftar.core.domain.valuation.NetWorthRange
import com.mk.daftar.core.domain.valuation.NetWorthSeries
import com.mk.daftar.core.domain.valuation.NetWorthTrend
import com.mk.daftar.core.model.GoldKarat
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

class ObserveNetWorthHistoryTest {
    private val session = FakeSession()
    private val clock = FakeClock(NOW)
    private val history = FakeNetWorthHistoryRepository()
    private val gold = FakeGoldRepository()
    private val banks = FakeBankRepository()
    private val cash = FakeCashRepository()
    private val investments = FakeInvestmentRepository()
    private val thndr = FakeThndrGoldRepository()
    private val prices = FakePriceRepository()

    private val useCase = ObserveNetWorthHistoryUseCase(
        session,
        history,
        ObservePortfolioValuationUseCase(session, gold, banks, cash, investments, thndr, prices, clock),
        clock,
        zone = { TimeZone.UTC },
    )

    private fun valued() {
        val input = designInput()
        gold.holdings.value = VaultRead.Ready(1, input.gold.map { Stored(it, 1L) })
        banks.accounts.value = VaultRead.Ready(1, input.bankAccounts.map { Stored(it, 1L) })
        cash.balances.value = VaultRead.Ready(1, input.cash.map { Stored(it, 1L) })
        investments.investments.value = VaultRead.Ready(1, input.investments.map { Stored(it, 1L) })
        thndr.trades.value = VaultRead.Ready(1, emptyList())
        prices.quotes.value = VaultRead.Ready(
            1,
            snapshot(
                remote = listOf(
                    remote(sell(GoldKarat.K21), "6185", NOW),
                    remote(sell(GoldKarat.K18), "5301", NOW),
                    remote(USD_EGP, "48.50", NOW),
                ),
            ),
        )
    }

    private fun <T> TestScope.collect(flow: Flow<T>): MutableList<T> {
        val values = mutableListOf<T>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { flow.collect { values += it } }
        return values
    }

    private fun stored(total: String) = NetWorthPoint(NetWorthBucket.HOUR, NOW - 2.hours, dec(total), NOW - 2.hours)

    @Test
    fun theSeriesEndsAtTheLivePortfolioTotal() = runTest {
        valued()
        history.points.value = VaultRead.Ready(1, listOf(stored("1000000")))
        val values = collect(useCase(NetWorthRange.DAY))
        runCurrent()
        val series: NetWorthSeries = assertIs<VaultRead.Ready<NetWorthSeries>>(values.last()).value
        assertEquals(dec("1076212.74"), series.points.last().total)
        assertEquals(dec("76212.74"), series.change)
        assertEquals(NetWorthTrend.UP, series.trend)
    }

    @Test
    fun anIncompleteValuationShowsTheStoredPointsOnly() = runTest {
        history.points.value = VaultRead.Ready(1, listOf(stored("5"), stored("6").copy(bucketStart = NOW - 1.hours)))
        val values = collect(useCase(NetWorthRange.DAY))
        runCurrent()
        val series = assertIs<VaultRead.Ready<NetWorthSeries>>(values.last()).value
        assertEquals(listOf("5", "6"), series.points.map { it.total.toPlainString() })
    }

    @Test
    fun loadingAndLockedHistoryAreNeverAnEmptySeries() = runTest {
        val values = collect(useCase(NetWorthRange.WEEK))
        runCurrent()
        assertEquals(VaultRead.Loading, values.last())
        session.lock()
        runCurrent()
        assertEquals(VaultRead.Locked, values.last())
    }
}
