package com.mk.daftar.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** How a chart reads: [Up] and [Down] colour the line, [Flat] is neutral. The caller derives it from the data. */
enum class DaftarChartTone { Up, Down, Flat }

/** One chart point: its [value] for the y axis and the already formatted texts the bubble and the spoken value use. */
data class DaftarChartPoint(val value: Double, val valueText: String, val whenText: String)

private val ChartHeight = 186.dp
private val PlotTop = 16.dp
private val PlotBottom = 8.dp
private val DotRadius = 4.5.dp
private const val MIN_SPAN_SHARE = 0.02

/**
 * A line chart with an area fill, no gridlines, the highest and lowest value labelled at the end edge, and the first
 * and last dates under it. Time always runs left to right, in either language. Pressing or dragging snaps to the
 * nearest [points] entry ([selectedIndex] is the caller's state, so this stays stateless) and shows a guide, a marker
 * and a bubble; releasing calls [onSelectedIndexChange] with null.
 *
 * The y axis keeps a span of at least 2% of the maximum, so a tiny change never looks dramatic. While [hidden] the chart
 * is a fixed dotted line that depends on no data, with no labels, no bubble, no scrubbing and no spoken values.
 * [contentDescription] summarises the chart; [previousLabel] and [nextLabel] name the accessibility actions that step
 * the selection one point at a time, and the selected point is spoken as its value and time.
 */
@Composable
fun DaftarLineChart(
    points: List<DaftarChartPoint>,
    tone: DaftarChartTone,
    maxLabel: String,
    minLabel: String,
    startLabel: String,
    endLabel: String,
    contentDescription: String,
    previousLabel: String,
    nextLabel: String,
    selectedIndex: Int?,
    onSelectedIndexChange: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    hidden: Boolean = false,
) {
    val colors = DaftarTheme.colors
    val lineColor = when (tone) {
        DaftarChartTone.Up -> colors.primary
        DaftarChartTone.Down -> colors.error
        DaftarChartTone.Flat -> colors.muted
    }
    val measurer = rememberTextMeasurer()
    val labelStyle = DaftarTheme.typography.caption.copy(color = colors.muted, fontWeight = FontWeight.Medium)
    val density = LocalDensity.current
    val reserve = remember(maxLabel, minLabel, labelStyle, hidden) {
        if (hidden) {
            0
        } else {
            max(measurer.measure(maxLabel, labelStyle).size.width, measurer.measure(minLabel, labelStyle).size.width)
        }
    }
    var widthPx by remember { mutableIntStateOf(0) }
    val count = points.size
    val selected = selectedIndex?.takeIf { !hidden && it in 0 until count }
    val onChange by rememberUpdatedState(onSelectedIndexChange)
    val geometry = ChartGeometry(
        widthPx = widthPx,
        reservePx = if (hidden) 0f else reserve + with(density) { 6.dp.toPx() },
        dotPx = with(density) { DotRadius.toPx() + 2.dp.toPx() },
        heightPx = with(density) { ChartHeight.toPx() },
        topPx = with(density) { PlotTop.toPx() },
        bottomPx = with(density) { PlotBottom.toPx() },
        values = points.map { it.value },
    )
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Column(modifier = modifier.fillMaxWidth()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(ChartHeight)
                    .onSizeChanged { widthPx = it.width }
                    .semantics {
                        this.contentDescription = contentDescription
                        if (!hidden && count > 1) {
                            selected?.let { stateDescription = points[it].valueText + ", " + points[it].whenText }
                            customActions = listOf(
                                CustomAccessibilityAction(previousLabel) {
                                    onChange(((selected ?: count) - 1).coerceAtLeast(0))
                                    true
                                },
                                CustomAccessibilityAction(nextLabel) {
                                    onChange(((selected ?: -1) + 1).coerceAtMost(count - 1))
                                    true
                                },
                            )
                        }
                    }
                    .pointerInput(hidden, count, geometry.plotLeft, geometry.plotWidth) {
                        if (hidden || count < 2) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            onChange(geometry.indexAt(down.position.x, count))
                            var claimed = false
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                val dx = abs(change.position.x - down.position.x)
                                val dy = abs(change.position.y - down.position.y)
                                // A mostly vertical drag is the page scrolling: release and let the parent take it.
                                if (!claimed && dy > viewConfiguration.touchSlop && dy > dx) {
                                    onChange(null)
                                    return@awaitEachGesture
                                }
                                if (dx > viewConfiguration.touchSlop) claimed = true
                                if (claimed) change.consume()
                                onChange(geometry.indexAt(change.position.x, count))
                            }
                            onChange(null)
                        }
                    },
            ) {
                ChartCanvas(
                    geometry = geometry,
                    points = points,
                    hidden = hidden,
                    lineColor = lineColor,
                    selected = selected,
                    maxLabel = maxLabel,
                    minLabel = minLabel,
                    measurer = measurer,
                    labelStyle = labelStyle,
                )
                if (selected != null) {
                    ChartBubble(point = points[selected], centerX = geometry.xOf(selected, count), widthPx = widthPx)
                }
            }
            if (!hidden) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.xxs),
                    horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
                ) {
                    Text(
                        startLabel,
                        modifier = Modifier.weight(1f).clearAndSetSemantics {},
                        style = DaftarTheme.typography.caption,
                        color = colors.muted,
                        textAlign = TextAlign.Start,
                    )
                    Text(
                        endLabel,
                        modifier = Modifier.weight(1f).clearAndSetSemantics {},
                        style = DaftarTheme.typography.caption,
                        color = colors.muted,
                        textAlign = TextAlign.End,
                    )
                }
            }
        }
    }
}

