package com.mk.daftar.feature.gold.thndr.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarAmount
import com.mk.daftar.core.designsystem.component.DaftarDateField
import com.mk.daftar.core.designsystem.component.DaftarFieldKind
import com.mk.daftar.core.designsystem.component.DaftarFooterAction
import com.mk.daftar.core.designsystem.component.DaftarNotePanel
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarResultState
import com.mk.daftar.core.designsystem.component.DaftarResultTone
import com.mk.daftar.core.designsystem.component.DaftarSelectField
import com.mk.daftar.core.designsystem.component.DaftarSkeleton
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.core.designsystem.component.DaftarTextField
import com.mk.daftar.core.designsystem.component.DaftarTopBar
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.resources.btn_saving
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.navigation.LeaveRequest
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.ui.mvi.CollectEffects
import com.mk.daftar.core.ui.shell.DesktopWidths
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.desktopPage
import com.mk.daftar.core.ui.shell.pageScroll
import com.mk.daftar.feature.gold.GoldAction
import com.mk.daftar.feature.gold.GoldBusy
import com.mk.daftar.feature.gold.GoldEffect
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.editor.GoldConfirmation
import com.mk.daftar.feature.gold.resources.Res
import com.mk.daftar.feature.gold.resources.thndr_break_even_info
import com.mk.daftar.feature.gold.resources.thndr_buy_be_note
import com.mk.daftar.feature.gold.resources.thndr_buy_be_title
import com.mk.daftar.feature.gold.resources.thndr_buy_date
import com.mk.daftar.feature.gold.resources.thndr_buy_fee
import com.mk.daftar.feature.gold.resources.thndr_buy_grams
import com.mk.daftar.feature.gold.resources.thndr_buy_price
import com.mk.daftar.feature.gold.resources.thndr_buy_title
import com.mk.daftar.feature.gold.resources.thndr_common_back_to_editing
import com.mk.daftar.feature.gold.resources.thndr_common_conflict
import com.mk.daftar.feature.gold.resources.thndr_common_delete_action
import com.mk.daftar.feature.gold.resources.thndr_common_discard_action
import com.mk.daftar.feature.gold.resources.thndr_common_discard_message
import com.mk.daftar.feature.gold.resources.thndr_common_discard_title
import com.mk.daftar.feature.gold.resources.thndr_common_keep_editing
import com.mk.daftar.feature.gold.resources.thndr_common_load_failed
import com.mk.daftar.feature.gold.resources.thndr_common_missing_message
import com.mk.daftar.feature.gold.resources.thndr_common_missing_title
import com.mk.daftar.feature.gold.resources.thndr_common_reload_action
import com.mk.daftar.feature.gold.resources.thndr_common_unit_egp
import com.mk.daftar.feature.gold.resources.thndr_compare_buy
import com.mk.daftar.feature.gold.resources.thndr_compare_choose
import com.mk.daftar.feature.gold.resources.thndr_compare_empty
import com.mk.daftar.feature.gold.resources.thndr_compare_invalid
import com.mk.daftar.feature.gold.resources.thndr_cost_sold
import com.mk.daftar.feature.gold.resources.thndr_delete_keep
import com.mk.daftar.feature.gold.resources.thndr_delete_message
import com.mk.daftar.feature.gold.resources.thndr_delete_title
import com.mk.daftar.feature.gold.resources.thndr_edit_buy_title
import com.mk.daftar.feature.gold.resources.thndr_edit_sell_title
import com.mk.daftar.feature.gold.resources.thndr_error_date
import com.mk.daftar.feature.gold.resources.thndr_error_fee
import com.mk.daftar.feature.gold.resources.thndr_error_grams
import com.mk.daftar.feature.gold.resources.thndr_error_price
import com.mk.daftar.feature.gold.resources.thndr_fee
import com.mk.daftar.feature.gold.resources.thndr_grams_helper
import com.mk.daftar.feature.gold.resources.thndr_ledger_delete
import com.mk.daftar.feature.gold.resources.thndr_ledger_save
import com.mk.daftar.feature.gold.resources.thndr_net_even
import com.mk.daftar.feature.gold.resources.thndr_net_loss
import com.mk.daftar.feature.gold.resources.thndr_net_proceeds
import com.mk.daftar.feature.gold.resources.thndr_net_profit
import com.mk.daftar.feature.gold.resources.thndr_result_average_note
import com.mk.daftar.feature.gold.resources.thndr_save_buy
import com.mk.daftar.feature.gold.resources.thndr_save_sell
import com.mk.daftar.feature.gold.resources.thndr_sell_context
import com.mk.daftar.feature.gold.resources.thndr_sell_date
import com.mk.daftar.feature.gold.resources.thndr_sell_fee
import com.mk.daftar.feature.gold.resources.thndr_sell_grams
import com.mk.daftar.feature.gold.resources.thndr_sell_grams_helper
import com.mk.daftar.feature.gold.resources.thndr_sell_grams_over
import com.mk.daftar.feature.gold.resources.thndr_sell_none
import com.mk.daftar.feature.gold.resources.thndr_sell_price
import com.mk.daftar.feature.gold.resources.thndr_sell_title
import com.mk.daftar.feature.gold.resources.thndr_total_paid
import com.mk.daftar.feature.gold.resources.thndr_value_before_fee
import com.mk.daftar.feature.gold.thndr.ResultSign
import com.mk.daftar.feature.gold.thndr.ThndrTradeIntent
import com.mk.daftar.feature.gold.thndr.ThndrTradeTarget
import com.mk.daftar.feature.gold.thndr.ThndrTradeUiState
import com.mk.daftar.feature.gold.thndr.ThndrTradeViewModel
import com.mk.daftar.feature.gold.thndr.cairoLocalOf
import com.mk.daftar.feature.gold.thndr.isolated
import com.mk.daftar.feature.gold.thndr.resultSign
import com.mk.daftar.feature.gold.thndr.thndrGrams
import com.mk.daftar.feature.gold.thndr.thndrMoney
import com.mk.daftar.feature.gold.thndr.thndrSignedMoney
import com.mk.daftar.feature.gold.thndr.thndrSignedPercent
import com.mk.daftar.feature.gold.ui.GoldConfirmDialog
import com.mk.daftar.feature.gold.ui.GoldFailureNote
import com.mk.daftar.feature.gold.ui.RevealPrompt
import kotlin.time.Clock
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** The editor for a new Thndr gold purchase or sale, or one recorded trade. It leaves only through a confirmed path. */
@Composable
fun ThndrTradeScreen(target: ThndrTradeTarget, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: ThndrTradeViewModel = koinViewModel(
        key = "thndr-trade-$target",
        parameters = { parametersOf(target) },
    )
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEffects(viewModel.effects) { effect ->
        if (effect == GoldEffect.Completed) navigator.goBack()
    }
    DisposableEffect(viewModel, navigator) {
        val unregister = navigator.leaveGuard.register(viewModel) { _, proceed ->
            viewModel.onLeaveRequested { _ -> proceed() }
        }
        onDispose { unregister() }
    }
    ThndrTradeContent(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = { navigator.requestLeave(LeaveRequest.Back) },
        modifier = modifier,
    )
}

