package com.mk.daftar.core.designsystem.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarStyles
import com.mk.daftar.core.designsystem.theme.DaftarTheme

/**
 * One option among two to four, drawn as a card: an [icon] or a short [glyph] (such as "A"), and the [label]. The
 * whole card is the touch target. The selected card is soft with primary, semibold text. Place cards in a
 * [DaftarChoiceGroup], which shares the width and falls back to a column when the labels do not fit a row.
 */
@Composable
fun DaftarChoiceCard(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: Style = Style,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    glyph: String? = null,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val styleState = rememberUpdatedStyleState(interactionSource) {
        it.isSelected = selected
        it.isEnabled = enabled
    }
    val tint = if (selected) colors.primary else colors.ink
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = DaftarSpacing.touch)
            .actionCursor(enabled)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .styleable(styleState, DaftarStyles.choiceCard, style)
            .focusRing(styleState.isFocused, DaftarTheme.shapes.control, colors.gold),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xs, Alignment.CenterVertically),
    ) {
        if (icon != null) {
            DaftarIcon(icon, contentDescription = null, tint = tint, size = CHOICE_ICON_SIZE)
        }
        if (glyph != null) {
            Text(text = glyph, style = typography.screenHeading, color = tint, textAlign = TextAlign.Center)
        }
        Text(
            text = label,
            style = typography.segmentLabel.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
            color = tint,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Lays the cards of one choice side by side, each the same width and height, when every card's longest word fits its
 * share of the width. Otherwise the cards stack in a column, so a large font or a narrow screen never clips a label.
 */
@Composable
fun DaftarChoiceGroup(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content = content, modifier = modifier.selectableGroup()) { measurables, constraints ->
        val gap = DaftarSpacing.xs.roundToPx()
        val width = constraints.maxWidth
        val slot = (width - gap * (measurables.size - 1)) / measurables.size
        val sideBySide = measurables.all { it.minIntrinsicWidth(Constraints.Infinity) <= slot }
        if (sideBySide) {
            val height = measurables.maxOf { it.minIntrinsicHeight(slot) }
            val placeables = measurables.map { it.measure(Constraints.fixed(slot, height)) }
            layout(width, height) {
                placeables.forEachIndexed { index, placeable -> placeable.placeRelative(index * (slot + gap), 0) }
            }
        } else {
            val placeables = measurables.map { it.measure(Constraints(minWidth = width, maxWidth = width)) }
            val height = placeables.sumOf { it.height } + gap * (placeables.size - 1)
            layout(width, height) {
                var y = 0
                for (placeable in placeables) {
                    placeable.placeRelative(0, y)
                    y += placeable.height + gap
                }
            }
        }
    }
}

private val CHOICE_ICON_SIZE = 28.dp
