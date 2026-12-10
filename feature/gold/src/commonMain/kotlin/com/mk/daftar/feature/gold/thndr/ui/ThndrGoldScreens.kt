package com.mk.daftar.feature.gold.thndr.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarAmount
import com.mk.daftar.core.designsystem.component.DaftarCard
import com.mk.daftar.core.designsystem.component.DaftarEmptyState
import com.mk.daftar.core.designsystem.component.DaftarFooterAction
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarIconButton
import com.mk.daftar.core.designsystem.component.DaftarLedgerRow
import com.mk.daftar.core.designsystem.component.DaftarNotePanel
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarSkeleton
import com.mk.daftar.core.designsystem.component.DaftarStatusTag
import com.mk.daftar.core.designsystem.component.DaftarStatusTone
import com.mk.daftar.core.designsystem.component.DaftarTopBar
import com.mk.daftar.core.designsystem.component.OutlineButton
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.balance_hidden
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.navigation.LeaveRequest
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.ui.mvi.CollectEffects
import com.mk.daftar.core.ui.shell.DesktopWidths
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.desktopPage
import com.mk.daftar.core.ui.shell.pageScroll
import com.mk.daftar.feature.gold.GoldEffect
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.resources.Res
import com.mk.daftar.feature.gold.resources.thndr_break_even_info
import com.mk.daftar.feature.gold.resources.thndr_break_even_none
import com.mk.daftar.feature.gold.resources.thndr_break_even_note
import com.mk.daftar.feature.gold.resources.thndr_break_even_title
import com.mk.daftar.feature.gold.resources.thndr_buy
import com.mk.daftar.feature.gold.resources.thndr_calc_card_body
import com.mk.daftar.feature.gold.resources.thndr_calc_card_title
import com.mk.daftar.feature.gold.resources.thndr_card_empty_body
import com.mk.daftar.feature.gold.resources.thndr_card_empty_title
import com.mk.daftar.feature.gold.resources.thndr_card_price_note
import com.mk.daftar.feature.gold.resources.thndr_card_subtitle
import com.mk.daftar.feature.gold.resources.thndr_card_unvalued
import com.mk.daftar.feature.gold.resources.thndr_common_load_failed
import com.mk.daftar.feature.gold.resources.thndr_common_unit_egp
import com.mk.daftar.feature.gold.resources.thndr_empty_message
import com.mk.daftar.feature.gold.resources.thndr_empty_title
import com.mk.daftar.feature.gold.resources.thndr_gold_title
import com.mk.daftar.feature.gold.resources.thndr_no_price
import com.mk.daftar.feature.gold.resources.thndr_operations
import com.mk.daftar.feature.gold.resources.thndr_price_line
import com.mk.daftar.feature.gold.resources.thndr_realized_profit
import com.mk.daftar.feature.gold.resources.thndr_record_buy
import com.mk.daftar.feature.gold.resources.thndr_record_sell
import com.mk.daftar.feature.gold.resources.thndr_remaining_cost
import com.mk.daftar.feature.gold.resources.thndr_result_average
import com.mk.daftar.feature.gold.resources.thndr_sell
import com.mk.daftar.feature.gold.resources.thndr_trade_line
import com.mk.daftar.feature.gold.resources.thndr_unrealized_info
import com.mk.daftar.feature.gold.resources.thndr_value_label
import com.mk.daftar.feature.gold.thndr.ResultSign
import com.mk.daftar.feature.gold.thndr.ThndrGoldCard
import com.mk.daftar.feature.gold.thndr.ThndrGoldIntent
import com.mk.daftar.feature.gold.thndr.ThndrGoldUiState
import com.mk.daftar.feature.gold.thndr.ThndrGoldViewModel
import com.mk.daftar.feature.gold.thndr.ThndrTradeRow
import com.mk.daftar.feature.gold.thndr.isolated
import com.mk.daftar.feature.gold.thndr.resultSign
import com.mk.daftar.feature.gold.thndr.thndrGrams
import com.mk.daftar.feature.gold.thndr.thndrMoney
import com.mk.daftar.feature.gold.thndr.thndrSignedMoney
import com.mk.daftar.feature.gold.ui.VisibilityToggle
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The Thndr gold screen: position, break-even and the ledger. Editors, the calculator and back go through the shell. */
@Composable
fun ThndrGoldScreen(modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: ThndrGoldViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEffects(viewModel.effects) { effect ->
        if (effect is GoldEffect.Navigate) navigator.goTo(effect.route)
    }
    ThndrGoldContent(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = { navigator.requestLeave(LeaveRequest.Back) },
        modifier = modifier,
    )
}

