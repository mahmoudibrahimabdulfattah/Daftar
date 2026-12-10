package com.mk.daftar.feature.investments.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.style.Style
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarAmount
import com.mk.daftar.core.designsystem.component.DaftarCard
import com.mk.daftar.core.designsystem.component.DaftarFieldKind
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarLedgerRow
import com.mk.daftar.core.designsystem.component.DaftarSegmentedControl
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.core.designsystem.component.DaftarTextField
import com.mk.daftar.core.designsystem.component.DaftarTopBar
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.navigation.LeaveRequest
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.ui.shell.DesktopWidths
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.desktopPage
import com.mk.daftar.core.ui.shell.pageScroll
import com.mk.daftar.feature.investments.TradingCalculatorIntent
import com.mk.daftar.feature.investments.TradingCalculatorUiState
import com.mk.daftar.feature.investments.TradingCalculatorViewModel
import com.mk.daftar.feature.investments.TradingFeeMode
import com.mk.daftar.feature.investments.TradingFieldError
import com.mk.daftar.feature.investments.TradingSign
import com.mk.daftar.feature.investments.TradingSource
import com.mk.daftar.feature.investments.fixed
import com.mk.daftar.feature.investments.isolated
import com.mk.daftar.feature.investments.resources.Res
import com.mk.daftar.feature.investments.resources.trading_achieved
import com.mk.daftar.feature.investments.resources.trading_break_even
import com.mk.daftar.feature.investments.resources.trading_buy
import com.mk.daftar.feature.investments.resources.trading_buy_fee
import com.mk.daftar.feature.investments.resources.trading_calculated
import com.mk.daftar.feature.investments.resources.trading_cost
import com.mk.daftar.feature.investments.resources.trading_difference
import com.mk.daftar.feature.investments.resources.trading_egp
import com.mk.daftar.feature.investments.resources.trading_even
import com.mk.daftar.feature.investments.resources.trading_example
import com.mk.daftar.feature.investments.resources.trading_fee_error
import com.mk.daftar.feature.investments.resources.trading_fees
import com.mk.daftar.feature.investments.resources.trading_fixed
import com.mk.daftar.feature.investments.resources.trading_intro
import com.mk.daftar.feature.investments.resources.trading_linked_help
import com.mk.daftar.feature.investments.resources.trading_loss
import com.mk.daftar.feature.investments.resources.trading_net_sell
import com.mk.daftar.feature.investments.resources.trading_number_error
import com.mk.daftar.feature.investments.resources.trading_other_buy
import com.mk.daftar.feature.investments.resources.trading_other_sell
import com.mk.daftar.feature.investments.resources.trading_percent
import com.mk.daftar.feature.investments.resources.trading_pl_amount
import com.mk.daftar.feature.investments.resources.trading_pl_percent
import com.mk.daftar.feature.investments.resources.trading_positive_error
import com.mk.daftar.feature.investments.resources.trading_privacy
import com.mk.daftar.feature.investments.resources.trading_profit
import com.mk.daftar.feature.investments.resources.trading_quantity
import com.mk.daftar.feature.investments.resources.trading_quantity_error
import com.mk.daftar.feature.investments.resources.trading_rate_error
import com.mk.daftar.feature.investments.resources.trading_required_sell
import com.mk.daftar.feature.investments.resources.trading_reset
import com.mk.daftar.feature.investments.resources.trading_results
import com.mk.daftar.feature.investments.resources.trading_rounding
import com.mk.daftar.feature.investments.resources.trading_save_error
import com.mk.daftar.feature.investments.resources.trading_saved_help
import com.mk.daftar.feature.investments.resources.trading_sell
import com.mk.daftar.feature.investments.resources.trading_sell_fee
import com.mk.daftar.feature.investments.resources.trading_sell_value
import com.mk.daftar.feature.investments.resources.trading_sign
import com.mk.daftar.feature.investments.resources.trading_target
import com.mk.daftar.feature.investments.resources.trading_target_error
import com.mk.daftar.feature.investments.resources.trading_target_section
import com.mk.daftar.feature.investments.resources.trading_tick
import com.mk.daftar.feature.investments.resources.trading_title
import com.mk.daftar.feature.investments.resources.trading_total_fees
import com.mk.daftar.feature.investments.resources.trading_trade
import com.mk.daftar.feature.investments.tradingMoney
import com.mk.daftar.feature.investments.tradingSign
import com.mk.daftar.feature.investments.tradingSignedMoney
import com.mk.daftar.feature.investments.tradingSignedPercent
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The trading calculator. Its trade is gone with the screen; only the fee settings are kept. */
@Composable
fun TradingCalculatorScreen(modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: TradingCalculatorViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    TradingCalculatorContent(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = { navigator.requestLeave(LeaveRequest.Back) },
        modifier = modifier,
    )
}

