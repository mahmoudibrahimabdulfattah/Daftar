package com.mk.daftar.feature.home

import com.mk.daftar.core.domain.valuation.NetWorthChartPoint
import com.mk.daftar.core.domain.valuation.NetWorthRange
import com.mk.daftar.core.domain.valuation.NetWorthSeries
import com.mk.daftar.core.domain.valuation.NetWorthTrend
import com.mk.daftar.core.model.Decimal
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeChartFormatTest {
    private fun series(change: String?, percent: String?, trend: NetWorthTrend) = NetWorthSeries(
        range = NetWorthRange.MONTH,
        points = emptyList<NetWorthChartPoint>(),
        change = change?.let(Decimal::parseCanonical),
        percent = percent?.let(Decimal::parseCanonical),
        trend = trend,
    )

    @Test
    fun theChipCarriesSignsAndOnlyAPercentTheSeriesGives() {
        assertEquals("+3.3% · +40,000", HomeChartFormat.chipText(series("40000", "3.33", NetWorthTrend.UP)))
        assertEquals("−1.2% · −500", HomeChartFormat.chipText(series("-500", "-1.24", NetWorthTrend.DOWN)))
        assertEquals("+500", HomeChartFormat.chipText(series("500", null, NetWorthTrend.UP)))
        assertEquals("0% · 0", HomeChartFormat.chipText(series("0", "0", NetWorthTrend.FLAT)))
    }

    @Test
    fun edgeLabelsAreCompact() {
        assertEquals("1.24M", HomeChartFormat.compact(1_240_000.0))
        assertEquals("2M", HomeChartFormat.compact(2_000_000.0))
        assertEquals("850K", HomeChartFormat.compact(850_000.0))
        assertEquals("640", HomeChartFormat.compact(640.0))
    }
}
