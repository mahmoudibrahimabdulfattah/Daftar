package com.mk.daftar.feature.investments.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarAmount
import com.mk.daftar.core.designsystem.component.DaftarCard
import com.mk.daftar.core.designsystem.component.DaftarFieldKind
import com.mk.daftar.core.designsystem.component.DaftarIconButton
import com.mk.daftar.core.designsystem.component.DaftarTextField
import com.mk.daftar.core.designsystem.component.DaftarTopBar
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.thndr.Calculation
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.navigation.LeaveRequest
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.ui.shell.DesktopWidths
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.desktopPage
import com.mk.daftar.core.ui.shell.pageScroll
import com.mk.daftar.feature.investments.ResultSign
import com.mk.daftar.feature.investments.ThndrCalculatorIntent
import com.mk.daftar.feature.investments.ThndrCalculatorUiState
import com.mk.daftar.feature.investments.ThndrCalculatorViewModel
import com.mk.daftar.feature.investments.resources.Res
import com.mk.daftar.feature.investments.resources.investments_unit_egp
import com.mk.daftar.feature.investments.resources.thndr_actual_cost
import com.mk.daftar.feature.investments.resources.thndr_break_even_info
import com.mk.daftar.feature.investments.resources.thndr_calc_be_note
import com.mk.daftar.feature.investments.resources.thndr_calc_be_title
import com.mk.daftar.feature.investments.resources.thndr_calc_card_title
import com.mk.daftar.feature.investments.resources.thndr_calc_error
import com.mk.daftar.feature.investments.resources.thndr_calc_fee
import com.mk.daftar.feature.investments.resources.thndr_calc_grams
import com.mk.daftar.feature.investments.resources.thndr_calc_intro
import com.mk.daftar.feature.investments.resources.thndr_calc_price
import com.mk.daftar.feature.investments.resources.thndr_calc_sell
import com.mk.daftar.feature.investments.resources.thndr_calc_spread
import com.mk.daftar.feature.investments.resources.thndr_col_ask
import com.mk.daftar.feature.investments.resources.thndr_col_net
import com.mk.daftar.feature.investments.resources.thndr_col_profit
import com.mk.daftar.feature.investments.resources.thndr_col_sell
import com.mk.daftar.feature.investments.resources.thndr_est_rise
import com.mk.daftar.feature.investments.resources.thndr_est_title
import com.mk.daftar.feature.investments.resources.thndr_estimate_tag
import com.mk.daftar.feature.investments.resources.thndr_estimate_warning
import com.mk.daftar.feature.investments.resources.thndr_fee_per_gram
import com.mk.daftar.feature.investments.resources.thndr_pl_even
import com.mk.daftar.feature.investments.resources.thndr_pl_loss
import com.mk.daftar.feature.investments.resources.thndr_pl_per_gram
import com.mk.daftar.feature.investments.resources.thndr_pl_profit
import com.mk.daftar.feature.investments.resources.thndr_spread_info
import com.mk.daftar.feature.investments.resources.thndr_targets_note
import com.mk.daftar.feature.investments.resources.thndr_targets_title
import com.mk.daftar.feature.investments.resultSign
import com.mk.daftar.feature.investments.thndrMoney
import com.mk.daftar.feature.investments.thndrPercent
import com.mk.daftar.feature.investments.thndrSignedMoney
import com.mk.daftar.feature.investments.thndrSignedPercent
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The calculator. It records nothing; its inputs are gone with the screen. */
@Composable
fun ThndrCalculatorScreen(modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: ThndrCalculatorViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    ThndrCalculatorContent(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = { navigator.requestLeave(LeaveRequest.Back) },
        modifier = modifier,
    )
}

/**
 * The calculator as it is drawn. Its figures are the user's own what-ifs, not balances, so values hiding does not mask
 * them. An empty or invalid input leaves every result at a dash.
 */
