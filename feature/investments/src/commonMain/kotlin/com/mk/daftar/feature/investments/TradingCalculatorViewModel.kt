package com.mk.daftar.feature.investments

import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.TradingSettingsRepository
import com.mk.daftar.core.domain.trading.TradingCalculator
import com.mk.daftar.core.domain.trading.TradingFee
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

enum class TradingFeeMode { FIXED, PERCENT }

/** What a field's helper line says; the screen maps each to its string. */
enum class TradingFieldError { Number, Quantity, Positive, Fee, Rate, Target }

/**
 * Raw typed text plus [source]. Everything shown beyond the typed text comes from the engine on read, so a computed
 * figure is never fed back as input. Commissions and other fees start at zero, the tick at 0.01; a blank fee is zero.
 */
data class TradingCalculatorUiState(
    val quantityText: String = "",
    val buyText: String = "",
    val sellText: String = "",
    val amountText: String = "",
    val percentText: String = "",
    val source: TradingSource = TradingSource.SELL,
    val buyFeeMode: TradingFeeMode = TradingFeeMode.FIXED,
    val buyFeeText: String = "0",
    val sellFeeMode: TradingFeeMode = TradingFeeMode.FIXED,
    val sellFeeText: String = "0",
    val otherBuyText: String = "0",
    val otherSellText: String = "0",
    val tickText: String = TradingCalculator.DEFAULT_TICK.toPlainString(),
    val feesOpen: Boolean = false,
    val saveFailed: Boolean = false,
) : UiState {
    private fun fee(mode: TradingFeeMode, text: String): TradingFee? = when (val e = entryOf(text, signed = true)) {
        Entry.Invalid -> null
        Entry.Blank -> TradingFee.Fixed(Decimal.ZERO)
        is Entry.Value -> if (mode == TradingFeeMode.PERCENT) TradingFee.Percent(e.value) else TradingFee.Fixed(e.value)
    }

    private fun other(text: String): Decimal? = when (val e = entryOf(text, signed = true)) {
        Entry.Invalid -> null
        Entry.Blank -> Decimal.ZERO
        is Entry.Value -> e.value
    }

    /** The fee settings as typed, or null while any of them is not a usable number. */
    val settings: TradingFeeSettings?
        get() {
            val tick = (entryOf(tickText, signed = true) as? Entry.Value)?.value ?: return null
            val parsed = TradingFeeSettings(
                buyFee = fee(buyFeeMode, buyFeeText) ?: return null,
                sellFee = fee(sellFeeMode, sellFeeText) ?: return null,
                otherBuyFee = other(otherBuyText) ?: return null,
                otherSellFee = other(otherSellText) ?: return null,
                tick = tick,
            )
            return parsed.takeIf { TradingCalculator.settingsError(it) == null }
        }

    private val targetEntry: Entry
        get() = when (source) {
            TradingSource.SELL -> entryOf(sellText)
            TradingSource.AMOUNT -> entryOf(amountText, signed = true)
            TradingSource.PERCENT -> entryOf(percentText, signed = true)
        }

    /** Null until every needed input is a valid number; then the engine's verdict. */
    val calculation: Outcome<TradingResult, TradingInputError>?
        get() {
            val quantity = (entryOf(quantityText) as? Entry.Value)?.value ?: return null
            val buy = (entryOf(buyText) as? Entry.Value)?.value ?: return null
            val value = (targetEntry as? Entry.Value)?.value ?: return null
            val target = when (source) {
                TradingSource.SELL -> TradingTarget.SellPrice(value)
                TradingSource.AMOUNT -> TradingTarget.ProfitAmount(value)
                TradingSource.PERCENT -> TradingTarget.ProfitPercent(value)
            }
            return TradingCalculator.calculate(TradingInput(quantity, buy, target, settings ?: return null))
        }

    val result: TradingResult? get() = (calculation as? Outcome.Success)?.data

    /** Break-even and cost need only the quantity, buy price and fees, so they show before any target is typed. */
    val breakEvenBasis: TradingResult?
        get() {
            val quantity = (entryOf(quantityText) as? Entry.Value)?.value ?: return null
            val buy = (entryOf(buyText) as? Entry.Value)?.value ?: return null
            val input = TradingInput(quantity, buy, TradingTarget.ProfitAmount(Decimal.ZERO), settings ?: return null)
            return (TradingCalculator.calculate(input) as? Outcome.Success)?.data
        }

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

    private fun feeError(mode: TradingFeeMode, text: String) = number(text, signed = true) {
        when {
            it < Decimal.ZERO -> TradingFieldError.Fee
            mode == TradingFeeMode.PERCENT && it >= Decimal.fromLong(100) -> TradingFieldError.Rate
            else -> null
        }
    }

    val buyFeeError: TradingFieldError? get() = feeError(buyFeeMode, buyFeeText)
    val sellFeeError: TradingFieldError? get() = feeError(sellFeeMode, sellFeeText)
    val otherBuyError: TradingFieldError? get() = feeError(TradingFeeMode.FIXED, otherBuyText)
    val otherSellError: TradingFieldError? get() = feeError(TradingFeeMode.FIXED, otherSellText)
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

    data class BuyFeeModeChanged(val mode: TradingFeeMode) : TradingCalculatorIntent

    data class BuyFeeChanged(val text: String) : TradingCalculatorIntent

    data class SellFeeModeChanged(val mode: TradingFeeMode) : TradingCalculatorIntent

    data class SellFeeChanged(val text: String) : TradingCalculatorIntent

    data class OtherBuyChanged(val text: String) : TradingCalculatorIntent

    data class OtherSellChanged(val text: String) : TradingCalculatorIntent

    data class TickChanged(val text: String) : TradingCalculatorIntent

    data object ToggleFees : TradingCalculatorIntent

    /** Clears the trade and the target; the fee settings stay. */
    data object Reset : TradingCalculatorIntent
}