/** The screen as it is drawn. Grams, values, costs and trade figures are masked while values are hidden. */
@Composable
fun ThndrGoldContent(
    state: ThndrGoldUiState,
    onIntent: (ThndrGoldIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val hiddenText = stringResource(DesignRes.string.balance_hidden)
    val egp = stringResource(Res.string.thndr_common_unit_egp)
    var showInfo by remember { mutableStateOf(false) }
    var showUnrealizedInfo by remember { mutableStateOf(false) }
    ShellScreen(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DaftarTopBar(
                title = stringResource(Res.string.thndr_gold_title),
                onBack = onBack,
                backLabel = stringResource(DesignRes.string.btn_back),
                actions = { VisibilityToggle(hidden = state.hidden) { onIntent(ThndrGoldIntent.ToggleHidden) } },
            )
            Column(
                modifier = Modifier
                    .desktopPage(DesktopWidths.Page)
                    .weight(1f)
                    .fillMaxWidth()
                    .pageScroll(rememberScrollState())
                    .padding(horizontal = DaftarSpacing.md),
                verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
            ) {
                when (state.phase) {
                    GoldPhase.Loading -> repeat(3) { DaftarSkeleton() }

                    GoldPhase.Locked, GoldPhase.Missing, GoldPhase.Empty -> Unit

                    is GoldPhase.Failed -> DaftarNotePanel(
                        tone = DaftarNoteTone.Error,
                        icon = DaftarIcons.Alert,
                    ) {
                        Text(stringResource(Res.string.thndr_common_load_failed))
                    }

                    GoldPhase.Ready -> {
                        val sign = state.profit?.resultSign() ?: ResultSign.Neutral
                        Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
                            Text(
                                text = stringResource(
                                    Res.string.thndr_value_label,
                                    if (state.hidden) hiddenText else state.grams.thndrGrams().isolated(),
                                ),
                                style = typography.fineText,
                                color = colors.muted,
                            )
                            DaftarAmount(
                                amount = state.value?.thndrMoney(),
                                unit = egp,
                                masked = state.hidden,
                                maskedDescription = hiddenText,
                                style = typography.heroAmount,
                            )
                            state.profit?.let { profit ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = ifSoldText(profit, state.profitPercent, egp, state.hidden, hiddenText),
                                        style = typography.ledgerValue,
                                        color = if (state.hidden) colors.muted else sign.color(),
                                        modifier = Modifier.weight(1f, fill = false),
                                    )
                                    DaftarIconButton(
                                        onClick = { showUnrealizedInfo = true },
                                        icon = DaftarIcons.Info,
                                        contentDescription = stringResource(Res.string.thndr_unrealized_info),
                                    )
                                }
                            }
                            Text(
                                text = state.quotePrice?.let {
                                    stringResource(Res.string.thndr_price_line, it.thndrMoney().isolated())
                                } ?: stringResource(Res.string.thndr_no_price),
                                style = typography.fineText,
                                color = colors.muted,
                            )
                        }
                        if (state.trades.isNotEmpty()) {
                            val breakEven = state.breakEven
                            if (breakEven != null) {
                                BreakEvenBlock(
                                    title = stringResource(Res.string.thndr_break_even_title),
                                    figure = {
                                        DaftarAmount(
                                            amount = breakEven.thndrMoney(),
                                            unit = egp,
                                            masked = state.hidden,
                                            maskedDescription = hiddenText,
                                            style = typography.heroAmount,
                                            color = colors.gold,
                                        )
                                    },
                                    note = stringResource(Res.string.thndr_break_even_note),
                                    infoLabel = stringResource(Res.string.thndr_break_even_info),
                                    onInfo = { showInfo = true },
                                )
                            } else {
                                DaftarNotePanel { Text(stringResource(Res.string.thndr_break_even_none)) }
                            }
                            ThndrFigureGroup {
                                ThndrFigureRow(
                                    label = stringResource(Res.string.thndr_remaining_cost),
                                    amount = state.remainingCost.thndrMoney(),
                                    hidden = state.hidden,
                                    divider = false,
                                )
                                ThndrFigureRow(
                                    label = stringResource(Res.string.thndr_realized_profit),
                                    amount = state.realizedProfit.thndrSignedMoney(),
                                    color = state.realizedProfit.resultSign().color(),
                                    hidden = state.hidden,
                                )
                            }
                        }
                        DaftarLedgerRow(
                            title = stringResource(Res.string.thndr_calc_card_title),
                            subtitle = stringResource(Res.string.thndr_calc_card_body),
                            icon = DaftarIcons.Investments,
                            onClick = { onIntent(ThndrGoldIntent.OpenCalculator) },
                        )
                        if (state.trades.isEmpty()) {
                            DaftarEmptyState(
                                title = stringResource(Res.string.thndr_empty_title),
                                message = stringResource(Res.string.thndr_empty_message),
                                actionLabel = stringResource(Res.string.thndr_record_buy),
                                onAction = { onIntent(ThndrGoldIntent.RecordTrade(sell = false)) },
                                icon = DaftarIcons.Investments,
                            )
                        } else {
                            Text(
                                text = stringResource(Res.string.thndr_operations),
                                style = typography.sectionHeading,
                                color = colors.ink,
                                modifier = Modifier.semantics { heading() },
                            )
                            state.trades.forEach { row ->
                                ThndrTradeItem(row, state.hidden, hiddenText, egp) {
                                    onIntent(ThndrGoldIntent.OpenTrade(row.id))
                                }
                            }
                        }
                    }
                }
            }
            if (state.phase == GoldPhase.Ready) {
                DaftarFooterAction {
                    Row(horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
                        PrimaryButton(
                            onClick = { onIntent(ThndrGoldIntent.RecordTrade(sell = false)) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(Res.string.thndr_record_buy)) }
                        OutlineButton(
                            onClick = { onIntent(ThndrGoldIntent.RecordTrade(sell = true)) },
                            modifier = Modifier.weight(1f),
                        ) { Text(stringResource(Res.string.thndr_record_sell)) }
                    }
                }
            }
        }
    }
    if (showInfo) ThndrInfoSheet(onDismiss = { showInfo = false })
    if (showUnrealizedInfo) ThndrUnrealizedInfoSheet(onDismiss = { showUnrealizedInfo = false })
}