@Composable
fun ThndrCalculatorContent(
    state: ThndrCalculatorUiState,
    onIntent: (ThndrCalculatorIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val egp = stringResource(Res.string.investments_unit_egp)
    val calculation = state.calculation
    var showInfo by remember { mutableStateOf(false) }
    val invalid = stringResource(Res.string.thndr_calc_error)
    ShellScreen(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DaftarTopBar(
                title = stringResource(Res.string.thndr_calc_card_title),
                onBack = onBack,
                backLabel = stringResource(DesignRes.string.btn_back),
            )
            Column(
                modifier = Modifier
                    .desktopPage(DesktopWidths.Editor)
                    .weight(1f)
                    .fillMaxWidth()
                    .pageScroll(rememberScrollState())
                    .padding(horizontal = DaftarSpacing.md),
                verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
            ) {
                Text(
                    stringResource(Res.string.thndr_calc_intro),
                    style = typography.supportingBody,
                    color = colors.muted,
                )
                DaftarTextField(
                    label = stringResource(Res.string.thndr_calc_price),
                    value = state.priceText,
                    onValueChange = { onIntent(ThndrCalculatorIntent.PriceChanged(it)) },
                    kind = DaftarFieldKind.Decimal,
                    helper = if (state.priceInvalid) invalid else null,
                    invalid = state.priceInvalid,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
                    DaftarTextField(
                        label = stringResource(Res.string.thndr_calc_fee),
                        value = state.feeText,
                        onValueChange = { onIntent(ThndrCalculatorIntent.FeeChanged(it)) },
                        modifier = Modifier.weight(1f),
                        kind = DaftarFieldKind.Decimal,
                        helper = if (state.feeInvalid) invalid else null,
                        invalid = state.feeInvalid,
                    )
                    DaftarTextField(
                        label = stringResource(Res.string.thndr_calc_grams),
                        value = state.gramsText,
                        onValueChange = { onIntent(ThndrCalculatorIntent.GramsChanged(it)) },
                        modifier = Modifier.weight(1f),
                        kind = DaftarFieldKind.Decimal,
                        helper = if (state.gramsInvalid) invalid else null,
                        invalid = state.gramsInvalid,
                    )
                }
                DaftarTextField(
                    label = stringResource(Res.string.thndr_calc_sell),
                    value = state.sellText,
                    onValueChange = { onIntent(ThndrCalculatorIntent.SellChanged(it)) },
                    kind = DaftarFieldKind.Decimal,
                    helper = if (state.sellInvalid) invalid else null,
                    invalid = state.sellInvalid,
                )
                Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
                    DaftarTextField(
                        label = stringResource(Res.string.thndr_calc_spread),
                        value = state.spreadText,
                        onValueChange = { onIntent(ThndrCalculatorIntent.SpreadChanged(it)) },
                        modifier = Modifier.weight(1f),
                        kind = DaftarFieldKind.Decimal,
                        helper = if (state.spreadInvalid) invalid else null,
                        invalid = state.spreadInvalid,
                    )
                    DaftarIconButton(
                        onClick = { showInfo = true },
                        icon = DaftarIcons.Info,
                        contentDescription = stringResource(Res.string.thndr_spread_info),
                    )
                }
                ThndrFigureGroup {
                    ThndrFigureRow(
                        label = stringResource(Res.string.thndr_fee_per_gram),
                        amount = calculation?.feePerGram?.thndrMoney(),
                        divider = false,
                    )
                    ThndrFigureRow(
                        label = stringResource(Res.string.thndr_actual_cost),
                        amount = calculation?.actualCostPerGram?.thndrMoney(),
                    )
                }
                BreakEvenBlock(
                    title = stringResource(Res.string.thndr_calc_be_title),
                    figure = {
                        DaftarAmount(
                            amount = calculation?.breakEvenSellPrice?.thndrMoney(),
                            unit = egp,
                            style = typography.heroAmount,
                            color = colors.gold,
                        )
                    },
                    note = stringResource(Res.string.thndr_calc_be_note),
                    infoLabel = stringResource(Res.string.thndr_break_even_info),
                    onInfo = { showInfo = true },
                )
                EstimateBlock {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
                    ) {
                        Text(
                            text = stringResource(Res.string.thndr_est_title),
                            style = typography.noteBody,
                            modifier = Modifier.weight(1f),
                        )
                        EstimateTag(stringResource(Res.string.thndr_estimate_tag))
                    }
                    DaftarAmount(
                        amount = calculation?.estimatedBreakEvenAskPrice?.thndrMoney(),
                        unit = egp,
                        style = typography.ledgerValue,
                    )
                    calculation?.let {
                        Text(
                            text = stringResource(
                                Res.string.thndr_est_rise,
                                "${it.requiredRisePercent.thndrPercent()}%".isolated(),
                            ),
                            style = typography.fineText,
                            color = colors.muted,
                        )
                    }
                }
                calculation?.sell?.let { sell ->
                    val sign = sell.profitPerGram.resultSign()
                    ResultBlock(
                        sign = sign,
                        label = stringResource(
                            when (sign) {
                                ResultSign.Profit -> Res.string.thndr_pl_profit
                                ResultSign.Loss -> Res.string.thndr_pl_loss
                                ResultSign.Neutral -> Res.string.thndr_pl_even
                            },
                        ),
                        fine = sell.netProfit?.let {
                            stringResource(
                                Res.string.thndr_pl_per_gram,
                                "${sell.profitPerGram.thndrSignedMoney()} $egp".isolated(),
                            )
                        },
                    ) {
                        DaftarAmount(
                            amount = (sell.netProfit ?: sell.profitPerGram).thndrSignedMoney(),
                            unit = "$egp · ${sell.profitPercent.thndrSignedPercent()}%",
                            style = typography.heroAmount,
                            color = sign.color(),
                        )
                    }
                }
                ThndrWarning(stringResource(Res.string.thndr_estimate_warning))
                Text(
                    text = stringResource(Res.string.thndr_targets_title),
                    style = typography.sectionHeading,
                    modifier = Modifier.semantics { heading() },
                )
                TargetTable(calculation)
                Text(stringResource(Res.string.thndr_targets_note), style = typography.fineText, color = colors.muted)
            }
        }
    }
    if (showInfo) ThndrInfoSheet(onDismiss = { showInfo = false })
}