/**
 * The calculator as it is drawn. Its figures are the user's own what-ifs, not balances, so hiding values does not mask
 * them. Empty or invalid input leaves every result at a dash.
 */
@Composable
fun TradingCalculatorContent(
    state: TradingCalculatorUiState,
    onIntent: (TradingCalculatorIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val egp = stringResource(Res.string.trading_egp)
    val sourceIsSell = state.source == TradingSource.SELL
    fun badge(field: TradingSource) = if (state.source == field) Badge.Target else Badge.Calculated
    ShellScreen(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DaftarTopBar(
                title = stringResource(Res.string.trading_title),
                onBack = onBack,
                backLabel = stringResource(DesignRes.string.btn_back),
                actions = {
                    DaftarTextButton(onClick = { onIntent(TradingCalculatorIntent.Reset) }) {
                        Text(stringResource(Res.string.trading_reset))
                    }
                },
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
                Text(stringResource(Res.string.trading_intro), style = typography.supportingBody, color = colors.muted)

                Heading(stringResource(Res.string.trading_trade))
                TradingField(
                    label = stringResource(Res.string.trading_quantity),
                    value = state.quantityText,
                    onValueChange = { onIntent(TradingCalculatorIntent.QuantityChanged(it)) },
                    kind = DaftarFieldKind.Integer,
                    error = state.quantityError,
                    placeholder = stringResource(Res.string.trading_example, "70"),
                )
                TradingField(
                    label = "${stringResource(Res.string.trading_buy)} · $egp",
                    value = state.buyText,
                    onValueChange = { onIntent(TradingCalculatorIntent.BuyChanged(it)) },
                    error = state.buyError,
                    placeholder = stringResource(Res.string.trading_example, "138.10"),
                )
                TradingField(
                    label = "${stringResource(Res.string.trading_sell)} · $egp",
                    value = state.sellShown,
                    onValueChange = { onIntent(TradingCalculatorIntent.SellChanged(it)) },
                    error = state.sellError,
                    placeholder = stringResource(Res.string.trading_example, "138.80"),
                    badge = badge(TradingSource.SELL),
                )

                Heading(stringResource(Res.string.trading_target_section))
                TradingField(
                    label = "${stringResource(Res.string.trading_pl_amount)} · $egp",
                    value = state.amountShown,
                    onValueChange = { onIntent(TradingCalculatorIntent.AmountChanged(it)) },
                    error = state.amountError,
                    badge = badge(TradingSource.AMOUNT),
                    onFlipSign = { onIntent(TradingCalculatorIntent.FlipSign(TradingSource.AMOUNT)) },
                )
                TradingField(
                    label = "${stringResource(Res.string.trading_pl_percent)} · ${"%".isolated()}",
                    value = state.percentShown,
                    onValueChange = { onIntent(TradingCalculatorIntent.PercentChanged(it)) },
                    error = state.percentError,
                    badge = badge(TradingSource.PERCENT),
                    onFlipSign = { onIntent(TradingCalculatorIntent.FlipSign(TradingSource.PERCENT)) },
                )
                Text(stringResource(Res.string.trading_linked_help), style = typography.fineText, color = colors.muted)

                FeesCard(state = state, onIntent = onIntent, egp = egp)

                Heading(stringResource(Res.string.trading_results))
                val result = state.result
                HeroBlock(state = state, egp = egp)
                if (!sourceIsSell) {
                    OutlinedBlock(borderColor = colors.primary, width = 2.dp) {
                        BlockRow(
                            label = stringResource(Res.string.trading_required_sell),
                            figure = result?.sellPrice?.fixed(state.priceScale),
                            egp = egp,
                            color = colors.primary,
                            large = true,
                        )
                    }
                }
                OutlinedBlock(borderColor = colors.line, width = 1.dp) {
                    BlockRow(
                        label = stringResource(Res.string.trading_break_even),
                        figure = state.breakEvenBasis?.breakEvenPrice?.fixed(state.priceScale),
                        egp = egp,
                        color = colors.ink,
                        large = false,
                    )
                    val difference = state.breakEvenBasis?.let {
                        val money = it.breakEvenDifference.fixed(state.differenceScale)
                        "+$money (+${it.breakEvenDifferencePercent.fixed(2)}%)"
                    } ?: "—"
                    Text(
                        text = stringResource(Res.string.trading_difference) + ": " + difference.isolated(),
                        style = typography.fineText,
                        color = colors.muted,
                    )
                }
                DaftarCard {
                    BreakdownRow(stringResource(Res.string.trading_cost), state.breakEvenBasis?.totalCost, egp)
                    BreakdownRow(stringResource(Res.string.trading_sell_value), result?.sellValue, egp)
                    BreakdownRow(stringResource(Res.string.trading_net_sell), result?.netSell, egp)
                    BreakdownRow(stringResource(Res.string.trading_total_fees), result?.totalFees, egp)
                }
                Text(
                    text = stringResource(Res.string.trading_privacy),
                    style = typography.fineText,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

private enum class Badge { Target, Calculated }

@Composable
private fun Heading(text: String) {
    Text(
        text = text,
        style = DaftarTheme.typography.sectionHeading,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun TradingFieldError.text(): String = stringResource(
    when (this) {
        TradingFieldError.Number -> Res.string.trading_number_error
        TradingFieldError.Quantity -> Res.string.trading_quantity_error
        TradingFieldError.Positive -> Res.string.trading_positive_error
        TradingFieldError.Fee -> Res.string.trading_fee_error
        TradingFieldError.Rate -> Res.string.trading_rate_error
        TradingFieldError.Target -> Res.string.trading_target_error
    },
)

/**
 * A house text field with an optional badge and sign button. The source field gets a primary outline; every field here
 * stays editable, and a calculated one is only displaying the engine's figure until the user types in it.
 */
@Composable
private fun TradingField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    error: TradingFieldError?,
    modifier: Modifier = Modifier,
    kind: DaftarFieldKind = DaftarFieldKind.Decimal,
    placeholder: String? = null,
    helper: String? = null,
    badge: Badge? = null,
    onFlipSign: (() -> Unit)? = null,
) {
    val primary = DaftarTheme.colors.primary
    val sourceStyle = remember(primary) {
        Style {
            borderWidth(2.dp)
            borderColor(primary)
        }
    }
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs),
    ) {
        Box(modifier = Modifier.weight(1f)) {
            DaftarTextField(
                value = value,
                onValueChange = onValueChange,
                label = label,
                kind = kind,
                placeholder = placeholder,
                helper = error?.text() ?: helper,
                invalid = error != null,
                style = if (badge == Badge.Target && error == null) sourceStyle else Style,
            )
            if (badge != null) {
                BadgeChip(
                    badge = badge,
                    modifier = Modifier.align(Alignment.TopEnd).padding(top = DaftarSpacing.xxs),
                )
            }
        }
        if (onFlipSign != null) {
            val description = stringResource(Res.string.trading_sign)
            DaftarTextButton(onClick = onFlipSign, modifier = Modifier.semantics { contentDescription = description }) {
                Text("±")
            }
        }
    }
}

@Composable
private fun BadgeChip(badge: Badge, modifier: Modifier = Modifier) {
    val colors = DaftarTheme.colors
    val target = badge == Badge.Target
    Text(
        text = stringResource(if (target) Res.string.trading_target else Res.string.trading_calculated),
        style = DaftarTheme.typography.caption,
        color = if (target) colors.primary else colors.muted,
        modifier = modifier
            .clip(DaftarTheme.shapes.pill)
            .background(if (target) colors.soft else Color.Transparent)
            .border(1.dp, if (target) colors.primary else colors.line, DaftarTheme.shapes.pill)
            .padding(horizontal = DaftarSpacing.xs, vertical = 1.dp),
    )
}

/** Commissions, other fees and tick, collapsed to a header that already shows the total fees. */
@Composable
private fun FeesCard(state: TradingCalculatorUiState, onIntent: (TradingCalculatorIntent) -> Unit, egp: String) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val modes = listOf(stringResource(Res.string.trading_fixed), stringResource(Res.string.trading_percent))
    DaftarCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = DaftarSpacing.touch)
                .clickable(role = Role.Button) { onIntent(TradingCalculatorIntent.ToggleFees) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
        ) {
            Text(
                text = stringResource(Res.string.trading_fees),
                style = typography.ledgerTitle,
                modifier = Modifier.weight(1f),
            )
            DaftarAmount(
                amount = state.result?.totalFees?.tradingMoney(),
                unit = egp,
                style = typography.ledgerValue,
                color = colors.muted,
            )
            DaftarIcon(
                icon = DaftarIcons.Chevron,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.graphicsLayer(rotationZ = if (state.feesOpen) -90f else 90f),
            )
        }
        if (state.feesOpen) {
            FeeSide(
                title = stringResource(Res.string.trading_buy_fee),
                modes = modes,
                mode = state.buyFeeMode,
                onMode = { onIntent(TradingCalculatorIntent.BuyFeeModeChanged(it)) },
                text = state.buyFeeText,
                onText = { onIntent(TradingCalculatorIntent.BuyFeeChanged(it)) },
                error = state.buyFeeError,
                egp = egp,
            )
            FeeSide(
                title = stringResource(Res.string.trading_sell_fee),
                modes = modes,
                mode = state.sellFeeMode,
                onMode = { onIntent(TradingCalculatorIntent.SellFeeModeChanged(it)) },
                text = state.sellFeeText,
                onText = { onIntent(TradingCalculatorIntent.SellFeeChanged(it)) },
                error = state.sellFeeError,
                egp = egp,
            )
            TradingField(
                label = "${stringResource(Res.string.trading_other_buy)} · $egp",
                value = state.otherBuyText,
                onValueChange = { onIntent(TradingCalculatorIntent.OtherBuyChanged(it)) },
                error = state.otherBuyError,
            )
            TradingField(
                label = "${stringResource(Res.string.trading_other_sell)} · $egp",
                value = state.otherSellText,
                onValueChange = { onIntent(TradingCalculatorIntent.OtherSellChanged(it)) },
                error = state.otherSellError,
            )
            TradingField(
                label = "${stringResource(Res.string.trading_tick)} · $egp",
                value = state.tickText,
                onValueChange = { onIntent(TradingCalculatorIntent.TickChanged(it)) },
                error = state.tickError,
                helper = stringResource(Res.string.trading_rounding),
            )
            Text(
                text = stringResource(
                    if (state.saveFailed) Res.string.trading_save_error else Res.string.trading_saved_help,
                ),
                style = typography.fineText,
                color = if (state.saveFailed) colors.error else colors.muted,
            )
        }
    }
}

/** One commission: its fixed or percent switch, then the amount. Switching resets the amount to zero. */
@Composable
private fun FeeSide(
    title: String,
    modes: List<String>,
    mode: TradingFeeMode,
    onMode: (TradingFeeMode) -> Unit,
    text: String,
    onText: (String) -> Unit,
    error: TradingFieldError?,
    egp: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
        Text(
            text = title,
            style = DaftarTheme.typography.fieldLabel,
            modifier = Modifier.padding(top = DaftarSpacing.xs),
        )
        DaftarSegmentedControl(
            options = modes,
            selectedIndex = mode.ordinal,
            onSelect = { onMode(TradingFeeMode.entries[it]) },
        )
        TradingField(
            label = if (mode == TradingFeeMode.PERCENT) "%".isolated() else egp,
            value = text,
            onValueChange = onText,
            error = error,
        )
    }
}