/**
 * The editor as it is drawn. Results follow every keystroke. A concealed form shows no field and no keyboard. Save sits
 * in the footer above the keyboard, because the shell applies the IME inset to the whole screen.
 */
@Composable
fun ThndrTradeContent(
    state: ThndrTradeUiState,
    onIntent: (ThndrTradeIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(state.concealed) {
        if (state.concealed) {
            focusManager.clearFocus()
            keyboard?.hide()
        }
    }
    val buy = state.kind == GoldTradeKind.BUY
    val editable = state.phase == GoldPhase.Ready && !state.concealed && !state.completed && state.busy == null
    val showsForm = state.phase == GoldPhase.Ready && !state.concealed && !state.completed
    ShellScreen(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DaftarTopBar(
                title = stringResource(
                    when {
                        state.isNew && buy -> Res.string.thndr_buy_title
                        state.isNew -> Res.string.thndr_sell_title
                        buy -> Res.string.thndr_edit_buy_title
                        else -> Res.string.thndr_edit_sell_title
                    },
                ),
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
                when (state.phase) {
                    GoldPhase.Loading -> repeat(3) { DaftarSkeleton() }

                    GoldPhase.Locked, GoldPhase.Empty -> Unit

                    GoldPhase.Missing -> DaftarResultState(
                        title = stringResource(Res.string.thndr_common_missing_title),
                        message = stringResource(Res.string.thndr_common_missing_message),
                        primaryLabel = stringResource(DesignRes.string.btn_back),
                        onPrimary = onBack,
                        tone = DaftarResultTone.Error,
                    )

                    is GoldPhase.Failed -> DaftarResultState(
                        title = stringResource(Res.string.thndr_common_load_failed),
                        message = stringResource(Res.string.thndr_common_load_failed),
                        primaryLabel = stringResource(DesignRes.string.btn_back),
                        onPrimary = onBack,
                        tone = DaftarResultTone.Error,
                    )

                    GoldPhase.Ready -> when {
                        state.concealed -> RevealPrompt(
                            onReveal = { onIntent(ThndrTradeIntent.RevealForm) },
                            onCancel = onBack,
                        )

                        state.completed -> Unit

                        else -> ThndrTradeForm(state = state, editable = editable, onIntent = onIntent)
                    }
                }
            }
            if (showsForm) {
                DaftarFooterAction {
                    PrimaryButton(
                        onClick = { onIntent(ThndrTradeIntent.Save) },
                        fullWidth = true,
                        enabled = editable && !state.conflict && state.canSave,
                        loading = state.busy == GoldBusy.Saving,
                    ) {
                        Text(
                            stringResource(
                                when {
                                    state.busy == GoldBusy.Saving -> DesignRes.string.btn_saving
                                    buy -> Res.string.thndr_save_buy
                                    else -> Res.string.thndr_save_sell
                                },
                            ),
                        )
                    }
                }
            }
        }
    }
    val idle = state.busy == null
    when (state.confirmation) {
        GoldConfirmation.Delete -> GoldConfirmDialog(
            title = stringResource(Res.string.thndr_delete_title),
            message = stringResource(Res.string.thndr_delete_message),
            primaryLabel = stringResource(Res.string.thndr_delete_keep),
            onPrimary = { onIntent(ThndrTradeIntent.DismissConfirmation) },
            onDismiss = { onIntent(ThndrTradeIntent.DismissConfirmation) },
            destructiveLabel = stringResource(Res.string.thndr_common_delete_action),
            onDestructive = { if (idle) onIntent(ThndrTradeIntent.ConfirmDelete) },
        )

        GoldConfirmation.Discard -> GoldConfirmDialog(
            title = stringResource(Res.string.thndr_common_discard_title),
            message = stringResource(Res.string.thndr_common_discard_message),
            primaryLabel = stringResource(Res.string.thndr_common_keep_editing),
            onPrimary = { onIntent(ThndrTradeIntent.DismissConfirmation) },
            onDismiss = { onIntent(ThndrTradeIntent.DismissConfirmation) },
            destructiveLabel = stringResource(Res.string.thndr_common_discard_action),
            onDestructive = { if (idle) onIntent(ThndrTradeIntent.ConfirmDiscard) },
        )

        GoldConfirmation.Reload -> GoldConfirmDialog(
            title = stringResource(Res.string.thndr_common_discard_title),
            message = stringResource(Res.string.thndr_common_discard_message),
            primaryLabel = stringResource(Res.string.thndr_common_keep_editing),
            onPrimary = { onIntent(ThndrTradeIntent.DismissConfirmation) },
            onDismiss = { onIntent(ThndrTradeIntent.DismissConfirmation) },
            destructiveLabel = stringResource(Res.string.thndr_common_reload_action),
            onDestructive = { if (idle) onIntent(ThndrTradeIntent.ConfirmReload) },
        )

        null -> Unit
    }
}

