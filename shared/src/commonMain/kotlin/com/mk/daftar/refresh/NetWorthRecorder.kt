package com.mk.daftar.refresh

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.NetWorthHistoryRepository
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.valuation.NetWorthHistoryRules
import com.mk.daftar.core.domain.valuation.PortfolioValuation
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone

/**
 * Records the net-worth history of the open vault. While a session is open and the valuation is complete (every asset
 * valued, the same frame Home shows; an empty vault has no history), the latest total is written to the current local
 * hour bucket and the current local day bucket, and points past their retention are deleted in the same write. A
 * write is skipped when the buckets and the total are those last recorded, and a new hour or day is picked up by a
 * tick every [tick]. Nothing is recorded while the vault is locked, opening or being replaced: the flow is cancelled
 * with the session and the repository refuses a write once it ends. A failed write is ignored and retried on the next
 * tick. The history table is not watched by the automatic backup, so these writes never schedule an upload.
 */
class NetWorthRecorder(
    private val session: VaultSession,
    private val valuations: Flow<VaultRead<PortfolioValuation>>,
    private val history: NetWorthHistoryRepository,
    private val clock: Clock,
    private val scope: CoroutineScope,
    private val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
    private val tick: Duration = 1.minutes,
) {
    private var observing: Job? = null

    fun start() {
        if (observing != null) return
        observing = scope.launch {
            session.state
                .map { it is VaultSessionState.Open }
                .distinctUntilChanged()
                .collectLatest { open -> if (open) recordWhileOpen() }
        }
    }

    private suspend fun recordWhileOpen() {
        var last: Triple<Instant, Instant, Decimal>? = null
        combine(completeTotals(), ticks()) { total, _ -> total }.collect { total ->
            val now = clock.now()
            val zone = zone()
            val hour = NetWorthHistoryRules.hourStart(now, zone)
            val day = NetWorthHistoryRules.dayStart(now, zone)
            val key = Triple(hour, day, total)
            if (key == last) return@collect
            val points = listOf(
                NetWorthPoint(NetWorthBucket.HOUR, hour, total, now.toWholeMillis()),
                NetWorthPoint(NetWorthBucket.DAY, day, total, now.toWholeMillis()),
            )
            val written = history.record(
                points,
                hourCutoff = now - NetWorthHistoryRules.HOUR_RETENTION,
                dayCutoff = now - NetWorthHistoryRules.DAY_RETENTION,
            )
            if (written is Outcome.Success) last = key
        }
    }

    private fun completeTotals(): Flow<Decimal> = flow {
        valuations.collect { read ->
            val valuation = (read as? VaultRead.Ready)?.value ?: return@collect
            val total = valuation.totalEgp
            if (total != null && !valuation.isEmpty) emit(total)
        }
    }

    private fun ticks(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(tick)
        }
    }
}

private fun Instant.toWholeMillis(): Instant = Instant.fromEpochMilliseconds(toEpochMilliseconds())
