package com.mk.daftar.core.data.storage

import com.mk.daftar.core.common.DataError
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.data.backup.VaultChangeTracker
import com.mk.daftar.core.data.repository.NetWorthHistoryRecordRepository
import com.mk.daftar.core.domain.repository.CashBalanceInput
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.model.CashKind
import com.mk.daftar.core.model.Currency
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.Money
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import com.mk.daftar.core.network.FxFetchFailure
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The net-worth history over real Room and SQLCipher: points are upserted per bucket, an unchanged total costs no
 * write, retention deletes only the old points, a locked vault refuses a write, and a point never reaches the change
 * stream the automatic backup listens to.
 */
class NetWorthStorageTest {

    private fun withVault(block: suspend (StorageFixture, NetWorthHistoryRecordRepository) -> Unit) = runTest {
        val location = newTestLocation()
        val fixture = StorageFixture(
            location,
            FakeGold(Outcome.Failure(DataError.Transport)),
            FakeFx(Outcome.Failure(FxFetchFailure(emptyList()))),
        )
        try {
            block(fixture, NetWorthHistoryRecordRepository(fixture.host))
        } finally {
            fixture.engine.lock()
            location.remove()
        }
    }

    private suspend fun StorageFixture.open() = engine.unlock { Outcome.Success(key(1)) }

    private val now = Instant.parse("2026-12-10T12:00:00Z")

    private fun point(bucket: NetWorthBucket, start: Instant, total: String, recordedAt: Instant = now) =
        NetWorthPoint(bucket, start, Decimal.parseCanonical(total), recordedAt)

    private suspend fun NetWorthHistoryRecordRepository.all() = observeAll().first().requireReady()

    @Test
    fun anHourAndADayPointStartingTogetherAreBothKept() = withVault { f, history ->
        f.open()
        val midnight = Instant.parse("2026-12-10T00:00:00Z")
        history.record(
            listOf(point(NetWorthBucket.HOUR, midnight, "10.5"), point(NetWorthBucket.DAY, midnight, "10.5")),
            now - 48.hours,
            now - 1825.days,
        ).requireSuccess()
        assertEquals(
            listOf(NetWorthBucket.DAY, NetWorthBucket.HOUR),
            history.all().map {
                it.bucket
            }.sortedBy { it.name },
        )
        assertEquals(2, history.all().size)
    }

    @Test
    fun aNewTotalReplacesTheBucketAndAnUnchangedOneIsNotRewritten() = withVault { f, history ->
        f.open()
        val hour = Instant.parse("2026-12-10T12:00:00Z")
        val horizon = now - 1825.days
        history.record(listOf(point(NetWorthBucket.HOUR, hour, "100", now)), now - 48.hours, horizon)
        history.record(listOf(point(NetWorthBucket.HOUR, hour, "100", now + 5.hours)), now - 48.hours, horizon)
        assertEquals(now, history.all().single().recordedAt, "the same total in the same bucket is skipped")
        history.record(listOf(point(NetWorthBucket.HOUR, hour, "120.25", now + 6.hours)), now - 48.hours, horizon)
        val stored = history.all().single()
        assertEquals(Decimal.parseCanonical("120.25"), stored.total)
        assertEquals(now + 6.hours, stored.recordedAt)
    }

    @Test
    fun retentionDeletesOnlyOldHourAndDayPoints() = withVault { f, history ->
        f.open()
        val hourCutoff = now - 48.hours
        val dayCutoff = now - 1825.days
        val points = listOf(
            point(NetWorthBucket.HOUR, hourCutoff - 1.hours, "1"),
            point(NetWorthBucket.HOUR, hourCutoff, "2"),
            point(NetWorthBucket.DAY, now - 1826.days, "3"),
            point(NetWorthBucket.DAY, dayCutoff, "4"),
            // A day point 3 days old is far past the hour cutoff but is a day point, so it stays.
            point(NetWorthBucket.DAY, now - 3.days, "5"),
        )
        history.record(points, hourCutoff, dayCutoff).requireSuccess()
        assertEquals(
            listOf("2", "4", "5"),
            history.all().map { it.total.toPlainString() }.sorted(),
        )
    }

    @Test
    fun aLockedVaultRefusesAWrite() = withVault { _, history ->
        val result = history.record(listOf(point(NetWorthBucket.HOUR, now, "1")), now - 48.hours, now - 1825.days)
        assertEquals(Outcome.Failure(StorageError.Locked), result)
    }

    @Test
    fun aPointNeverReachesTheChangeStreamButARecordDoes() = withVault { f, history ->
        f.open()
        val tables = VaultChangeTracker.TABLES
        assertTrue("net_worth_points" !in tables)
        val changes = f.host.observe { db -> db.invalidationTracker.createFlow(*tables, emitInitialState = false) }
        withContext(Dispatchers.Default) {
            // Collect in the background; the first emission after a write is a committed change.
            val seen = CompletableDeferred<Unit>()
            val job = this.launch { changes.first { true }.also { seen.complete(Unit) } }
            history.record(listOf(point(NetWorthBucket.HOUR, now, "1")), now - 48.hours, now - 1825.days)
            assertNull(withTimeoutOrNull(1500) { seen.await() }, "a history write must not look like a change")
            f.cash.create(
                CashBalanceInput("Wallet", CashKind.WALLET, Money(Decimal.parseCanonical("5"), Currency.EGP), null),
            )
                .requireSuccess()
            assertNotNull(withTimeoutOrNull(10_000) { seen.await() }, "a record write must look like a change")
            job.cancel()
        }
    }
}
