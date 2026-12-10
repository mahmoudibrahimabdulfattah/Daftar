package com.mk.daftar.core.data.storage

import com.mk.daftar.core.common.DataError
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.data.repository.ThndrGoldRecordRepository
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.network.FxFetchFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * The Thndr gold ledger through the production repository, over real Room and SQLCipher. The exact fee and total are
 * stored, and every create, edit and delete keeps the ledger from ever selling more grams than were held.
 */
class ThndrGoldStorageTest {

    private fun withVault(block: suspend (StorageFixture, ThndrGoldRepository) -> Unit) = runTest {
        val location = newTestLocation()
        val fixture = StorageFixture(
            location,
            FakeGold(Outcome.Failure(DataError.Transport)),
            FakeFx(Outcome.Failure(FxFetchFailure(emptyList()))),
        )
        try {
            block(fixture, ThndrGoldRecordRepository(fixture.host))
        } finally {
            fixture.engine.lock()
            location.remove()
        }
    }

    private suspend fun StorageFixture.open() = engine.unlock { Outcome.Success(key(1)) }

    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun input(
        kind: GoldTradeKind,
        grams: String,
        on: LocalDate,
        price: String = "5000",
        percent: String = if (kind == GoldTradeKind.BUY) "1.5" else "0",
    ) = ThndrGoldTradeInput(kind, on, d(price), d(grams), d(percent))

    private val jan = LocalDate(2026, 1, 1)
    private val feb = LocalDate(2026, 2, 1)

    private suspend fun ThndrGoldRepository.all() = observeAll().first().requireReady()

    private fun <T> Outcome<T, StorageError>.failure(): StorageError =
        assertIs<Outcome.Failure<StorageError>>(this).error

    @Test
    fun aTradeIsStoredWithItsExactFeeAndTotalAndListedOldestFirst() = withVault { f, trades ->
        f.open()
        trades.create(input(GoldTradeKind.SELL, "1", feb)).let { assertEquals(StorageError.InvalidInput, it.failure()) }
        val later = trades.create(input(GoldTradeKind.BUY, "2", feb)).requireSuccess()
        val earlier = trades.create(input(GoldTradeKind.BUY, "1.2345", jan, price = "6185.5")).requireSuccess()

        assertEquals("150", later.value.fee.toPlainString())
        assertEquals("10150", later.value.total.toPlainString())
        assertEquals("114.53999625", earlier.value.fee.toPlainString())
        assertEquals(listOf(earlier.value.id, later.value.id), trades.all().map { it.value.id })
        assertEquals(earlier, trades.all().first())
    }

    @Test
    fun editingAndDeletingFollowTheRevision() = withVault { f, trades ->
        f.open()
        val buy = trades.create(input(GoldTradeKind.BUY, "2", jan)).requireSuccess()

        val edited = trades.update(buy.value.id, buy.revision, input(GoldTradeKind.BUY, "3", jan)).requireSuccess()
        assertEquals(2L, edited.revision)
        assertEquals("3", edited.value.grams.toPlainString())

        assertEquals(
            StorageError.Conflict,
            trades.update(buy.value.id, buy.revision, input(GoldTradeKind.BUY, "4", jan)).failure(),
        )
        assertEquals(StorageError.Conflict, trades.delete(buy.value.id, buy.revision).failure())
        trades.delete(buy.value.id, edited.revision).requireSuccess()
        assertEquals(emptyList(), trades.all())
        assertEquals(StorageError.NotFound, trades.delete(buy.value.id, edited.revision).failure())
    }

    @Test
    fun sellingMoreThanHeldIsRefusedAndWritesNothing() = withVault { f, trades ->
        f.open()
        trades.create(input(GoldTradeKind.BUY, "2", jan)).requireSuccess()
        trades.create(input(GoldTradeKind.SELL, "2", feb)).requireSuccess()

        assertEquals(StorageError.InvalidInput, trades.create(input(GoldTradeKind.SELL, "0.0001", feb)).failure())
        assertEquals(2, trades.all().size)
    }

    @Test
    fun editingAnEarlierPurchaseDownBelowALaterSaleIsRefused() = withVault { f, trades ->
        f.open()
        val buy = trades.create(input(GoldTradeKind.BUY, "2", jan)).requireSuccess()
        trades.create(input(GoldTradeKind.SELL, "1.5", feb)).requireSuccess()

        assertEquals(
            StorageError.InvalidInput,
            trades.update(buy.value.id, buy.revision, input(GoldTradeKind.BUY, "1.4999", jan)).failure(),
        )
        assertEquals("2", trades.all().first().value.grams.toPlainString())
        trades.update(buy.value.id, buy.revision, input(GoldTradeKind.BUY, "1.5", jan)).requireSuccess()
    }

    @Test
    fun movingAPurchaseAfterItsSaleIsRefused() = withVault { f, trades ->
        f.open()
        val buy = trades.create(input(GoldTradeKind.BUY, "2", jan)).requireSuccess()
        trades.create(input(GoldTradeKind.SELL, "1", feb)).requireSuccess()

        val later = LocalDate(2026, 3, 1)
        assertEquals(
            StorageError.InvalidInput,
            trades.update(buy.value.id, buy.revision, input(GoldTradeKind.BUY, "2", later)).failure(),
        )
    }

    @Test
    fun deletingAPurchaseALaterSaleDependsOnIsRefused() = withVault { f, trades ->
        f.open()
        val buy = trades.create(input(GoldTradeKind.BUY, "2", jan)).requireSuccess()
        val sale = trades.create(input(GoldTradeKind.SELL, "1", feb)).requireSuccess()

        assertEquals(StorageError.InvalidInput, trades.delete(buy.value.id, buy.revision).failure())
        assertEquals(2, trades.all().size)
        trades.delete(sale.value.id, sale.revision).requireSuccess()
        trades.delete(buy.value.id, buy.revision).requireSuccess()
    }

    @Test
    fun aFutureTradeDateAndOutOfRangeNumbersAreRefused() = withVault { f, trades ->
        f.open()
        val today = Clock.System.now().toLocalDateTime(TimeZone.of("Africa/Cairo")).date
        val future = Clock.System.now().plus(3.days).toLocalDateTime(TimeZone.of("Africa/Cairo")).date
        trades.create(input(GoldTradeKind.BUY, "1", today)).requireSuccess()
        assertEquals(StorageError.InvalidInput, trades.create(input(GoldTradeKind.BUY, "1", future)).failure())
        assertEquals(StorageError.InvalidInput, trades.create(input(GoldTradeKind.BUY, "0", jan)).failure())
        assertEquals(StorageError.InvalidInput, trades.create(input(GoldTradeKind.BUY, "1.00001", jan)).failure())
        assertEquals(
            StorageError.InvalidInput,
            trades.create(input(GoldTradeKind.BUY, "1", jan, price = "0")).failure(),
        )
        assertEquals(
            StorageError.InvalidInput,
            trades.create(input(GoldTradeKind.BUY, "1", jan, percent = "100")).failure(),
        )
        assertEquals(1, trades.all().size)
    }
}
