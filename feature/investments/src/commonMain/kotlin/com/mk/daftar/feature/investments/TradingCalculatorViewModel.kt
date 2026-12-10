package com.mk.daftar.feature.investments

import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.TradingSettingsRepository
import com.mk.daftar.core.domain.trading.SettlementType
import com.mk.daftar.core.domain.trading.TradingCalculator
import com.mk.daftar.core.domain.trading.TradingFeeSettings
import com.mk.daftar.core.domain.trading.TradingInput
import com.mk.daftar.core.domain.trading.TradingInputError
import com.mk.daftar.core.domain.trading.TradingResult
import com.mk.daftar.core.domain.trading.TradingTarget
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.ui.mvi.MviViewModel
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The field the results are solved from: the one the user edited last. The other two only display what follows. */
enum class TradingSource { SELL, AMOUNT, PERCENT }

enum class TradingSide { BUY, SELL }

/** What a field's helper line says; the screen maps each to its string. */
enum class TradingFieldError { Number, Quantity, Positive, Fee, Target }

/**
 * Raw typed text plus [source]. Everything shown beyond the typed text comes from the engine on read, so a computed
 * figure is never fed back as input. Brokerage starts at zero, settlement at T+2, the tick at 0.01; a blank brokerage is
 * zero. A third-party fee is automatic while its manual text is null; typing in it sets the manual text, and only
 * returning to automatic clears it. [buyManualWarning] and [sellManualWarning] flag a manual fee that outlived a change
 * to the trade.
 */
