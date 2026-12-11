package com.mk.daftar.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme

/**
 * The change of a range as a pill: an arrow ([icon], or a neutral dash when null) and the signed [text], then the
 * period word [period] beside it. They wrap onto two lines at large fonts. The sign and the arrow carry the direction,
 * never the colour alone.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DaftarChangeChip(
    text: String,
    tone: DaftarChartTone,
    period: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
) {
    val colors = DaftarTheme.colors
    val (background, content) = when (tone) {
        DaftarChartTone.Up -> colors.soft to colors.primary
        DaftarChartTone.Down -> colors.errorSoft to colors.error
        DaftarChartTone.Flat -> colors.soft to colors.muted
    }
    FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier.clip(RoundedCornerShape(999.dp)).background(background)
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs),
        ) {
            if (icon != null) {
                DaftarIcon(icon, contentDescription = null, tint = content, size = DaftarSpacing.smallIconSize)
            } else {
                Box(Modifier.width(10.dp).height(2.dp).background(content, RoundedCornerShape(1.dp)))
            }
            Text(
                text,
                style = DaftarTheme.typography.quoteNumber.copy(fontWeight = FontWeight.Medium),
                color = content,
            )
        }
        Text(period, style = DaftarTheme.typography.caption, color = colors.muted)
    }
}

/**
 * One asset category as a whole-card button: its icon tile, name with [share], and [amount]. [amount] is a ready
 * [DaftarAmount] so the caller owns masking. The card grows with the font; it never fixes a text height.
 */
@Composable
fun DaftarCategoryCard(
    title: String,
    share: String?,
    icon: ImageVector,
    tone: DaftarTileTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    amount: @Composable () -> Unit,
) {
    val colors = DaftarTheme.colors
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .actionCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .heightIn(min = 112.dp)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DaftarTileIcon(icon = icon, contentDescription = null, tone = tone)
        Column {
            Text(title, style = DaftarTheme.typography.rowSubtitle, color = colors.muted)
            if (share != null) Text(share, style = DaftarTheme.typography.caption, color = colors.muted)
        }
        ProvideContent(colors.ink, DaftarTheme.typography.ledgerValue) { amount() }
    }
}

/**
 * Cards in two equal columns, or one when two would be too narrow for the width and font size (the minimum card width
 * grows with the font scale). Cards of a row share a height.
 */
@Composable
fun DaftarCardGrid(items: List<@Composable (Modifier) -> Unit>, modifier: Modifier = Modifier) {
    val gap = 10.dp
    val minCard = 128.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
    androidx.compose.foundation.layout.BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= minCard * 2 + gap) 2 else 1
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            items.chunked(columns).forEach { rowItems ->
                Row(
                    modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                    horizontalArrangement = Arrangement.spacedBy(gap),
                ) {
                    rowItems.forEach { item ->
                        Box(Modifier.weight(1f)) { item(Modifier.fillMaxHeight().fillMaxWidth()) }
                    }
                    repeat(columns - rowItems.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * A compact whole-card row: an icon, one wrapping line of [text] and a chevron. [warm] gives the gold-soft look the
 * zakat reminder uses.
 */
@Composable
fun DaftarNavCard(
    text: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    warm: Boolean = false,
) {
    val colors = DaftarTheme.colors
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (warm) colors.goldSoft else colors.surface)
            .border(1.dp, if (warm) colors.goldSoft else colors.line, shape)
            .actionCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = 60.dp)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DaftarIcon(icon, contentDescription = null, tint = if (warm) colors.gold else colors.primary)
        Text(text, modifier = Modifier.weight(1f), style = DaftarTheme.typography.ledgerTitle, color = colors.ink)
        DaftarIcon(DaftarIcons.Chevron, contentDescription = null, tint = colors.muted, mirrorInRtl = true)
    }
}

/**
 * One price as a compact whole-card target: a small identity tile ([leading]) beside a muted [label] over its
 * [value]. Laid out with [DaftarCardGrid] so the cards always fill the width; nothing has a fixed text height.
 */
@Composable
fun DaftarPriceCard(
    label: String,
    value: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
) {
    val colors = DaftarTheme.colors
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(colors.surface)
            .border(1.dp, colors.line, shape)
            .actionCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) {}
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leading()
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = DaftarTheme.typography.caption, color = colors.muted)
            Text(
                "\u2066$value\u2069",
                style = DaftarTheme.typography.quoteNumber.copy(fontWeight = FontWeight.SemiBold),
                color = colors.ink,
            )
        }
    }
}

/** The small tile for a price card. */
val DaftarPriceTileSize = 32.dp

/** The line under the price cards: a clock and when prices were updated, or an alert while they need attention. */
@Composable
fun DaftarUpdatedRow(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, attention: Boolean = false) {
    val colors = DaftarTheme.colors
    val tint = if (attention) colors.warning else colors.muted
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .actionCursor()
            .clickable(role = Role.Button, onClick = onClick)
            .heightIn(min = DaftarSpacing.touch)
            .padding(horizontal = DaftarSpacing.xxs, vertical = DaftarSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
    ) {
        DaftarIcon(
            if (attention) DaftarIcons.Alert else DaftarIcons.Clock,
            contentDescription = null,
            tint = tint,
            size = DaftarSpacing.smallIconSize,
        )
        Text(text, style = DaftarTheme.typography.caption, color = tint, modifier = Modifier.weight(1f))
    }
}
