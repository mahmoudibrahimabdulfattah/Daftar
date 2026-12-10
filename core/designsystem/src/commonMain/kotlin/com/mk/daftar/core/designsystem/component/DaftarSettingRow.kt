package com.mk.daftar.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.style.Style
import androidx.compose.foundation.style.rememberUpdatedStyleState
import androidx.compose.foundation.style.styleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarStyles
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import kotlin.math.max
import kotlin.math.min

/** The trailing control of a [DaftarSettingRow]. */
sealed interface DaftarSettingTrailing {
    /** A current value, such as "Light". With [onClick] the row opens something and shows a chevron. */
    data class Value(val text: String, val onClick: (() -> Unit)? = null) : DaftarSettingTrailing

    /** A value that opens another screen or action, such as "Change"; the whole row is the target. */
    data class Link(val text: String, val onClick: () -> Unit) : DaftarSettingTrailing

    /** A separate 48dp icon button for an action on the row itself (such as delete); the row is not a target. */
    data class Action(val icon: ImageVector, val contentDescription: String, val onClick: () -> Unit) :
        DaftarSettingTrailing

    /** Only a chevron: the row opens another screen. */
    data class Chevron(val onClick: () -> Unit) : DaftarSettingTrailing

    /** A status tag, with a chevron when [onClick] is set. */
    data class Tag(
        val label: String,
        val tone: DaftarStatusTone = DaftarStatusTone.Positive,
        val onClick: (() -> Unit)? = null,
    ) : DaftarSettingTrailing

    /** A toggle; the whole row toggles. [label] is kept for callers and names the switch for screen readers. */
    data class Switch(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
        val label: String,
        val enabled: Boolean = true,
    ) : DaftarSettingTrailing

    /** An inline choice among a few options. Icon-only options use [options] as their content descriptions. */
    data class Segmented(
        val options: List<String>,
        val selectedIndex: Int,
        val onSelect: (Int) -> Unit,
        val icons: List<ImageVector>? = null,
        /** Labels that are long words: the choice takes the full row width, under the title, instead of icon width. */
        val fullWidth: Boolean = false,
    ) : DaftarSettingTrailing
}

private val GroupShape = RoundedCornerShape(18.dp)
private val RowGap = 12.dp
private val StackGap = 6.dp

/** A rounded card that holds [DaftarSettingRow]s. Give the last row `showDivider = false`. */
@Composable
fun DaftarSettingGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = DaftarTheme.colors
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(GroupShape)
            .background(colors.surface)
            .border(1.dp, colors.line, GroupShape),
        content = content,
    )
}

/**
 * A preference row: an optional icon tile, the title, and a trailing value, tag, switch or inline choice. The whole row
 * is the touch target (except an inline choice, whose segments are). Rows are at least 60dp and grow with the text.
 * When the trailing part does not fit beside the title (large fonts, narrow screens) it moves below the title.
 */
@Composable
fun DaftarSettingRow(
    title: String,
    trailing: DaftarSettingTrailing,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leadingIcon: ImageVector? = null,
    showDivider: Boolean = true,
    style: Style = Style,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val interactionSource = remember { MutableInteractionSource() }
    val styleState = rememberUpdatedStyleState(interactionSource)
    val fontScale = LocalDensity.current.fontScale
    val switch = trailing as? DaftarSettingTrailing.Switch
    val action: (() -> Unit)? = when (trailing) {
        is DaftarSettingTrailing.Value -> trailing.onClick
        is DaftarSettingTrailing.Link -> trailing.onClick
        is DaftarSettingTrailing.Chevron -> trailing.onClick
        is DaftarSettingTrailing.Tag -> trailing.onClick
        else -> null
    }
    val enabled = switch?.enabled ?: true
    val interaction = when {
        switch != null -> Modifier.actionCursor(enabled).toggleable(
            value = switch.checked,
            interactionSource = interactionSource,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = switch.onCheckedChange,
        )

        action != null -> Modifier.actionCursor().clickable(
            interactionSource = interactionSource,
            role = Role.Button,
            onClick = action,
        )

        else -> Modifier
    }
    Column(modifier = modifier.fillMaxWidth()) {
        SettingRowLayout(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 60.dp)
                .then(interaction)
                .styleable(styleState, DaftarStyles.settingRow, style)
                .padding(horizontal = 14.dp),
            minTitleWidth = (120 * fontScale).dp,
            leading = leadingIcon?.let { icon ->
                {
                    Box(
                        modifier = Modifier
                            .size((36 * fontScale.coerceIn(1f, 1.4f)).dp)
                            .background(colors.soft, DaftarTheme.shapes.tile),
                        contentAlignment = Alignment.Center,
                    ) {
                        DaftarIcon(icon, contentDescription = null, tint = colors.primary)
                    }
                }
            },
            title = {
                Column {
                    Text(title, style = typography.settingTitle, color = colors.ink)
                    if (subtitle != null) Text(subtitle, style = typography.rowSubtitle, color = colors.muted)
                }
            },
            trailing = { SettingTrailingContent(trailing, interactionSource, fontScale) },
        )
        if (showDivider) HorizontalDivider(color = colors.line, thickness = 1.dp)
    }
}