/** The plot area and the value-to-pixel mapping, shared by drawing and by the press gesture. */
private class ChartGeometry(
    val widthPx: Int,
    reservePx: Float,
    dotPx: Float,
    val heightPx: Float,
    val topPx: Float,
    val bottomPx: Float,
    values: List<Double>,
) {
    val plotLeft = dotPx
    val plotWidth = (widthPx - reservePx - dotPx * 2).coerceAtLeast(1f)
    private val plotHeight = (heightPx - topPx - bottomPx).coerceAtLeast(1f)
    val low: Double
    val high: Double

    init {
        var mn = values.minOrNull() ?: 0.0
        var mx = values.maxOrNull() ?: 0.0
        // A minimum span keeps tiny changes from looking dramatic.
        val minSpan = abs(mx) * MIN_SPAN_SHARE
        if (mx - mn < minSpan) {
            val centre = (mx + mn) / 2
            mn = centre - minSpan / 2
            mx = centre + minSpan / 2
        }
        low = mn
        high = mx
    }

    fun xOf(index: Int, count: Int): Float = plotLeft + if (count < 2) 0f else plotWidth * index / (count - 1)

    fun yOf(value: Double): Float {
        val span = high - low
        val share = if (span > 0) ((value - low) / span).toFloat() else 0.5f
        return topPx + plotHeight * (1f - share)
    }

    fun indexAt(x: Float, count: Int): Int = (((x - plotLeft) / plotWidth) * (count - 1)).roundToInt().coerceIn(
        0,
        count - 1,
    )
}

