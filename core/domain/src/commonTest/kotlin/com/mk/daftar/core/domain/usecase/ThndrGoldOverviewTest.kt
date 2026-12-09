@file:OptIn(ExperimentalCoroutinesApi::class)

package com.mk.daftar.core.domain.usecase

import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.testing.FakeClock
import com.mk.daftar.core.domain.testing.FakePriceRepository
import com.mk.daftar.core.domain.testing.FakeSession
import com.mk.daftar.core.domain.testing.FakeThndrGoldRepository
import com.mk.daftar.core.domain.testing.NOW
import com.mk.daftar.core.domain.testing.dec
import com.mk.daftar.core.domain.testing.remote
import com.mk.daftar.core.domain.testing.sell
import com.mk.daftar.core.domain.testing.snapshot
import com.mk.daftar.core.domain.testing.thndrTrade
import com.mk.daftar.core.model.GoldKarat
import com.mk.daftar.core.model.GoldTradeKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest

class ThndrGoldOverviewTest {
    private val repository = FakeThndrGoldRepository()
    private val prices = FakePriceRepository()
    private val overview = ObserveThndrGoldOverviewUseCase(FakeSession(), repository, prices, FakeClock(NOW))

    private fun stored(vararg trades: com.mk.daftar.core.model.ThndrGoldTrade) =
        VaultRead.Ready(1L, trades.map { Stored(it, 1L) })

    @Test
    fun replaysInLedgerOrderShowsNewestFirstAndCarriesThe24kSellQuote() = runTest {
        // Listed out of order: the sale only holds when replayed after the purchase.
        repository.trades.value = stored(
            thndrTrade("s", GoldTradeKind.SELL, "2026-02-01", "6500", "1"),
            thndrTrade("b", GoldTradeKind.BUY, "2026-01-01", "6000", "3"),
        )
        prices.quotes.value = VaultRead.Ready(1L, snapshot(remote = listOf(remote(sell(GoldKarat.K24), "7000", NOW))))

        val ready = assertIs<VaultRead.Ready<ThndrGoldOverview>>(overview().first { it is VaultRead.Ready })

        assertEquals(listOf("s", "b"), ready.value.trades.map { it.value.id.value })
        assertEquals(dec("2"), ready.value.position.remainingGrams)
        assertEquals(dec("7000"), ready.value.quote?.value)
    }

    @Test
    fun aMissingQuoteIsNull() = runTest {
        repository.trades.value = stored(thndrTrade("b", GoldTradeKind.BUY, "2026-01-01", "6000", "3"))
        prices.quotes.value = VaultRead.Ready(1L, snapshot())

        val ready = assertIs<VaultRead.Ready<ThndrGoldOverview>>(overview().first { it is VaultRead.Ready })

        assertNull(ready.value.quote)
    }

    @Test
    fun anOversoldLedgerFailsAsCorruptData() = runTest {
        repository.trades.value = stored(thndrTrade("s", GoldTradeKind.SELL, "2026-02-01", "6500", "1"))
        prices.quotes.value = VaultRead.Ready(1L, snapshot())

        assertEquals(VaultRead.Failed(StorageError.CorruptData), overview().first { it !is VaultRead.Loading })
    }
}