/** The small outlined "Estimate" tag. */
@Composable
private fun EstimateTag(label: String) {
    val colors = DaftarTheme.colors
    Text(
        text = label,
        style = DaftarTheme.typography.caption,
        color = colors.muted,
        modifier = Modifier
            .border(1.dp, colors.muted, DaftarTheme.shapes.pill)
            .padding(horizontal = DaftarSpacing.xs, vertical = 1.dp),
    )
}

/** The target profit prices: the actual sell price, the expected ask and the net profit for each target percent. */
@Composable
private fun TargetTable(calculation: Calculation?) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val figures: TextStyle = typography.fineText.copy(fontFamily = typography.quoteNumber.fontFamily)
    DaftarCard {
        TableRow {
            listOf(
                Res.string.thndr_col_profit,
                Res.string.thndr_col_sell,
                Res.string.thndr_col_ask,
                Res.string.thndr_col_net,
            )
                .forEach { Cell(stringResource(it), typography.fineText, colors.muted) }
        }
        ThndrGold.TARGET_PROFIT_PERCENTS.forEachIndexed { index, percent ->
            val row = calculation?.targets?.getOrNull(index)
            HorizontalDivider(color = colors.line, thickness = 1.dp)
            TableRow {
                Cell("$percent%".isolated(), figures, colors.ink)
                Cell(row?.targetSellPrice?.thndrMoney()?.isolated() ?: "—", figures, colors.ink)
                Cell(row?.estimatedAskPrice?.thndrMoney()?.isolated() ?: "—", figures, colors.muted)
                val net = row?.targetNetProfit
                Cell(
                    net?.thndrMoney()?.isolated() ?: "—",
                    figures,
                    net?.resultSign()?.color() ?: colors.muted,
                )
            }
        }
    }
}

@Composable
private fun TableRow(content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = DaftarSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
        content = content,
    )
}

@Composable
private fun RowScope.Cell(text: String, style: TextStyle, color: Color) {
    Text(text = text, style = style, color = color, modifier = Modifier.weight(1f))
}