@Composable
private fun SettingTrailingContent(
    trailing: DaftarSettingTrailing,
    interactionSource: MutableInteractionSource,
    fontScale: Float,
) {
    when (trailing) {
        is DaftarSettingTrailing.Value -> ValueWithChevron(trailing.text, trailing.onClick != null)

        is DaftarSettingTrailing.Link -> ValueWithChevron(trailing.text, true)

        is DaftarSettingTrailing.Chevron -> RowChevron()

        is DaftarSettingTrailing.Action -> DaftarIconButton(
            onClick = trailing.onClick,
            icon = trailing.icon,
            contentDescription = trailing.contentDescription,
        )

        is DaftarSettingTrailing.Tag -> Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DaftarStatusTag(trailing.label, tone = trailing.tone)
            if (trailing.onClick != null) RowChevron()
        }

        is DaftarSettingTrailing.Switch -> DaftarSwitchVisual(trailing.checked, trailing.enabled, interactionSource)

        is DaftarSettingTrailing.Segmented -> DaftarSegmentedControl(
            options = trailing.options,
            selectedIndex = trailing.selectedIndex,
            onSelect = trailing.onSelect,
            icons = trailing.icons,
            modifier = if (trailing.fullWidth) {
                Modifier.fillMaxWidth()
            } else {
                Modifier.width((trailing.options.size * 52 * max(1f, fontScale)).dp)
            },
        )
    }
}

@Composable
private fun ValueWithChevron(text: String, chevron: Boolean) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = DaftarTheme.typography.fineText, color = DaftarTheme.colors.muted)
        if (chevron) RowChevron()
    }
}

@Composable
private fun RowChevron() {
    DaftarIcon(
        DaftarIcons.Chevron,
        contentDescription = null,
        tint = DaftarTheme.colors.muted,
        size = 18.dp,
        mirrorInRtl = true,
    )
}

/** Icon, title and trailing on one line; the trailing drops under the title when the title would get too narrow. */
@Composable
private fun SettingRowLayout(
    minTitleWidth: Dp,
    leading: (@Composable () -> Unit)?,
    title: @Composable () -> Unit,
    trailing: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Layout(
        content = {
            if (leading != null) Box(Modifier.layoutId("lead")) { leading() }
            Box(Modifier.layoutId("title")) { title() }
            Box(Modifier.layoutId("trail")) { trailing() }
        },
        modifier = modifier,
    ) { measurables, c ->
        val gap = RowGap.roundToPx()
        val stackGap = StackGap.roundToPx()
        val lead = measurables.firstOrNull { it.layoutId == "lead" }?.measure(Constraints())
        val leadW = lead?.let { it.width + gap } ?: 0
        val avail = c.maxWidth - leadW
        val titleM = measurables.first { it.layoutId == "title" }
        val trail = measurables.first { it.layoutId == "trail" }.measure(Constraints(maxWidth = avail))
        val ideal = titleM.maxIntrinsicWidth(Int.MAX_VALUE)
        val sideBySide = avail - trail.width - gap >= min(ideal, minTitleWidth.roundToPx())
        val titleP = titleM.measure(Constraints(maxWidth = if (sideBySide) avail - trail.width - gap else avail))
        val content = if (sideBySide) max(titleP.height, trail.height) else titleP.height + stackGap + trail.height
        val height = max(max(content, lead?.height ?: 0), c.minHeight)
        layout(c.maxWidth, height) {
            lead?.placeRelative(0, (height - lead.height) / 2)
            val top = (height - content) / 2
            if (sideBySide) {
                titleP.placeRelative(leadW, (height - titleP.height) / 2)
                trail.placeRelative(c.maxWidth - trail.width, (height - trail.height) / 2)
            } else {
                titleP.placeRelative(leadW, top)
                trail.placeRelative(leadW, top + titleP.height + stackGap)
            }
        }
    }
}