/** Net P/L with its percent: soft primary for a profit, error for a loss, muted for none, always with sign and label. */
@Composable
private fun HeroBlock(state: TradingCalculatorUiState, egp: String) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val result = state.result
    val sign = result?.netProfit?.tradingSign() ?: TradingSign.Even
    val (fill, ink) = when (sign) {
        TradingSign.Profit -> colors.soft to colors.primary
        TradingSign.Loss -> colors.errorSoft to colors.error
        TradingSign.Even -> colors.surface to colors.muted
    }
    val label = when {
        result == null || sign == TradingSign.Profit -> Res.string.trading_profit
        sign == TradingSign.Loss -> Res.string.trading_loss
        else -> Res.string.trading_even
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(DaftarTheme.shapes.surface)
            .background(fill)
            .then(
                if (sign ==
                    TradingSign.Even
                ) {
                    Modifier.border(1.dp, colors.line, DaftarTheme.shapes.surface)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = DaftarSpacing.md, vertical = DaftarSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(text = stringResource(label), style = typography.noteBody, color = ink)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
            DaftarAmount(
                amount = result?.netProfit?.tradingSignedMoney(),
                unit = egp,
                style = typography.heroAmount,
                color = ink,
            )
            if (result != null) {
                Text(
                    text = "(${result.profitPercent.tradingSignedPercent()}%)".isolated(),
                    style = typography.ledgerValue,
                    color = ink,
                )
            }
        }
        if (result != null && state.source != TradingSource.SELL) {
            Text(
                text =
                    stringResource(Res.string.trading_achieved) + " " +
                        result.sellPrice.fixed(state.priceScale).isolated(),
                style = typography.fineText,
                color = ink,
            )
        }
    }
}

@Composable
private fun OutlinedBlock(borderColor: Color, width: androidx.compose.ui.unit.Dp, content: @Composable () -> Unit) {
    val shape = DaftarTheme.shapes.surface
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(DaftarTheme.colors.surface, shape)
            .border(width, borderColor, shape)
            .padding(horizontal = DaftarSpacing.md, vertical = DaftarSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs),
    ) { content() }
}

@Composable
private fun BlockRow(label: String, figure: String?, egp: String, color: Color, large: Boolean) {
    val typography = DaftarTheme.typography
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
    ) {
        Text(text = label, style = typography.ledgerTitle, modifier = Modifier.weight(1f))
        DaftarAmount(
            amount = figure,
            unit = egp,
            style = if (large) typography.ledgerValue.copy(fontSize = 22.sp) else typography.ledgerValue,
            color = color,
        )
    }
}

@Composable
private fun BreakdownRow(title: String, amount: Decimal?, egp: String) {
    DaftarLedgerRow(
        title = title,
        value = {
            DaftarAmount(amount = amount?.tradingMoney(), unit = egp, style = DaftarTheme.typography.ledgerValue)
        },
    )
}
