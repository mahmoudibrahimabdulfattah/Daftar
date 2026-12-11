package com.mk.daftar.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.rememberUpdatedStyleState
import androidx.compose.foundation.style.styleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.theme.DaftarStyles
import com.mk.daftar.core.designsystem.theme.DaftarTheme

/**
 * Single choice among a few equal options, such as EGP / USD or Light / Dark. Segments share one bordered
 * strip with hairline dividers. The selected segment is soft with primary, semibold text.
 */
@Composable
fun DaftarSegmentedControl(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    enabled: Boolean = true,
    icons: List<ImageVector>? = null,
) {
    val colors = DaftarTheme.colors
    val styleState = rememberUpdatedStyleState(null) { it.isEnabled = enabled }
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    val labelStyle = DaftarTheme.typography.segmentLabel.copy(fontWeight = FontWeight.SemiBold)
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        // Labels are never broken mid-word: one row if every label fits on one line, else rows of two, else one each.
        val perRow = if (icons != null || options.size < 2) {
            options.size.coerceAtLeast(1)
        } else {
            val widths = options.map {
                measurer.measure(it, labelStyle, softWrap = false, maxLines = 1).size.width / density.density
            }
            val available = maxWidth.value - SEGMENT_STRIP_SLACK
            val padding = SEGMENT_HORIZONTAL_PADDING
            when {
                widths.all { it + padding <= available / options.size } -> options.size
                widths.all { it + padding <= available / 2 } -> 2
                else -> 1
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup()
                .styleable(styleState, DaftarStyles.segmentedControl, style),
        ) {
            options.indices.chunked(perRow).forEachIndexed { rowIndex, rowIndices ->
                if (rowIndex > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(colors.line))
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    rowIndices.forEachIndexed { column, index ->
                        if (column > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(colors.line))
                        DaftarSegment(
                            label = options[index],
                            icon = icons?.getOrNull(index),
                            selected = index == selectedIndex,
                            enabled = enabled,
                            onClick = { onSelect(index) },
                        )
                    }
                }
            }
        }
    }
}

private const val SEGMENT_HORIZONTAL_PADDING = 12f
private const val SEGMENT_STRIP_SLACK = 6f

@Composable
private fun RowScope.DaftarSegment(
    label: String,
    icon: ImageVector?,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val styleState = rememberUpdatedStyleState(interactionSource) {
        it.isSelected = selected
        it.isEnabled = enabled
    }
    Box(
        modifier = Modifier
            .weight(1f)
            .defaultMinSize(minHeight = 48.dp)
            .actionCursor(enabled).selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .semantics { if (icon != null) contentDescription = label }
            // Drawn from [selected] directly: an animated style state could leave the old segment soft when the theme
            // itself changes under the tap, so two segments looked selected.
            .background(if (selected) colors.soft else Color.Transparent)
            .styleable(styleState, DaftarStyles.segment)
            .focusRing(styleState.isFocused, RectangleShape, colors.gold),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) {
            DaftarIcon(
                icon,
                contentDescription = null,
                tint = if (selected) colors.primary else colors.ink,
                size = 18.dp,
            )
        } else {
            Text(
                text = label,
                style = typography.segmentLabel.copy(
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                ),
                color = if (selected) colors.primary else colors.ink,
            )
        }
    }
}
