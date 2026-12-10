package com.mk.daftar.feature.home

import com.mk.daftar.core.designsystem.component.DaftarChartPoint
import com.mk.daftar.core.designsystem.component.DaftarChartTone
import com.mk.daftar.core.domain.valuation.NetWorthRange
import com.mk.daftar.core.domain.valuation.NetWorthSeries
import com.mk.daftar.core.domain.valuation.NetWorthTrend
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding
import com.mk.daftar.core.ui.presentation.moneyText
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Plain texts for the chart, kept free of resources so they can be tested. Months are the language's short names. */
internal object HomeChartFormat {
    private const val MINUS = "−"

    fun toneOf(trend: NetWorthTrend): DaftarChartTone = when (trend) {
        NetWorthTrend.UP -> DaftarChartTone.Up
        NetWorthTrend.DOWN -> DaftarChartTone.Down
        else -> DaftarChartTone.Flat
    }

    /** A whole-pound amount with grouping: the cents of a chart value say nothing. */
    fun wholeText(value: Decimal): String =
        value.roundToScale(0, DecimalRounding.HALF_UP).moneyText().substringBefore('.')

    /** The label at the chart's end edge: 1.24M, 850K, 640. */
    fun compact(value: Double): String {
        val v = abs(value)
        val sign = if (value < 0) MINUS else ""
        return sign + when {
            v >= 1_000_000 -> trimZero(((v / 1_000_000) * 100).roundToInt() / 100.0) + "M"
            v >= 1_000 -> (v / 1_000).roundToInt().toString() + "K"
            else -> v.roundToInt().toString()
        }
    }

    private fun trimZero(value: Double): String = value.toString().removeSuffix(".0")

    /** The sign a change carries; zero has none. */
    private fun signOf(value: Decimal): String = when {
        value > Decimal.ZERO -> "+"
        value < Decimal.ZERO -> MINUS
        else -> ""
    }

    private fun magnitude(value: Decimal): Decimal = if (value < Decimal.ZERO) Decimal.ZERO - value else value

    fun signedPercent(percent: Decimal): String =
        signOf(percent) + magnitude(percent).roundToScale(1, DecimalRounding.HALF_UP).toPlainString() + "%"

    fun signedAmount(change: Decimal): String = signOf(change) + wholeText(magnitude(change))

    /** The chip's text: the percent (only when the series gives one), then the amount. */
    fun chipText(series: NetWorthSeries): String {
        val change = series.change ?: return ""
        val amount = signedAmount(change)
        return series.percent?.let { signedPercent(it) + " · " + amount } ?: amount
    }

    /** The same change without signs, as it is spoken after "up" or "down". */
    fun spokenChange(series: NetWorthSeries): String {
        val amount = wholeText(magnitude(series.change ?: return ""))
        val percent = series.percent ?: return amount
        return amount + " (" + magnitude(percent).roundToScale(1, DecimalRounding.HALF_UP).toPlainString() + "%)"
    }

    private fun two(n: Int) = n.toString().padStart(2, '0')

    /** The time of day for the day range, the date for week and month, the month for the year's end labels. */
    fun axisLabel(range: NetWorthRange, at: Instant, zone: TimeZone, months: List<String>): String {
        val local = at.toLocalDateTime(zone)
        return when (range) {
            NetWorthRange.DAY -> "${two(local.hour)}:${two(local.minute)}"
            NetWorthRange.YEAR -> "${months[local.month.ordinal]} ${local.year}"
            else -> "${local.day} ${months[local.month.ordinal]}"
        }
    }

    /** The bubble's second line: the full date (and the time on the day range). */
    fun pointLabel(range: NetWorthRange, at: Instant, zone: TimeZone, months: List<String>): String {
        val local = at.toLocalDateTime(zone)
        val date = "${local.day} ${months[local.month.ordinal]} ${local.year}"
        return if (range == NetWorthRange.DAY) date + " · ${two(local.hour)}:${two(local.minute)}" else date
    }

    fun pointsOf(series: NetWorthSeries, zone: TimeZone, months: List<String>): List<DaftarChartPoint> =
        series.points.map { point ->
            DaftarChartPoint(
                value = point.total.toPlainString().toDouble(),
                valueText = wholeText(point.total),
                whenText = pointLabel(series.range, point.at, zone, months),
            )
        }
}
