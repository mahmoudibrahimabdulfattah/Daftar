@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.mk.daftar.refresh

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.NetWorthHistoryRepository
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.valuation.PortfolioInput
import com.mk.daftar.core.domain.valuation.PortfolioValuation
import com.mk.daftar.core.domain.valuation.SelectedQuotes
import com.mk.daftar.core.domain.valuation.valuePortfolio
import com.mk.daftar.core.model.CashBalance
import com.mk.daftar.core.model.CashBalanceId
import com.mk.daftar.core.model.CashKind
import com.mk.daftar.core.model.Currency
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.Money
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone

private class RecorderSession : VaultSession {
    val current = MutableStateFlow<VaultSessionState>(VaultSessionState.Locked)
    override val state: StateFlow<VaultSessionState> = current

    override suspend fun lock() {
        current.value = VaultSessionState.Locked
    }
}

private class Written(val points: List<NetWorthPoint>, val hourCutoff: Instant, val dayCutoff: Instant)

private class RecordingHistory : NetWorthHistoryRepository {
    val writes = mutableListOf<Written>()
    var fail = false

    override fun observeAll(): Flow<VaultRead<List<NetWorthPoint>>> = error("unused")

    override suspend fun record(
        points: List<NetWorthPoint>,
        hourCutoff: Instant,
        dayCutoff: Instant,
    ): Outcome<Unit, StorageError> {
        writes += Written(points, hourCutoff, dayCutoff)
        return if (fail) Outcome.Failure(StorageError.Io) else Outcome.Success(Unit)
    }
}

private class MovingClock(var instant: Instant) : Clock {
    override fun now(): Instant = instant
}

class NetWorthRecorderTest {

    private val start = Instant.parse("2026-12-10T12:10:00Z")

    private fun cash(amount: String, currency: Currency = Currency.EGP) = valuePortfolio(
        PortfolioInput(
            gold = emptyList(),
            bankAccounts = emptyList(),
            cash = listOf(
                CashBalance.create(
                    CashBalanceId("c"),
                    "Wallet",
                    CashKind.CASH,
                    Money(Decimal.parseCanonical(amount), currency),
                    null,
                    start,
                    start,
                ),
            ),
        ),
        SelectedQuotes.EMPTY,
    )

    private fun empty(): PortfolioValuation =
        valuePortfolio(PortfolioInput(emptyList(), emptyList(), emptyList()), SelectedQuotes.EMPTY)

    private class Rig(scope: TestScope, start: Instant) {
        val session = RecorderSession()
        val history = RecordingHistory()
        val clock = MovingClock(start)
        val valuations = MutableStateFlow<VaultRead<PortfolioValuation>>(VaultRead.Loading)
        val recorder = NetWorthRecorder(
            session = session,
            valuations = valuations,
            history = history,
            clock = clock,
            // backgroundScope is cancelled when the test ends; the endless tick loop would otherwise spin forever.
            scope = scope.backgroundScope,
            zone = { TimeZone.UTC },
            tick = 1.minutes,
        )
    }

    @Test
    fun nothingIsRecordedWhileLockedOrOpening() = runTest {
        val rig = Rig(this, start)
        rig.recorder.start()
        rig.valuations.value = VaultRead.Ready(1, cash("100"))
        advanceTimeBy(5.minutes)
        runCurrent()
        assertEquals(0, rig.history.writes.size)
        rig.session.current.value = VaultSessionState.Opening
        advanceTimeBy(5.minutes)
        runCurrent()
        assertEquals(0, rig.history.writes.size)
    }

    @Test
    fun anOpenVaultWritesTheHourAndDayPointWithRetentionCutoffs() = runTest {
        val rig = Rig(this, start)
        rig.recorder.start()
        rig.session.current.value = VaultSessionState.Open(1)
        rig.valuations.value = VaultRead.Ready(1, cash("100.5"))
        runCurrent()
        val write = rig.history.writes.single()
        assertEquals(
            listOf(
                NetWorthPoint(
                    NetWorthBucket.HOUR,
                    Instant.parse("2026-12-10T12:00:00Z"),
                    Decimal.parseCanonical("100.5"),
                    start,
                ),
                NetWorthPoint(
                    NetWorthBucket.DAY,
                    Instant.parse("2026-12-10T00:00:00Z"),
                    Decimal.parseCanonical("100.5"),
                    start,
                ),
            ),
            write.points,
        )
        assertEquals(start - 48.hours, write.hourCutoff)
        assertEquals(start - (5 * 365).days, write.dayCutoff)
    }