/**
 * The stock trading calculator. The trade lives only in this state and dies with the screen. Fee settings load on
 * open and save by themselves, debounced, once they are valid; nothing else is stored.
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
                    buyFeeMode = stored.buyFee.mode(),
                    buyFeeText = stored.buyFee.amount().toPlainString(),
                    sellFeeMode = stored.sellFee.mode(),
                    sellFeeText = stored.sellFee.amount().toPlainString(),
                    otherBuyText = stored.otherBuyFee.toPlainString(),
                    otherSellText = stored.otherSellFee.toPlainString(),
                    tickText = stored.tick.toPlainString(),
                )
            }
            loaded = true
        }
    }

    override fun onIntent(intent: TradingCalculatorIntent) {
        when (intent) {
            is TradingCalculatorIntent.QuantityChanged -> reduce { copy(quantityText = intent.text) }

            is TradingCalculatorIntent.BuyChanged -> reduce { copy(buyText = intent.text) }

            is TradingCalculatorIntent.SellChanged ->
                reduce { copy(sellText = intent.text, source = TradingSource.SELL) }

            is TradingCalculatorIntent.AmountChanged ->
                reduce { copy(amountText = intent.text, source = TradingSource.AMOUNT) }

            is TradingCalculatorIntent.PercentChanged ->
                reduce { copy(percentText = intent.text, source = TradingSource.PERCENT) }

            is TradingCalculatorIntent.FlipSign -> flip(intent.field)

            is TradingCalculatorIntent.BuyFeeModeChanged -> if (intent.mode != currentState.buyFeeMode) {
                changeFees { copy(buyFeeMode = intent.mode, buyFeeText = "0") }
            }

            is TradingCalculatorIntent.SellFeeModeChanged -> if (intent.mode != currentState.sellFeeMode) {
                changeFees { copy(sellFeeMode = intent.mode, sellFeeText = "0") }
            }

            is TradingCalculatorIntent.BuyFeeChanged -> changeFees { copy(buyFeeText = intent.text) }

            is TradingCalculatorIntent.SellFeeChanged -> changeFees { copy(sellFeeText = intent.text) }

            is TradingCalculatorIntent.OtherBuyChanged -> changeFees { copy(otherBuyText = intent.text) }

            is TradingCalculatorIntent.OtherSellChanged -> changeFees { copy(otherSellText = intent.text) }

            is TradingCalculatorIntent.TickChanged -> changeFees { copy(tickText = intent.text) }

            TradingCalculatorIntent.ToggleFees -> reduce { copy(feesOpen = !feesOpen) }

            TradingCalculatorIntent.Reset -> reduce {
                copy(
                    quantityText = "",
                    buyText = "",
                    sellText = "",
                    amountText = "",
                    percentText = "",
                    source = TradingSource.SELL,
                )
            }
        }
    }

    private fun flip(field: TradingSource) {
        val state = currentState
        val shown = if (field == TradingSource.AMOUNT) state.amountShown else state.percentShown
        val flipped = if (shown.startsWith("-")) shown.removePrefix("-") else "-$shown"
        reduce {
            if (field == TradingSource.AMOUNT) {
                copy(amountText = flipped, source = field)
            } else {
                copy(percentText = flipped, source = field)
            }
        }
    }

    private fun changeFees(change: TradingCalculatorUiState.() -> TradingCalculatorUiState) {
        reduce(change)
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

private fun TradingFee.mode() = if (this is TradingFee.Percent) TradingFeeMode.PERCENT else TradingFeeMode.FIXED

private fun TradingFee.amount(): Decimal = when (this) {
    is TradingFee.Fixed -> amount
    is TradingFee.Percent -> rate
}