@Composable
private fun ChartCanvas(
    geometry: ChartGeometry,
    points: List<DaftarChartPoint>,
    hidden: Boolean,
    lineColor: Color,
    selected: Int?,
    maxLabel: String,
    minLabel: String,
    measurer: TextMeasurer,
    labelStyle: androidx.compose.ui.text.TextStyle,
) {
    val colors = DaftarTheme.colors
    Canvas(modifier = Modifier.fillMaxWidth().height(ChartHeight)) {
        if (hidden || points.size < 2) {
            // Fixed and data-independent, so a hidden chart reveals nothing about the real values.
            val y = size.height * 0.62f
            drawLine(
                color = colors.line,
                start = Offset(0f, y),
                end = Offset(size.width, y),
                strokeWidth = 2.dp.toPx(),
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 7.dp.toPx())),
            )
            return@Canvas
        }
        val count = points.size
        val line = Path()
        points.forEachIndexed { i, p ->
            val x = geometry.xOf(i, count)
            val y = geometry.yOf(p.value)
            if (i == 0) line.moveTo(x, y) else line.lineTo(x, y)
        }
        val area = Path().apply {
            addPath(line)
            lineTo(geometry.xOf(count - 1, count), size.height)
            lineTo(geometry.xOf(0, count), size.height)
            close()
        }
        drawPath(
            area,
            Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), lineColor.copy(alpha = 0f)), 0f, size.height),
        )
        drawPath(line, lineColor, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        // The labels sit in the space reserved at the end edge.
        val maxLayout = measurer.measure(maxLabel, labelStyle)
        val minLayout = measurer.measure(minLabel, labelStyle)
        drawText(maxLayout, topLeft = Offset(size.width - maxLayout.size.width, 0f))
        drawText(minLayout, topLeft = Offset(size.width - minLayout.size.width, size.height - minLayout.size.height))
        val last = Offset(geometry.xOf(count - 1, count), geometry.yOf(points.last().value))
        drawCircle(colors.paper, DotRadius.toPx() + 2.dp.toPx(), last)
        drawCircle(lineColor, DotRadius.toPx(), last)
        if (selected != null) {
            val x = geometry.xOf(selected, count)
            drawLine(
                color = colors.muted,
                start = Offset(x, 0f),
                end = Offset(x, size.height),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())),
            )
            val marker = Offset(x, geometry.yOf(points[selected].value))
            drawCircle(colors.paper, 7.dp.toPx(), marker)
            drawCircle(lineColor, 5.dp.toPx(), marker)
        }
    }
}

/** The value and time of the scrubbed point, kept inside the chart's width. It never takes touches. */
@Composable
private fun ChartBubble(point: DaftarChartPoint, centerX: Float, widthPx: Int) {
    val colors = DaftarTheme.colors
    Column(
        modifier = Modifier
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                val x = (centerX - placeable.width / 2f).roundToInt().coerceIn(0, max(0, widthPx - placeable.width))
                layout(placeable.width, placeable.height) { placeable.place(IntOffset(x, 0)) }
            }
            .background(colors.ink, RoundedCornerShape(10.dp))
            .clearAndSetSemantics {}
            .padding(horizontal = 10.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            point.valueText,
            style = DaftarTheme.typography.quoteNumber.copy(fontWeight = FontWeight.SemiBold),
            color = colors.paper,
        )
        Text(point.whenText, style = DaftarTheme.typography.caption, color = colors.paper)
    }
}

/**
 * The chart's stand-in while there is nothing to draw: a dashed rounded box with the chart icon, a [title] and a
 * [subtitle], and optionally the single point's [valueText]. It grows with the font instead of fixing a height.
 */
@Composable
fun DaftarChartPlaceholder(title: String, subtitle: String, modifier: Modifier = Modifier, valueText: String? = null) {
    val colors = DaftarTheme.colors
    val dash = remember { floatArrayOf(18f, 12f) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 170.dp)
            .drawBehind {
                drawRoundRect(
                    color = colors.line,
                    size = Size(size.width, size.height),
                    cornerRadius = CornerRadius(16.dp.toPx()),
                    style = Stroke(1.5.dp.toPx(), pathEffect = PathEffect.dashPathEffect(dash)),
                )
            }
            .padding(DaftarSpacing.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs, Alignment.CenterVertically),
    ) {
        DaftarIcon(DaftarIcons.Chart, contentDescription = null, tint = colors.primary, size = 32.dp)
        Text(title, style = DaftarTheme.typography.ledgerTitle, color = colors.ink, textAlign = TextAlign.Center)
        Text(subtitle, style = DaftarTheme.typography.caption, color = colors.muted, textAlign = TextAlign.Center)
        if (valueText != null) {
            Text(valueText, style = DaftarTheme.typography.caption, color = colors.muted, textAlign = TextAlign.Center)
        }
    }
}