    @Test
    fun anIncompleteOrEmptyValuationIsNeverRecorded() = runTest {
        val rig = Rig(this, start)
        rig.recorder.start()
        rig.session.current.value = VaultSessionState.Open(1)
        rig.valuations.value = VaultRead.Loading
        runCurrent()
        // A USD balance with no rate cannot be valued, so there is no complete total.
        rig.valuations.value = VaultRead.Ready(1, cash("10", Currency.USD))
        runCurrent()
        rig.valuations.value = VaultRead.Ready(1, empty())
        runCurrent()
        rig.valuations.value = VaultRead.Locked
        runCurrent()
        advanceTimeBy(3.minutes)
        runCurrent()
        assertEquals(0, rig.history.writes.size)
    }

    @Test
    fun theSameBucketsAndTotalAreWrittenOnce() = runTest {
        val rig = Rig(this, start)
        rig.recorder.start()
        rig.session.current.value = VaultSessionState.Open(1)
        rig.valuations.value = VaultRead.Ready(1, cash("100"))
        advanceTimeBy(10.minutes)
        runCurrent()
        assertEquals(1, rig.history.writes.size)
    }

    @Test
    fun aNewTotalAndANewHourAndANewDayEachWriteAgain() = runTest {
        val rig = Rig(this, start)
        rig.recorder.start()
        rig.session.current.value = VaultSessionState.Open(1)
        rig.valuations.value = VaultRead.Ready(1, cash("100"))
        runCurrent()
        rig.valuations.value = VaultRead.Ready(1, cash("101"))
        runCurrent()
        assertEquals(2, rig.history.writes.size)

        rig.clock.instant = Instant.parse("2026-12-10T13:00:30Z")
        advanceTimeBy(1.minutes)
        runCurrent()
        assertEquals(3, rig.history.writes.size)
        assertEquals(Instant.parse("2026-12-10T13:00:00Z"), rig.history.writes.last().points.first().bucketStart)

        rig.clock.instant = Instant.parse("2026-12-11T00:00:30Z")
        advanceTimeBy(1.minutes)
        runCurrent()
        assertEquals(4, rig.history.writes.size)
        assertEquals(Instant.parse("2026-12-11T00:00:00Z"), rig.history.writes.last().points.last().bucketStart)
    }

    @Test
    fun aFailedWriteIsRetriedOnTheNextTick() = runTest {
        val rig = Rig(this, start)
        rig.history.fail = true
        rig.recorder.start()
        rig.session.current.value = VaultSessionState.Open(1)
        rig.valuations.value = VaultRead.Ready(1, cash("100"))
        runCurrent()
        rig.history.fail = false
        advanceTimeBy(1.minutes)
        runCurrent()
        assertEquals(2, rig.history.writes.size)
        advanceTimeBy(3.minutes)
        runCurrent()
        assertEquals(2, rig.history.writes.size)
    }

    @Test
    fun lockingStopsRecordingAndTheNextUnlockStartsClean() = runTest {
        val rig = Rig(this, start)
        rig.recorder.start()
        rig.session.current.value = VaultSessionState.Open(1)
        rig.valuations.value = VaultRead.Ready(1, cash("100"))
        runCurrent()
        rig.session.lock()
        runCurrent()
        rig.valuations.value = VaultRead.Ready(1, cash("200"))
        advanceTimeBy(5.minutes)
        runCurrent()
        assertEquals(1, rig.history.writes.size)

        rig.session.current.value = VaultSessionState.Open(2)
        runCurrent()
        assertEquals(2, rig.history.writes.size)
        assertEquals(Decimal.parseCanonical("200"), rig.history.writes.last().points.first().total)
    }
}
