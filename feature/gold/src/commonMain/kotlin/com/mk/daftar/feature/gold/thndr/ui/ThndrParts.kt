@file:OptIn(ExperimentalMaterial3Api::class)

package com.mk.daftar.feature.gold.thndr.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mk.daftar.core.designsystem.component.DaftarAmount
import com.mk.daftar.core.designsystem.component.DaftarCard
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarIconButton
import com.mk.daftar.core.designsystem.component.DaftarNotePanel
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.balance_hidden
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.thndr.SaleComparison
import com.mk.daftar.core.domain.thndr.effectiveCostPerGram
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.feature.gold.resources.Res
import com.mk.daftar.feature.gold.resources.thndr_common_unit_egp
import com.mk.daftar.feature.gold.resources.thndr_compare_choose
import com.mk.daftar.feature.gold.resources.thndr_compare_cost
import com.mk.daftar.feature.gold.resources.thndr_compare_option
import com.mk.daftar.feature.gold.resources.thndr_compare_unavailable
import com.mk.daftar.feature.gold.resources.thndr_if_sold_even
import com.mk.daftar.feature.gold.resources.thndr_if_sold_loss
import com.mk.daftar.feature.gold.resources.thndr_if_sold_profit
import com.mk.daftar.feature.gold.resources.thndr_info_be_body
import com.mk.daftar.feature.gold.resources.thndr_info_be_example
import com.mk.daftar.feature.gold.resources.thndr_info_be_title
import com.mk.daftar.feature.gold.resources.thndr_info_close
import com.mk.daftar.feature.gold.resources.thndr_info_spread_body
import com.mk.daftar.feature.gold.resources.thndr_info_spread_example
import com.mk.daftar.feature.gold.resources.thndr_info_spread_note
import com.mk.daftar.feature.gold.resources.thndr_info_spread_title
import com.mk.daftar.feature.gold.resources.thndr_info_unrealized_body
import com.mk.daftar.feature.gold.resources.thndr_result_comparison
import com.mk.daftar.feature.gold.thndr.ResultSign
import com.mk.daftar.feature.gold.thndr.ifSoldLine
import com.mk.daftar.feature.gold.thndr.isolated
import com.mk.daftar.feature.gold.thndr.resultSign
import com.mk.daftar.feature.gold.thndr.thndrGrams
import com.mk.daftar.feature.gold.thndr.thndrMoney
import com.mk.daftar.feature.gold.thndr.thndrSignedMoney
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.stringResource

/** The profit colour: primary for a gain, error for a loss, muted when it is even. Never colour alone: the sign is text. */
@Composable
internal fun ResultSign.color(): Color = when (this) {
    ResultSign.Profit -> DaftarTheme.colors.primary
    ResultSign.Loss -> DaftarTheme.colors.error
    ResultSign.Neutral -> DaftarTheme.colors.muted
}

/** A bordered group of label and figure rows. */
@Composable
internal fun ThndrFigureGroup(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    DaftarCard(modifier = modifier, content = content)
}

/** One row of a [ThndrFigureGroup]: a muted label and its figure at the end. [amount] null reads as a dash. */
@Composable
internal fun ThndrFigureRow(
    label: String,
    amount: String?,
    modifier: Modifier = Modifier,
    unit: String = stringResource(Res.string.thndr_common_unit_egp),
    color: Color = DaftarTheme.colors.ink,
    hidden: Boolean = false,
    strong: Boolean = false,
    divider: Boolean = true,
) {
    val typography = DaftarTheme.typography
    Column(modifier = modifier.fillMaxWidth()) {
        if (divider) HorizontalDivider(color = DaftarTheme.colors.line, thickness = 1.dp)
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = DaftarSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        ) {
            Text(
                text = label,
                style = if (strong) typography.ledgerTitle else typography.supportingBody,
                color = if (strong) DaftarTheme.colors.ink else DaftarTheme.colors.muted,
                modifier = Modifier.weight(1f),
            )
            DaftarAmount(
                amount = amount,
                unit = unit,
                masked = hidden,
                maskedDescription = stringResource(DesignRes.string.balance_hidden),
                style = typography.ledgerValue,
                color = color,
            )
        }
    }
}

