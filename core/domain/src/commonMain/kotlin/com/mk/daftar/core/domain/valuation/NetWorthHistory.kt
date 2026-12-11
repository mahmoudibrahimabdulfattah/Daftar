package com.mk.daftar.core.domain.valuation

import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** The chart ranges. [bucket] is the stored point kind that feeds it and [window] how far back it reaches. */
enum class NetWorthRange(val bucket: NetWorthBucket, val window: Duration) {
    DAY(NetWorthBucket.HOUR, 24.hours),
    WEEK(NetWorthBucket.DAY, 7.days),
    MONTH(NetWorthBucket.DAY, 30.days),
    YEAR(NetWorthBucket.DAY, 365.days),
}

/** How the series reads. [FLAT] has two or more points and no change. */
enum class NetWorthTrend { EMPTY, SINGLE, FLAT, UP, DOWN }

/** One chart point: raw values only, so the UI formats them for its own width and font scale. */
data class NetWorthChartPoint(val at: Instant, val total: Decimal)

/**
 * What a range shows. [change] is last minus first, exact, null for fewer than two points. [percent] is that change as
 * a percentage of the first total (rounded HALF_UP to two places), null when the first total is not above zero.
 */
data class NetWorthSeries(
    val range: NetWorthRange,
    val points: List<NetWorthChartPoint>,
    val change: Decimal?,
    val percent: Decimal?,
    val trend: NetWorthTrend,
)

object NetWorthHistoryRules {
    /** Hour points are kept this long. */
    val HOUR_RETENTION: Duration = 48.hours

    /** Day points are kept five years. */
    val DAY_RETENTION: Duration = (5 * 365).days

    /** The year range keeps at most this many stored points, before the live one. */
    const val MAX_YEAR_POINTS: Int = 60

    private const val DAYS_PER_YEAR_BUCKET = 7
    private val PERCENT = Decimal.fromLong(100)

    /** The start of the local hour holding [at]. */
    fun hourStart(at: Instant, zone: TimeZone): Instant {
        val local = at.toLocalDateTime(zone)
        return LocalDateTime(local.date, LocalTime(local.hour, 0)).toInstant(zone)
    }

    /** The start of the local day holding [at]. */
    fun dayStart(at: Instant, zone: TimeZone): Instant = at.toLocalDateTime(zone).date.atStartOfDayIn(zone)

    fun bucketStart(bucket: NetWorthBucket, at: Instant, zone: TimeZone): Instant = when (bucket) {
        NetWorthBucket.HOUR -> hourStart(at, zone)
        NetWorthBucket.DAY -> dayStart(at, zone)
    }

    /**
     * The series for [range]. Stored points of the range's kind inside the window are kept (the year is thinned to the
     * last point of each seven-day bucket), the point of the current bucket is dropped, and [liveTotal] ends the series
     * at [now]. A null [liveTotal] (not valued yet) leaves the stored points as they are. Pure: no clock, no I/O.
     */
    fun series(
        points: List<NetWorthPoint>,
        range: NetWorthRange,
        now: Instant,
        zone: TimeZone,
        liveTotal: Decimal?,
    ): NetWorthSeries {
        val from = now - range.window
        val current = bucketStart(range.bucket, now, zone)
        val stored = points
            .filter { it.bucket == range.bucket && it.bucketStart >= from && it.bucketStart < current }
            .sortedBy { it.bucketStart }
            .map { NetWorthChartPoint(it.bucketStart, it.total) }
        val thinned = if (range == NetWorthRange.YEAR) thin(stored, from) else stored
        val all = if (liveTotal == null) thinned else thinned + NetWorthChartPoint(now, liveTotal)
        return seriesOf(range, all)
    }

    private fun thin(points: List<NetWorthChartPoint>, from: Instant): List<NetWorthChartPoint> =
        points.groupBy { ((it.at - from).inWholeDays / DAYS_PER_YEAR_BUCKET) }.values.map { it.last() }

    private fun seriesOf(range: NetWorthRange, points: List<NetWorthChartPoint>): NetWorthSeries {
        if (points.isEmpty()) return NetWorthSeries(range, points, null, null, NetWorthTrend.EMPTY)
        if (points.size == 1) return NetWorthSeries(range, points, null, null, NetWorthTrend.SINGLE)
        val first = points.first().total
        val change = points.last().total - first
        val percent = if (first > Decimal.ZERO) {
            change.divide(first).times(PERCENT).roundToScale(2, DecimalRounding.HALF_UP)
        } else {
            null
        }
        val trend = when {
            change > Decimal.ZERO -> NetWorthTrend.UP
            change < Decimal.ZERO -> NetWorthTrend.DOWN
            else -> NetWorthTrend.FLAT
        }
        return NetWorthSeries(range, points, change, percent, trend)
    }
}

/** Where the Home chart's last chosen range is remembered across launches. It holds the range name only. */
interface NetWorthRangeStore {
    /** The remembered range, or null when none was chosen or the store cannot be read. */
    suspend fun range(): NetWorthRange?

    suspend fun setRange(range: NetWorthRange)

    companion object {
        /** Remembers nothing; for previews and tests. */
        val None: NetWorthRangeStore = object : NetWorthRangeStore {
            override suspend fun range(): NetWorthRange? = null

            override suspend fun setRange(range: NetWorthRange) = Unit
        }
    }
}
