package com.mk.daftar.core.domain.valuation

import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.datetime.TimeZone

class NetWorthHistoryRulesTest {
    private val cairo = TimeZone.of("Africa/Cairo")

    // 14:30 in Cairo (UTC+2 in December): the hour starts at 12:00Z and the day at 22:00Z the evening before.
    private val now = Instant.parse("2026-12-10T12:30:00Z")
    private val hourNow = Instant.parse("2026-12-10T12:00:00Z")
    private val dayNow = Instant.parse("2026-12-09T22:00:00Z")

    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun hour(start: Instant, total: String) = NetWorthPoint(NetWorthBucket.HOUR, start, d(total), start)

    private fun day(start: Instant, total: String) = NetWorthPoint(NetWorthBucket.DAY, start, d(total), start)

    private fun series(points: List<NetWorthPoint>, range: NetWorthRange, live: String? = "100") =
        NetWorthHistoryRules.series(points, range, now, cairo, live?.let { d(it) })

    @Test
    fun bucketsStartOnTheLocalHourAndTheLocalDay() {
        assertEquals(hourNow, NetWorthHistoryRules.hourStart(now, cairo))
        assertEquals(dayNow, NetWorthHistoryRules.dayStart(now, cairo))
        assertEquals(dayNow, NetWorthHistoryRules.dayStart(dayNow, cairo))
        assertEquals(dayNow, NetWorthHistoryRules.bucketStart(NetWorthBucket.DAY, now, cairo))
        // A half-hour zone still starts on its own hour.
        val kolkata = TimeZone.of("Asia/Kolkata")
        assertEquals(
            Instant.parse("2026-12-10T12:30:00Z"),
            NetWorthHistoryRules.hourStart(Instant.parse("2026-12-10T12:45:00Z"), kolkata),
        )
    }

    @Test
    fun noStoredPointsAndNoLiveTotalIsEmpty() {
        val s = series(emptyList(), NetWorthRange.DAY, live = null)
        assertEquals(NetWorthTrend.EMPTY, s.trend)
        assertEquals(emptyList(), s.points)
        assertNull(s.change)
        assertNull(s.percent)
    }

    @Test
    fun onlyTheLiveTotalIsASinglePointWithNoChange() {
        val s = series(emptyList(), NetWorthRange.WEEK)
        assertEquals(NetWorthTrend.SINGLE, s.trend)
        assertEquals(listOf(now to d("100")), s.points.map { it.at to it.total })
        assertNull(s.change)
        assertNull(s.percent)
    }

    @Test
    fun theLiveTotalReplacesThePointOfTheCurrentBucket() {
        val stored = listOf(hour(hourNow - 2.hours, "80"), hour(hourNow - 1.hours, "90"), hour(hourNow, "95"))
        val s = series(stored, NetWorthRange.DAY)
        assertEquals(listOf("80", "90", "100"), s.points.map { it.total.toPlainString() })
        assertEquals(now, s.points.last().at)
        assertEquals(d("20"), s.change)
        assertEquals(d("25"), s.percent)
        assertEquals(NetWorthTrend.UP, s.trend)
    }

    @Test
    fun theDayRangeKeepsOnlyHourPointsOfTheLastTwentyFourHours() {
        val stored = listOf(
            hour(now - 25.hours, "1"),
            hour(hourNow - 23.hours, "2"),
            day(hourNow - 1.hours, "999"),
        )
        val s = series(stored, NetWorthRange.DAY)
        assertEquals(listOf("2", "100"), s.points.map { it.total.toPlainString() })
    }

    @Test
    fun weekAndMonthUseDayPointsInsideTheirWindow() {
        val stored = listOf(
            day(dayNow - 31.days, "10"),
            day(dayNow - 29.days, "20"),
            day(dayNow - 8.days, "30"),
            day(dayNow - 6.days, "40"),
            hour(dayNow, "999"),
        )
        assertEquals(listOf("40", "100"), series(stored, NetWorthRange.WEEK).points.map { it.total.toPlainString() })
        assertEquals(
            listOf("20", "30", "40", "100"),
            series(stored, NetWorthRange.MONTH).points.map { it.total.toPlainString() },
        )
    }

    @Test
    fun theYearIsThinnedToTheLastPointOfEachSevenDayBucketAndStaysUnderSixty() {
        val stored = (1..364).map { day(dayNow - it.days, it.toString()) }
        val s = series(stored, NetWorthRange.YEAR)
        assertEquals(true, s.points.size <= NetWorthHistoryRules.MAX_YEAR_POINTS)
        assertEquals(now, s.points.last().at)
        assertEquals(true, s.points.zipWithNext().all { (a, b) -> a.at < b.at })
        // The last stored point of its bucket survives: yesterday's total is day 1, the newest stored point.
        assertEquals("1", s.points[s.points.size - 2].total.toPlainString())
    }

    @Test
    fun aLiveTotalEqualToTheFirstIsFlat() {
        val s = series(listOf(day(dayNow - 2.days, "100")), NetWorthRange.WEEK)
        assertEquals(NetWorthTrend.FLAT, s.trend)
        assertEquals(Decimal.ZERO, s.change)
        assertEquals(Decimal.ZERO, s.percent)
    }

    @Test
    fun aFallIsNegativeAndPercentIsNullWhenTheFirstTotalIsZero() {
        val down = series(listOf(day(dayNow - 2.days, "200")), NetWorthRange.WEEK, live = "150.5")
        assertEquals(NetWorthTrend.DOWN, down.trend)
        assertEquals(d("-49.5"), down.change)
        assertEquals(d("-24.75"), down.percent)
        val fromZero = series(listOf(day(dayNow - 2.days, "0")), NetWorthRange.WEEK, live = "50")
        assertEquals(d("50"), fromZero.change)
        assertNull(fromZero.percent)
        assertEquals(NetWorthTrend.UP, fromZero.trend)
    }

    @Test
    fun withNoLiveTotalTheStoredPointsStandAsTheyAre() {
        val s = series(listOf(day(dayNow - 2.days, "10"), day(dayNow - 1.days, "12")), NetWorthRange.WEEK, live = null)
        assertEquals(listOf("10", "12"), s.points.map { it.total.toPlainString() })
        assertEquals(d("2"), s.change)
        assertEquals(d("20"), s.percent)
    }

    @Test
    fun aPointRefusesANegativeTotalAndSubMillisecondTimes() {
        assertFailsWith<IllegalArgumentException> { day(dayNow, "-1") }
        assertFailsWith<IllegalArgumentException> { day(dayNow, "1.005") }
        assertFailsWith<IllegalArgumentException> {
            NetWorthPoint(NetWorthBucket.DAY, Instant.fromEpochSeconds(1, 1), d("1"), dayNow)
        }
    }
}