@Composable
private fun ThndrTradeForm(state: ThndrTradeUiState, editable: Boolean, onIntent: (ThndrTradeIntent) -> Unit) {
    val colors = DaftarTheme.colors
    val typography = DaftarTheme.typography
    val egp = stringResource(Res.string.thndr_common_unit_egp)
    val buy = state.kind == GoldTradeKind.BUY
    val held = state.heldGrams
    var pickingDate by remember { mutableStateOf(false) }
    var choosingBuy by remember { mutableStateOf(false) }
    var showInfo by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        if (state.conflict) {
            DaftarNotePanel(
                tone = DaftarNoteTone.Warning,
                icon = DaftarIcons.Alert,
                action = {
                    DaftarTextButton(
                        onClick = { onIntent(ThndrTradeIntent.RequestReload) },
                        enabled =
                            state.busy == null,
                    ) {
                        Text(stringResource(Res.string.thndr_common_reload_action))
                    }
                },
            ) { Text(stringResource(Res.string.thndr_common_conflict)) }
        }
        state.failure?.let { failure ->
            if (failure.error == StorageError.InvalidInput) {
                DaftarNotePanel(
                    tone = DaftarNoteTone.Error,
                    icon = DaftarIcons.Alert,
                    action = {
                        DaftarTextButton(onClick = { onIntent(ThndrTradeIntent.DismissFailure) }) {
                            Text(stringResource(Res.string.thndr_common_back_to_editing))
                        }
                    },
                ) {
                    Text(
                        stringResource(
                            if (failure.action == GoldAction.Delete) {
                                Res.string.thndr_ledger_delete
                            } else {
                                Res.string.thndr_ledger_save
                            },
                        ),
                    )
                }
            } else {
                GoldFailureNote(
                    failure = failure,
                    onRetry = {
                        onIntent(
                            if (failure.action == GoldAction.Save) {
                                ThndrTradeIntent.Save
                            } else {
                                ThndrTradeIntent.RequestDelete
                            },
                        )
                    },
                    onBackToEditing = { onIntent(ThndrTradeIntent.DismissFailure) },
                )
            }
        }
        if (!buy) {
            DaftarNotePanel {
                val average = state.others?.averageCostPerGram
                Text(
                    if (held != null && held > Decimal.ZERO && average != null) {
                        stringResource(
                            Res.string.thndr_sell_context,
                            held.thndrGrams().isolated(),
                            average.thndrMoney().isolated(),
                        )
                    } else {
                        stringResource(Res.string.thndr_sell_none)
                    },
                )
            }
        }
        DaftarTextField(
            label = stringResource(if (buy) Res.string.thndr_buy_price else Res.string.thndr_sell_price),
            value = state.draft.priceText,
            onValueChange = { onIntent(ThndrTradeIntent.PriceChanged(it)) },
            kind = DaftarFieldKind.Decimal,
            helper = if (state.priceInvalid) stringResource(Res.string.thndr_error_price) else null,
            invalid = state.priceInvalid,
            enabled = editable,
        )
        DaftarTextField(
            label = stringResource(if (buy) Res.string.thndr_buy_grams else Res.string.thndr_sell_grams),
            value = state.draft.gramsText,
            onValueChange = { onIntent(ThndrTradeIntent.GramsChanged(it)) },
            kind = DaftarFieldKind.Decimal,
            helper = when {
                state.oversold -> stringResource(
                    Res.string.thndr_sell_grams_over,
                    (held ?: Decimal.ZERO).thndrGrams().isolated(),
                )

                state.gramsInvalid -> stringResource(Res.string.thndr_error_grams)

                !buy && held != null -> stringResource(Res.string.thndr_sell_grams_helper, held.thndrGrams().isolated())

                else -> stringResource(Res.string.thndr_grams_helper)
            },
            invalid = state.oversold || state.gramsInvalid,
            enabled = editable,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
            DaftarTextField(
                label = stringResource(if (buy) Res.string.thndr_buy_fee else Res.string.thndr_sell_fee),
                value = state.draft.feeText,
                onValueChange = { onIntent(ThndrTradeIntent.FeeChanged(it)) },
                modifier = Modifier.weight(1f),
                kind = DaftarFieldKind.Decimal,
                helper = if (state.feeInvalid) stringResource(Res.string.thndr_error_fee) else null,
                invalid = state.feeInvalid,
                enabled = editable,
            )
            DaftarDateField(
                label = stringResource(if (buy) Res.string.thndr_buy_date else Res.string.thndr_sell_date),
                selectedText = thndrDateText(state.draft.date),
                onClick = { pickingDate = true },
                modifier = Modifier.weight(1.3f),
                helper = if (state.dateInvalid) stringResource(Res.string.thndr_error_date) else null,
                invalid = state.dateInvalid,
                enabled = editable,
            )
        }
        if (!buy) {
            val chosen = state.compareBuy
            DaftarSelectField(
                label = stringResource(Res.string.thndr_compare_buy),
                selectedText = chosen?.let { compareOptionText(it) },
                onClick = { choosingBuy = true },
                placeholder = stringResource(Res.string.thndr_compare_choose),
                helper = when {
                    state.compareInvalid -> stringResource(Res.string.thndr_compare_invalid)
                    state.compareEmpty -> stringResource(Res.string.thndr_compare_empty)
                    else -> null
                },
                invalid = state.compareInvalid,
                enabled = editable && !state.compareEmpty,
                expanded = choosingBuy,
            )
        }
        if (buy) {
            val cost = state.purchase
            ThndrFigureGroup {
                ThndrFigureRow(
                    label = stringResource(Res.string.thndr_value_before_fee),
                    amount = cost?.valueBeforeFee?.thndrMoney(),
                    divider = false,
                )
                ThndrFigureRow(label = stringResource(Res.string.thndr_fee), amount = cost?.fee?.thndrMoney())
                ThndrFigureRow(
                    label = stringResource(Res.string.thndr_total_paid),
                    amount = cost?.totalPaid?.thndrMoney(),
                    strong = true,
                )
            }
            BreakEvenBlock(
                title = stringResource(Res.string.thndr_buy_be_title),
                figure = {
                    DaftarAmount(
                        amount = cost?.effectiveCostPerGram?.thndrMoney(),
                        unit = egp,
                        style = typography.heroAmount,
                        color = colors.gold,
                    )
                },
                note = stringResource(Res.string.thndr_buy_be_note),
                infoLabel = stringResource(Res.string.thndr_break_even_info),
                onInfo = { showInfo = true },
            )
        } else {
            val sale = state.sale
            ThndrFigureGroup {
                ThndrFigureRow(
                    label = stringResource(Res.string.thndr_net_proceeds),
                    amount = sale?.proceeds?.thndrMoney(),
                    divider = false,
                )
                ThndrFigureRow(
                    label = stringResource(Res.string.thndr_cost_sold),
                    amount = sale?.costOfSold?.thndrMoney(),
                )
            }
            val sign = sale?.netProfit?.resultSign() ?: ResultSign.Neutral
            ResultBlock(
                sign = sign,
                label = stringResource(
                    when (sign) {
                        ResultSign.Profit -> Res.string.thndr_net_profit
                        ResultSign.Loss -> Res.string.thndr_net_loss
                        ResultSign.Neutral -> Res.string.thndr_net_even
                    },
                ),
                fine = stringResource(Res.string.thndr_result_average_note),
            ) {
                DaftarAmount(
                    amount = sale?.netProfit?.thndrSignedMoney(),
                    unit = sale?.let { "$egp · \u2066${it.profitPercent?.thndrSignedPercent() ?: "—"}%\u2069" } ?: egp,
                    style = typography.heroAmount,
                    color = sign.color(),
                )
            }
            state.comparison?.let { comparison ->
                Text(
                    text = comparisonText(comparison, state.draft.date, hidden = false, hiddenText = ""),
                    style = typography.fineText,
                    color = comparisonColor(comparison, hidden = false),
                )
            }
        }
        if (!state.isNew) {
            DaftarTextButton(
                onClick = { onIntent(ThndrTradeIntent.RequestDelete) },
                fullWidth = true,
                enabled = editable,
            ) { Text(stringResource(Res.string.thndr_common_delete_action)) }
        }
    }
    if (pickingDate) {
        CairoDatePicker(
            initial = state.draft.date,
            today = cairoLocalOf(Clock.System.now()).date,
            onPick = { picked ->
                pickingDate = false
                onIntent(ThndrTradeIntent.DateChosen(picked))
            },
            onDismiss = { pickingDate = false },
        )
    }
    if (choosingBuy) {
        ThndrCompareSheet(
            buys = state.eligibleBuys,
            selectedId = state.compareBuy?.id,
            onPick = { picked ->
                choosingBuy = false
                onIntent(ThndrTradeIntent.CompareBuyChosen(picked))
            },
            onDismiss = { choosingBuy = false },
        )
    }
    if (showInfo) ThndrInfoSheet(onDismiss = { showInfo = false })
}
