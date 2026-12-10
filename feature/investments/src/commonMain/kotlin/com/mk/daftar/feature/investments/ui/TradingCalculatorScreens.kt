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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.resources.result_done
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.trading.SettlementType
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
import com.mk.daftar.feature.investments.TradingFieldError
import com.mk.daftar.feature.investments.TradingSide
import com.mk.daftar.feature.investments.TradingSign
import com.mk.daftar.feature.investments.TradingSource
import com.mk.daftar.feature.investments.fixed
import com.mk.daftar.feature.investments.isolated
import com.mk.daftar.feature.investments.resources.Res
import com.mk.daftar.feature.investments.resources.trading_achieved
import com.mk.daftar.feature.investments.resources.trading_applied_total
import com.mk.daftar.feature.investments.resources.trading_automatic
import com.mk.daftar.feature.investments.resources.trading_automatic_help
import com.mk.daftar.feature.investments.resources.trading_automatic_total
import com.mk.daftar.feature.investments.resources.trading_break_even
import com.mk.daftar.feature.investments.resources.trading_breakdown
import com.mk.daftar.feature.investments.resources.trading_brokerage
import com.mk.daftar.feature.investments.resources.trading_buy
import com.mk.daftar.feature.investments.resources.trading_calculated
import com.mk.daftar.feature.investments.resources.trading_cost
import com.mk.daftar.feature.investments.resources.trading_difference
import com.mk.daftar.feature.investments.resources.trading_egp
import com.mk.daftar.feature.investments.resources.trading_egx
import com.mk.daftar.feature.investments.resources.trading_estimate_note
import com.mk.daftar.feature.investments.resources.trading_even
import com.mk.daftar.feature.investments.resources.trading_example
import com.mk.daftar.feature.investments.resources.trading_execution_help
import com.mk.daftar.feature.investments.resources.trading_fee_error
import com.mk.daftar.feature.investments.resources.trading_fra
import com.mk.daftar.feature.investments.resources.trading_gross_profit
import com.mk.daftar.feature.investments.resources.trading_intro
import com.mk.daftar.feature.investments.resources.trading_linked_help
import com.mk.daftar.feature.investments.resources.trading_loss
import com.mk.daftar.feature.investments.resources.trading_manual
import com.mk.daftar.feature.investments.resources.trading_manual_breakdown
import com.mk.daftar.feature.investments.resources.trading_manual_warning
import com.mk.daftar.feature.investments.resources.trading_mcdr
import com.mk.daftar.feature.investments.resources.trading_net_sell
import com.mk.daftar.feature.investments.resources.trading_number_error
import com.mk.daftar.feature.investments.resources.trading_pl_amount
import com.mk.daftar.feature.investments.resources.trading_pl_percent
import com.mk.daftar.feature.investments.resources.trading_positive_error
import com.mk.daftar.feature.investments.resources.trading_privacy
import com.mk.daftar.feature.investments.resources.trading_profit
import com.mk.daftar.feature.investments.resources.trading_purchase_value
import com.mk.daftar.feature.investments.resources.trading_quantity
import com.mk.daftar.feature.investments.resources.trading_quantity_error
import com.mk.daftar.feature.investments.resources.trading_refund_help
import com.mk.daftar.feature.investments.resources.trading_required_sell
import com.mk.daftar.feature.investments.resources.trading_reset
import com.mk.daftar.feature.investments.resources.trading_restore_auto
import com.mk.daftar.feature.investments.resources.trading_results
import com.mk.daftar.feature.investments.resources.trading_risk
import com.mk.daftar.feature.investments.resources.trading_rounding
import com.mk.daftar.feature.investments.resources.trading_save_error
import com.mk.daftar.feature.investments.resources.trading_saved_help
import com.mk.daftar.feature.investments.resources.trading_sell
import com.mk.daftar.feature.investments.resources.trading_sell_value
import com.mk.daftar.feature.investments.resources.trading_settlement
import com.mk.daftar.feature.investments.resources.trading_side_buy
import com.mk.daftar.feature.investments.resources.trading_side_sell
import com.mk.daftar.feature.investments.resources.trading_sign
import com.mk.daftar.feature.investments.resources.trading_stamp
import com.mk.daftar.feature.investments.resources.trading_t0_help
import com.mk.daftar.feature.investments.resources.trading_t1_help
import com.mk.daftar.feature.investments.resources.trading_t2_help
import com.mk.daftar.feature.investments.resources.trading_target
import com.mk.daftar.feature.investments.resources.trading_target_error
import com.mk.daftar.feature.investments.resources.trading_target_section
import com.mk.daftar.feature.investments.resources.trading_third_party
import com.mk.daftar.feature.investments.resources.trading_tick
import com.mk.daftar.feature.investments.resources.trading_title
import com.mk.daftar.feature.investments.resources.trading_total_brokerage
import com.mk.daftar.feature.investments.resources.trading_total_fees
import com.mk.daftar.feature.investments.resources.trading_total_third_party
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
    var breakdownOpen by remember { mutableStateOf(false) }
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
                Row(horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
                    TradingField(
                        label = "${stringResource(Res.string.trading_buy)} · $egp",
                        value = state.buyText,
                        onValueChange = { onIntent(TradingCalculatorIntent.BuyChanged(it)) },
                        error = state.buyError,
                        placeholder = stringResource(Res.string.trading_example, "138.10"),
                        modifier = Modifier.weight(1f),
                    )
                    TradingField(
                        label = "${stringResource(Res.string.trading_sell)} · $egp",
                        value = state.sellShown,
                        onValueChange = { onIntent(TradingCalculatorIntent.SellChanged(it)) },
                        error = state.sellError,
                        placeholder = stringResource(Res.string.trading_example, "138.80"),
                        badge = badge(TradingSource.SELL),
                        modifier = Modifier.weight(1f),
                    )
                }
                SettlementControl(state = state, onIntent = onIntent)
                BrokerageCard(state = state, onIntent = onIntent, egp = egp)
                ThirdPartyCard(
                    state = state,
                    onIntent = onIntent,
                    egp = egp,
                    onBreakdown = { breakdownOpen = true },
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

                TickCard(state = state, onIntent = onIntent, egp = egp)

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
                Ledger(state = state, egp = egp, onBreakdown = { breakdownOpen = true })
                Text(
                    text = stringResource(Res.string.trading_estimate_note),
                    style = typography.fineText,
                    color = colors.muted,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(Res.string.trading_privacy),
                    style = typography.fineText,
                    color = colors.muted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (breakdownOpen) BreakdownSheet(state = state, egp = egp, onDismiss = { breakdownOpen = false })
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

/** The settlement type, with the help line of the selected choice below it. */
@Composable
private fun SettlementControl(state: TradingCalculatorUiState, onIntent: (TradingCalculatorIntent) -> Unit) {
    val typography = DaftarTheme.typography
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
        Text(
            text = stringResource(Res.string.trading_settlement),
            style = typography.fieldLabel,
            modifier = Modifier.padding(top = DaftarSpacing.xs),
        )
        DaftarSegmentedControl(
            options = SettlementType.entries.map { "T+${it.ordinal}".isolated() },
            selectedIndex = state.settlement.ordinal,
            onSelect = { onIntent(TradingCalculatorIntent.SettlementChanged(SettlementType.entries[it])) },
        )
        Text(
            text = stringResource(state.settlement.help()),
            style = typography.fineText,
            color = DaftarTheme.colors.muted,
        )
    }
}

private fun SettlementType.help() = when (this) {
    SettlementType.T0 -> Res.string.trading_t0_help
    SettlementType.T1 -> Res.string.trading_t1_help
    SettlementType.T2 -> Res.string.trading_t2_help
}

/** The app's own commission per side: a fixed EGP amount, zero by default. */
@Composable
private fun BrokerageCard(state: TradingCalculatorUiState, onIntent: (TradingCalculatorIntent) -> Unit, egp: String) {
    DaftarCard {
        Text(text = stringResource(Res.string.trading_brokerage), style = DaftarTheme.typography.ledgerTitle)
        Row(horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
            TradingField(
                label = "${stringResource(Res.string.trading_side_buy)} · $egp",
                value = state.buyBrokerageText,
                onValueChange = { onIntent(TradingCalculatorIntent.BuyBrokerageChanged(it)) },
                error = state.buyBrokerageError,
                modifier = Modifier.weight(1f),
            )
            TradingField(
                label = "${stringResource(Res.string.trading_side_sell)} · $egp",
                value = state.sellBrokerageText,
                onValueChange = { onIntent(TradingCalculatorIntent.SellBrokerageChanged(it)) },
                error = state.sellBrokerageError,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** Third-party fees per side: the automatic estimate until the user types, then their own amount until they return. */
@Composable
private fun ThirdPartyCard(
    state: TradingCalculatorUiState,
    onIntent: (TradingCalculatorIntent) -> Unit,
    egp: String,
    onBreakdown: () -> Unit,
) {
    val typography = DaftarTheme.typography
    DaftarCard {
        Text(text = stringResource(Res.string.trading_third_party), style = typography.ledgerTitle)
        Row(horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs)) {
            for (side in TradingSide.entries) {
                val buy = side == TradingSide.BUY
                val manual = (if (buy) state.buyManualText else state.sellManualText) != null
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
                    TradingField(
                        label = "${stringResource(
                            if (buy) Res.string.trading_side_buy else Res.string.trading_side_sell,
                        )} · $egp",
                        value = if (buy) state.buyThirdPartyShown else state.sellThirdPartyShown,
                        onValueChange = { onIntent(TradingCalculatorIntent.ThirdPartyChanged(side, it)) },
                        error = state.thirdPartyError(side),
                        helper = stringResource(
                            if (manual) Res.string.trading_manual else Res.string.trading_automatic,
                        ),
                    )
                    if (manual) {
                        DaftarTextButton(onClick = { onIntent(TradingCalculatorIntent.ReturnToAutomatic(side)) }) {
                            Text(stringResource(Res.string.trading_restore_auto))
                        }
                    }
                    if (if (buy) state.buyManualWarning else state.sellManualWarning) {
                        Text(
                            text = stringResource(Res.string.trading_manual_warning),
                            style = typography.fineText,
                            color = DaftarTheme.colors.error,
                        )
                    }
                }
            }
        }
        Text(
            text = stringResource(Res.string.trading_automatic_help),
            style = typography.fineText,
            color = DaftarTheme.colors.muted,
        )
        DaftarTextButton(onClick = onBreakdown) { Text(stringResource(Res.string.trading_breakdown)) }
    }
}

/** The tick, collapsed to a header. */
@Composable
private fun TickCard(state: TradingCalculatorUiState, onIntent: (TradingCalculatorIntent) -> Unit, egp: String) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    DaftarCard {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = DaftarSpacing.touch)
                .clickable(role = Role.Button) { onIntent(TradingCalculatorIntent.ToggleTick) },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
        ) {
            Text(
                text = stringResource(Res.string.trading_tick),
                style = typography.ledgerTitle,
                modifier = Modifier.weight(1f),
            )
            Text(text = state.tickText.isolated(), style = typography.ledgerValue, color = colors.muted)
            DaftarIcon(
                icon = DaftarIcons.Chevron,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.graphicsLayer(rotationZ = if (state.tickOpen) -90f else 90f),
            )
        }
        if (state.tickOpen) {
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

/** Purchase to net percent, in the owner's order; the third-party row opens the breakdown. */
@Composable
private fun Ledger(state: TradingCalculatorUiState, egp: String, onBreakdown: () -> Unit) {
    val result = state.result
    val basis = state.breakEvenBasis
    DaftarCard {
        BreakdownRow(stringResource(Res.string.trading_purchase_value), basis?.buyValue, egp)
        BreakdownRow(stringResource(Res.string.trading_cost), basis?.totalCost, egp)
        BreakdownRow(stringResource(Res.string.trading_sell_value), result?.sellValue, egp)
        BreakdownRow(stringResource(Res.string.trading_net_sell), result?.netSell, egp)
        BreakdownRow(stringResource(Res.string.trading_total_brokerage), basis?.totalBrokerage, egp)
        BreakdownRow(
            title = stringResource(Res.string.trading_total_third_party),
            amount = result?.totalThirdParty ?: basis?.buyThirdParty,
            egp = egp,
            onClick = onBreakdown,
        )
        BreakdownRow(stringResource(Res.string.trading_total_fees), result?.totalFees, egp)
        BreakdownRow(stringResource(Res.string.trading_gross_profit), result?.grossProfit, egp, signed = true)
        BreakdownRow(stringResource(Res.string.trading_profit), result?.netProfit, egp, signed = true)
        DaftarLedgerRow(
            title = stringResource(Res.string.trading_pl_percent),
            value = {
                DaftarAmount(
                    amount = result?.profitPercent?.tradingSignedPercent(),
                    unit = "%",
                    style = DaftarTheme.typography.ledgerValue,
                    color = result?.profitPercent?.signColor() ?: DaftarTheme.colors.ink,
                )
            },
        )
    }
}

/** The third-party fee per recipient and side, plus what was actually used when a side is manual. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BreakdownSheet(state: TradingCalculatorUiState, egp: String, onDismiss: () -> Unit) {
    val typography = DaftarTheme.typography
    val colors = DaftarTheme.colors
    val buy = state.breakEvenBasis?.buyFees
    val sell = state.result?.sellFees
    val manual = state.buyManualText != null || state.sellManualText != null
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
                text = stringResource(Res.string.trading_breakdown),
                style = typography.sectionHeading,
                modifier = Modifier.semantics { heading() },
            )
            SheetRow(null, stringResource(Res.string.trading_side_buy), stringResource(Res.string.trading_side_sell))
            SheetRow(
                stringResource(Res.string.trading_egx),
                buy?.egx.money(egp),
                sell?.egx.money(egp),
            )
            SheetRow(stringResource(Res.string.trading_mcdr), buy?.mcdr.money(egp), sell?.mcdr.money(egp))
            SheetRow(stringResource(Res.string.trading_fra), buy?.fra.money(egp), sell?.fra.money(egp))
            SheetRow(
                stringResource(Res.string.trading_risk),
                buy?.riskInsurance.money(egp),
                sell?.riskInsurance.money(egp),
            )
            SheetRow(stringResource(Res.string.trading_stamp), buy?.stampDuty.money(egp), sell?.stampDuty.money(egp))
            SheetRow(
                stringResource(Res.string.trading_automatic_total),
                buy?.total.money(egp),
                sell?.total.money(egp),
                strong = true,
            )
            if (manual) {
                SheetRow(
                    stringResource(Res.string.trading_applied_total),
                    state.breakEvenBasis?.buyThirdParty.money(egp),
                    state.result?.sellThirdParty.money(egp),
                    strong = true,
                )
                Text(
                    stringResource(Res.string.trading_manual_breakdown),
                    style = typography.fineText,
                    color = colors.muted,
                )
            }
            Text(stringResource(Res.string.trading_execution_help), style = typography.fineText, color = colors.muted)
            if (state.settlement == SettlementType.T0) {
                Text(stringResource(Res.string.trading_refund_help), style = typography.fineText, color = colors.muted)
            }
            PrimaryButton(onClick = onDismiss, fullWidth = true) { Text(stringResource(DesignRes.string.result_done)) }
        }
    }
}

private fun Decimal?.money(egp: String): String = this?.let { "${it.tradingMoney()} $egp".isolated() } ?: "—"

/** A recipient with its buy and sell amounts; [title] is null for the column headings. */
@Composable
private fun SheetRow(title: String?, buy: String, sell: String, strong: Boolean = false) {
    val typography = DaftarTheme.typography
    val figure = if (title == null || !strong) typography.fineText else typography.ledgerValue
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
    ) {
        Text(
            text = title.orEmpty(),
            style = if (strong) typography.ledgerTitle else typography.body,
            modifier = Modifier.weight(1.4f),
        )
        Text(text = buy, style = figure, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        Text(text = sell, style = figure, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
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
private fun BreakdownRow(
    title: String,
    amount: Decimal?,
    egp: String,
    signed: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    DaftarLedgerRow(
        title = title,
        onClick = onClick,
        value = {
            DaftarAmount(
                amount = if (signed) amount?.tradingSignedMoney() else amount?.tradingMoney(),
                unit = egp,
                style = DaftarTheme.typography.ledgerValue,
                color = if (signed) amount?.signColor() ?: DaftarTheme.colors.ink else DaftarTheme.colors.ink,
            )
        },
    )
}

@Composable
private fun Decimal.signColor(): Color = when (tradingSign()) {
    TradingSign.Profit -> DaftarTheme.colors.primary
    TradingSign.Loss -> DaftarTheme.colors.error
    TradingSign.Even -> DaftarTheme.colors.muted
}