/**
 * The break-even highlight, the one place gold's brass colour marks something other than gold itself on these screens.
 * [onInfo] opens the explanation; null hides the icon.
 */
@Composable
internal fun BreakEvenBlock(
    title: String,
    figure: @Composable () -> Unit,
    note: String,
    modifier: Modifier = Modifier,
    infoLabel: String? = null,
    onInfo: (() -> Unit)? = null,
) {
    val colors = DaftarTheme.colors
    val shape = DaftarTheme.shapes.surface
    val hasInfo = onInfo != null && infoLabel != null
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.goldSoft)
            .border(1.5.dp, colors.gold, shape)
            .padding(start = DaftarSpacing.md, top = DaftarSpacing.sm, bottom = DaftarSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = title,
                style = DaftarTheme.typography.noteBody,
                color = colors.gold,
                modifier = Modifier.weight(1f).padding(end = if (hasInfo) 0.dp else DaftarSpacing.md),
            )
            if (onInfo != null && infoLabel != null) {
                DaftarIconButton(onClick = onInfo, icon = DaftarIcons.Info, contentDescription = infoLabel)
            }
        }
        Column(modifier = Modifier.padding(end = DaftarSpacing.md), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            figure()
            Text(text = note, style = DaftarTheme.typography.fineText, color = colors.gold)
        }
    }
}

/** A dashed outline marks a figure that is an estimate, never a record. */
@Composable
internal fun EstimateBlock(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val line = DaftarTheme.colors.muted
    val radius = 16.dp
    Column(
        modifier = modifier
            .fillMaxWidth()
            .drawBehind {
                drawRoundRect(
                    color = line,
                    cornerRadius = CornerRadius(radius.toPx()),
                    style = Stroke(
                        width = 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f)),
                    ),
                )
            }
            .padding(horizontal = DaftarSpacing.md, vertical = DaftarSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs),
        content = content,
    )
}

/** A profit or loss result: a soft fill in the result's colour with the label and figure on it. */
@Composable
internal fun ResultBlock(
    sign: ResultSign,
    label: String,
    modifier: Modifier = Modifier,
    fine: String? = null,
    figure: @Composable () -> Unit,
) {
    val colors = DaftarTheme.colors
    val shape = DaftarTheme.shapes.surface
    val fill = when (sign) {
        ResultSign.Profit -> colors.soft
        ResultSign.Loss -> colors.errorSoft
        ResultSign.Neutral -> colors.surface
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(fill)
            .then(if (sign == ResultSign.Neutral) Modifier.border(1.dp, colors.line, shape) else Modifier)
            .padding(horizontal = DaftarSpacing.md, vertical = DaftarSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = label, style = DaftarTheme.typography.noteBody, color = sign.color())
        figure()
        if (fine != null) Text(text = fine, style = DaftarTheme.typography.fineText, color = sign.color())
    }
}

/** The warning note beside the calculator's estimate. */
@Composable
internal fun ThndrWarning(text: String, modifier: Modifier = Modifier) {
    DaftarNotePanel(modifier = modifier, tone = DaftarNoteTone.Warning, icon = DaftarIcons.Alert) { Text(text) }
}

/** The explanation sheet behind every info icon: break-even, then the ask, bid and spread. */
@Composable
internal fun ThndrInfoSheet(onDismiss: () -> Unit) {
    val typography = DaftarTheme.typography
    val colors = DaftarTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DaftarSpacing.lg)
                .padding(bottom = DaftarSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.thndr_info_be_title),
                style = typography.sectionHeading,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(Res.string.thndr_info_be_body), style = typography.body)
            DaftarNotePanel { Text(stringResource(Res.string.thndr_info_be_example), style = typography.fineText) }
            Text(
                text = stringResource(Res.string.thndr_info_spread_title),
                style = typography.sectionHeading,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(Res.string.thndr_info_spread_body), style = typography.body)
            DaftarNotePanel { Text(stringResource(Res.string.thndr_info_spread_example), style = typography.fineText) }
            Text(stringResource(Res.string.thndr_info_spread_note), style = typography.body)
            PrimaryButton(onClick = onDismiss, fullWidth = true) { Text(stringResource(Res.string.thndr_info_close)) }
        }
    }
}