data class TradingCalculatorUiState(
    val quantityText: String = "",
    val buyText: String = "",
    val sellText: String = "",
    val amountText: String = "",
    val percentText: String = "",
    val source: TradingSource = TradingSource.SELL,
    val buyBrokerageText: String = "0",
    val sellBrokerageText: String = "0",
    val settlement: SettlementType = SettlementType.T2,
    val tickText: String = TradingCalculator.DEFAULT_TICK.toPlainString(),
    val tickOpen: Boolean = false,
    val buyManualText: String? = null,
    val sellManualText: String? = null,
    val buyManualWarning: Boolean = false,
    val sellManualWarning: Boolean = false,
    val saveFailed: Boolean = false,
) : UiState {
    private fun nonNegative(text: String): Decimal? = when (val e = entryOf(text, signed = true)) {
        Entry.Invalid -> null
        Entry.Blank -> Decimal.ZERO
        is Entry.Value -> e.value
    }

    /** The settings as typed, or null while any of them is not a usable number. */
    val settings: TradingFeeSettings?
        get() {
            val tick = (entryOf(tickText, signed = true) as? Entry.Value)?.value ?: return null
            val parsed = TradingFeeSettings(
                buyBrokerage = nonNegative(buyBrokerageText) ?: return null,
                sellBrokerage = nonNegative(sellBrokerageText) ?: return null,
                settlement = settlement,
                tick = tick,
            )
            return parsed.takeIf { TradingCalculator.settingsError(it) == null }
        }

    /** The trade fields whose change leaves a manual third-party fee out of date. */
    internal val tradeSignature: List<Any>
        get() = listOf(quantityText, buyText, sellText, amountText, percentText, source, settlement)

    private val targetEntry: Entry
        get() = when (source) {
            TradingSource.SELL -> entryOf(sellText)
            TradingSource.AMOUNT -> entryOf(amountText, signed = true)
            TradingSource.PERCENT -> entryOf(percentText, signed = true)
        }

    private fun manualAmount(text: String?): Decimal? = text?.let { nonNegative(it) }

    /** Null until every needed input is a valid number; then the engine's verdict. */
    private fun calculate(target: TradingTarget?): Outcome<TradingResult, TradingInputError>? {
        val quantity = (entryOf(quantityText) as? Entry.Value)?.value ?: return null
        val buy = (entryOf(buyText) as? Entry.Value)?.value ?: return null
        if (buyManualText != null && manualAmount(buyManualText) == null) return null
        if (sellManualText != null && manualAmount(sellManualText) == null) return null
        val input = TradingInput(
            quantity = quantity,
            buyPrice = buy,
            target = target ?: return null,
            settings = settings ?: return null,
            buyThirdPartyOverride = manualAmount(buyManualText),
            sellThirdPartyOverride = manualAmount(sellManualText),
        )
        return TradingCalculator.calculate(input)
    }

    val calculation: Outcome<TradingResult, TradingInputError>?
        get() {
            val value = (targetEntry as? Entry.Value)?.value ?: return null
            return calculate(
                when (source) {
                    TradingSource.SELL -> TradingTarget.SellPrice(value)
                    TradingSource.AMOUNT -> TradingTarget.ProfitAmount(value)
                    TradingSource.PERCENT -> TradingTarget.ProfitPercent(value)
                },
            )
        }

    val result: TradingResult? get() = (calculation as? Outcome.Success)?.data

    /** Break-even and cost need only the quantity, buy price and fees, so they show before any target is typed. */
    val breakEvenBasis: TradingResult?
        get() = (calculate(TradingTarget.ProfitAmount(Decimal.ZERO)) as? Outcome.Success)?.data

    /** What a third-party field shows: its manual text, or the automatic estimate while it is automatic. */
    val buyThirdPartyShown: String get() = buyManualText ?: breakEvenBasis?.buyFees?.total?.fixed(2).orEmpty()

    val sellThirdPartyShown: String get() = sellManualText ?: result?.sellFees?.total?.fixed(2).orEmpty()

    /** Places shown on prices: the tick's own precision. */
    val priceScale: Int get() = settings?.tick?.fractionDigits ?: 2

    private val buyPrice: Decimal? get() = (entryOf(buyText) as? Entry.Value)?.value

    /** Places for the break-even difference: a tick multiple minus the buy price. */
    val differenceScale: Int get() = maxOf(priceScale, buyPrice?.fractionDigits ?: 0)

    /** What each linked field shows: its own text when it is the source, otherwise the engine's figure or blank. */
    val sellShown: String
        get() = if (source == TradingSource.SELL) sellText else result?.sellPrice?.fixed(priceScale).orEmpty()

    val amountShown: String
        get() = if (source == TradingSource.AMOUNT) {
            amountText
        } else {
            (if (source == TradingSource.PERCENT) result?.targetAmount else result?.netProfit)?.fixed(2).orEmpty()
        }

    val percentShown: String
        get() = if (source == TradingSource.PERCENT) {
            percentText
        } else {
            (if (source == TradingSource.AMOUNT) result?.targetPercent else result?.profitPercent)?.fixed(2).orEmpty()
        }

    private fun number(text: String, signed: Boolean = false, check: (Decimal) -> TradingFieldError?) =
        when (val e = entryOf(text, signed)) {
            Entry.Blank -> null
            Entry.Invalid -> TradingFieldError.Number
            is Entry.Value -> check(e.value)
        }

    private fun positive(value: Decimal) = if (value <= Decimal.ZERO) TradingFieldError.Positive else null

    val quantityError: TradingFieldError?
        get() = number(quantityText) {
            if (it <= Decimal.ZERO || it.fractionDigits != 0) TradingFieldError.Quantity else null
        }

    val buyError: TradingFieldError? get() = number(buyText, check = ::positive)

    val sellError: TradingFieldError?
        get() = if (source == TradingSource.SELL) number(sellText, check = ::positive) else null

    private fun targetError(field: TradingSource, text: String): TradingFieldError? {
        if (source != field) return null
        number(text, signed = true) { null }?.let { return it }
        return if ((calculation as? Outcome.Failure)?.error == TradingInputError.TargetOutOfRange) {
            TradingFieldError.Target
        } else {
            null
        }
    }

    val amountError: TradingFieldError? get() = targetError(TradingSource.AMOUNT, amountText)

    val percentError: TradingFieldError? get() = targetError(TradingSource.PERCENT, percentText)

    private fun feeError(text: String) =
        number(text, signed = true) { if (it < Decimal.ZERO) TradingFieldError.Fee else null }

    val buyBrokerageError: TradingFieldError? get() = feeError(buyBrokerageText)
    val sellBrokerageError: TradingFieldError? get() = feeError(sellBrokerageText)

    fun thirdPartyError(side: TradingSide): TradingFieldError? =
        feeError((if (side == TradingSide.BUY) buyManualText else sellManualText).orEmpty())

    val tickError: TradingFieldError? get() = number(tickText, signed = true, check = ::positive)
}

sealed interface TradingCalculatorIntent : UiIntent {
    data class QuantityChanged(val text: String) : TradingCalculatorIntent

    data class BuyChanged(val text: String) : TradingCalculatorIntent

    data class SellChanged(val text: String) : TradingCalculatorIntent

    data class AmountChanged(val text: String) : TradingCalculatorIntent

    data class PercentChanged(val text: String) : TradingCalculatorIntent

    /** Flips the sign of what the field shows and makes it the source, for keyboards without a minus. */
    data class FlipSign(val field: TradingSource) : TradingCalculatorIntent

    data class BuyBrokerageChanged(val text: String) : TradingCalculatorIntent

    data class SellBrokerageChanged(val text: String) : TradingCalculatorIntent

    data class SettlementChanged(val settlement: SettlementType) : TradingCalculatorIntent

    /** Typing in a third-party field makes that side manual; focusing it does not. */
    data class ThirdPartyChanged(val side: TradingSide, val text: String) : TradingCalculatorIntent

    data class ReturnToAutomatic(val side: TradingSide) : TradingCalculatorIntent

    data class TickChanged(val text: String) : TradingCalculatorIntent

    data object ToggleTick : TradingCalculatorIntent