/** One purchase or sale: a badge, grams times price, the date, and the total paid or the profit made. */
@Composable
private fun ThndrTradeItem(row: ThndrTradeRow, hidden: Boolean, hiddenText: String, egp: String, onOpen: () -> Unit) {
    val buy = row.kind == GoldTradeKind.BUY
    DaftarLedgerRow(
        title = if (hidden) {
            hiddenText
        } else {
            stringResource(
                Res.string.thndr_trade_line,
                row.grams.thndrGrams().isolated(),
                row.pricePerGram.thndrMoney().isolated(),
            )
        },
        subtitle = thndrDateText(row.tradedOn),
        leading = {
            DaftarStatusTag(
                label = stringResource(if (buy) Res.string.thndr_buy else Res.string.thndr_sell),
                tone = if (buy) DaftarStatusTone.Warning else DaftarStatusTone.Positive,
            )
        },
        onClick = onOpen,
        supporting = row.comparison?.let { comparison ->
            {
                val profit = row.profit!!
                val average = stringResource(
                    Res.string.thndr_result_average,
                    if (hidden) hiddenText else profit.thndrSignedMoney(),
                )
                Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
                    Text(
                        text = average,
                        style = DaftarTheme.typography.ledgerValue,
                        color = if (hidden) DaftarTheme.colors.muted else profit.resultSign().color(),
                    )
                    Text(
                        text = comparisonText(comparison, row.tradedOn, hidden, hiddenText),
                        style = DaftarTheme.typography.fineText,
                        color = comparisonColor(comparison, hidden),
                    )
                }
            }
        },
        value = if (buy) {
            {
                DaftarAmount(
                    amount = row.total.thndrMoney(),
                    unit = egp,
                    masked = hidden,
                    maskedDescription = hiddenText,
                    style = DaftarTheme.typography.ledgerValue,
                    color = DaftarTheme.colors.ink,
                )
            }
        } else {
            null
        },
    )
}

/**
 * The Thndr gold card on the Gold list: the tile, grams held with the buy and sell counts, the 24K value and its
 * unrealized result, or a first-purchase prompt while the ledger is empty.
 */
@Composable
internal fun ThndrGoldListCard(
    card: ThndrGoldCard,
    hidden: Boolean,
    hiddenText: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val egp = stringResource(Res.string.thndr_common_unit_egp)
    DaftarCard(modifier = modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        ) {
            ThndrLogo()
            Column(modifier = Modifier.weight(1f)) {
                Text(stringResource(Res.string.thndr_gold_title), style = typography.ledgerTitle, color = colors.ink)
                Text(
                    text = if (card.isEmpty) {
                        stringResource(Res.string.thndr_card_empty_body)
                    } else if (hidden) {
                        hiddenText
                    } else {
                        stringResource(
                            Res.string.thndr_card_subtitle,
                            card.grams.thndrGrams().isolated(),
                            card.buyCount.toString().isolated(),
                            card.sellCount.toString().isolated(),
                        )
                    },
                    style = typography.rowSubtitle,
                    color = colors.muted,
                )
            }
            DaftarIcon(icon = DaftarIcons.Chevron, contentDescription = null, tint = colors.muted, mirrorInRtl = true)
        }
        if (card.isEmpty) {
            Text(
                stringResource(Res.string.thndr_card_empty_title),
                style = typography.ledgerValue,
                color = colors.primary,
            )
        } else if (card.value == null) {
            Text(stringResource(Res.string.thndr_card_unvalued), style = typography.fineText, color = colors.muted)
        } else {
            DaftarAmount(
                amount = card.value.thndrMoney(),
                unit = egp,
                masked = hidden,
                maskedDescription = hiddenText,
                style = typography.ledgerValue,
            )
            card.profit?.let { profit ->
                Text(
                    text = ifSoldText(profit, card.profitPercent, egp, hidden, hiddenText),
                    style = typography.fineText,
                    color = if (hidden) colors.muted else profit.resultSign().color(),
                )
            }
            Text(stringResource(Res.string.thndr_card_price_note), style = typography.fineText, color = colors.muted)
        }
    }
}