/**
 * The "if you sold now" line. Its words carry the sign and its figures are magnitudes, each an isolated left-to-right run.
 * While values are hidden the whole line is [hiddenText]: the word alone would reveal a profit or a loss.
 */
@Composable
internal fun ifSoldText(profit: Decimal, percent: Decimal?, egp: String, hidden: Boolean, hiddenText: String): String {
    if (hidden) return hiddenText
    val line = ifSoldLine(profit, percent, egp)
    return when (line.sign) {
        ResultSign.Loss -> stringResource(Res.string.thndr_if_sold_loss, line.money, line.percent)
        ResultSign.Profit -> stringResource(Res.string.thndr_if_sold_profit, line.money, line.percent)
        ResultSign.Neutral -> stringResource(Res.string.thndr_if_sold_even)
    }
}

/** The explanation behind the unrealized line's info icon. */
@Composable
internal fun ThndrUnrealizedInfoSheet(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DaftarTheme.colors.surface,
        contentColor = DaftarTheme.colors.ink,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DaftarSpacing.lg)
                .padding(bottom = DaftarSpacing.xl),
            verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        ) {
            Text(stringResource(Res.string.thndr_info_unrealized_body), style = DaftarTheme.typography.body)
            PrimaryButton(onClick = onDismiss, fullWidth = true) { Text(stringResource(Res.string.thndr_info_close)) }
        }
    }
}

/** The comparison line's colour: green for a gain, red for a loss, muted when hidden, even or unavailable. */
@Composable
internal fun comparisonColor(comparison: SaleComparison, hidden: Boolean): Color = when {
    hidden || comparison !is SaleComparison.Result -> DaftarTheme.colors.muted
    else -> comparison.amount.resultSign().color()
}

/**
 * The comparison line: "versus buy on [date]" with the signed amount, or "comparison unavailable". The amount is
 * [hiddenText] while values are hidden, so the sign never shows.
 */
@Composable
internal fun comparisonText(
    comparison: SaleComparison,
    saleDate: LocalDate,
    hidden: Boolean,
    hiddenText: String,
): String = when (comparison) {
    is SaleComparison.Result -> stringResource(
        Res.string.thndr_result_comparison,
        thndrCompareDateText(comparison.buy.tradedOn, saleDate),
        if (hidden) hiddenText else comparison.amount.thndrSignedMoney(),
    )

    SaleComparison.Unavailable -> stringResource(Res.string.thndr_compare_unavailable)
}

/** The buy as the field and each option name it: its date, grams times price, and what a gram cost with the fee. */
@Composable
internal fun compareOptionText(buy: ThndrGoldTrade): String = stringResource(
    Res.string.thndr_compare_option,
    thndrDateText(buy.tradedOn),
    buy.grams.thndrGrams(),
    buy.pricePerGram.thndrMoney(),
)

/** A single-choice sheet of the buys a sale may be compared with, newest first. Choosing one closes it. */
@Composable
internal fun ThndrCompareSheet(
    buys: List<ThndrGoldTrade>,
    selectedId: ThndrGoldTradeId?,
    onPick: (ThndrGoldTradeId) -> Unit,
    onDismiss: () -> Unit,
) {
    val typography = DaftarTheme.typography
    val colors = DaftarTheme.colors
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.surface,
        contentColor = colors.ink,
    ) {
        Column(
            modifier = Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DaftarSpacing.lg)
                .padding(bottom = DaftarSpacing.xl),
        ) {
            Text(
                text = stringResource(Res.string.thndr_compare_choose),
                style = typography.sectionHeading,
                modifier = Modifier.padding(bottom = DaftarSpacing.xs).semantics { heading() },
            )
            buys.forEach { buy ->
                val selected = buy.id == selectedId
                HorizontalDivider(color = colors.line, thickness = 1.dp)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(buy.id) })
                        .padding(vertical = DaftarSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(compareOptionText(buy), style = typography.ledgerTitle, color = colors.ink)
                        Text(
                            text = stringResource(
                                Res.string.thndr_compare_cost,
                                buy.effectiveCostPerGram().thndrMoney(),
                            ),
                            style = typography.rowSubtitle,
                            color = colors.muted,
                        )
                    }
                    if (selected) {
                        DaftarIcon(icon = DaftarIcons.Check, contentDescription = null, tint = colors.primary)
                    }
                }
            }
        }
    }
}