    /** Clears the trade, the targets and the manual fees; brokerage, settlement and tick stay. */
    data object Reset : TradingCalculatorIntent
}

/**
 * The stock trading calculator. The trade and any manual third-party fee live only in this state and die with the
 * screen. Brokerage, settlement and tick load on open and save by themselves, debounced, once they are valid; nothing
 * else is stored.
 */
class TradingCalculatorViewModel(private val settings: TradingSettingsRepository) :
    MviViewModel<TradingCalculatorUiState, TradingCalculatorIntent, InvestmentEffect>(TradingCalculatorUiState()) {
    private var loaded = false
    private var saveJob: Job? = null

    init {
        viewModelScope.launch {
            val stored = settings.load()
            reduce {
                copy(
                    buyBrokerageText = stored.buyBrokerage.toPlainString(),
                    sellBrokerageText = stored.sellBrokerage.toPlainString(),
                    settlement = stored.settlement,
                    tickText = stored.tick.toPlainString(),
                )
            }
            loaded = true
        }
    }

    override fun onIntent(intent: TradingCalculatorIntent) {
        when (intent) {
            is TradingCalculatorIntent.QuantityChanged -> editTrade { copy(quantityText = intent.text) }

            is TradingCalculatorIntent.BuyChanged -> editTrade { copy(buyText = intent.text) }

            is TradingCalculatorIntent.SellChanged ->
                editTrade { copy(sellText = intent.text, source = TradingSource.SELL) }

            is TradingCalculatorIntent.AmountChanged ->
                editTrade { copy(amountText = intent.text, source = TradingSource.AMOUNT) }

            is TradingCalculatorIntent.PercentChanged ->
                editTrade { copy(percentText = intent.text, source = TradingSource.PERCENT) }

            is TradingCalculatorIntent.FlipSign -> flip(intent.field)

            is TradingCalculatorIntent.SettlementChanged -> {
                editTrade { copy(settlement = intent.settlement) }
                saveSettings()
            }

            is TradingCalculatorIntent.BuyBrokerageChanged -> changeSettings { copy(buyBrokerageText = intent.text) }

            is TradingCalculatorIntent.SellBrokerageChanged -> changeSettings { copy(sellBrokerageText = intent.text) }

            is TradingCalculatorIntent.TickChanged -> changeSettings { copy(tickText = intent.text) }

            is TradingCalculatorIntent.ThirdPartyChanged -> reduce {
                if (intent.side == TradingSide.BUY) {
                    copy(buyManualText = intent.text, buyManualWarning = false)
                } else {
                    copy(sellManualText = intent.text, sellManualWarning = false)
                }
            }

            is TradingCalculatorIntent.ReturnToAutomatic -> reduce {
                if (intent.side == TradingSide.BUY) {
                    copy(buyManualText = null, buyManualWarning = false)
                } else {
                    copy(sellManualText = null, sellManualWarning = false)
                }
            }

            TradingCalculatorIntent.ToggleTick -> reduce { copy(tickOpen = !tickOpen) }

            TradingCalculatorIntent.Reset -> reduce {
                copy(
                    quantityText = "",
                    buyText = "",
                    sellText = "",
                    amountText = "",
                    percentText = "",
                    source = TradingSource.SELL,
                    buyManualText = null,
                    sellManualText = null,
                    buyManualWarning = false,
                    sellManualWarning = false,
                )
            }
        }
    }

    /** Changes the trade; a manual fee that stays in force through a real change is flagged, never rewritten. */
    private fun editTrade(change: TradingCalculatorUiState.() -> TradingCalculatorUiState) = reduce {
        val next = change()
        if (next.tradeSignature == tradeSignature) {
            next
        } else {
            next.copy(
                buyManualWarning = next.buyManualText != null,
                sellManualWarning = next.sellManualText != null,
            )
        }
    }

    private fun flip(field: TradingSource) {
        val state = currentState
        val shown = if (field == TradingSource.AMOUNT) state.amountShown else state.percentShown
        val flipped = if (shown.startsWith("-")) shown.removePrefix("-") else "-$shown"
        editTrade {
            if (field == TradingSource.AMOUNT) {
                copy(amountText = flipped, source = field)
            } else {
                copy(percentText = flipped, source = field)
            }
        }
    }

    private fun changeSettings(change: TradingCalculatorUiState.() -> TradingCalculatorUiState) {
        reduce(change)
        saveSettings()
    }

    private fun saveSettings() {
        saveJob?.cancel()
        val valid = currentState.settings
        if (!loaded || valid == null) return
        saveJob = viewModelScope.launch {
            delay(SAVE_DEBOUNCE_MS)
            val saved = settings.save(valid)
            reduce { copy(saveFailed = saved is Outcome.Failure) }
        }
    }

    private companion object {
        const val SAVE_DEBOUNCE_MS = 500L
    }
}
