package com.mk.daftar.feature.gold.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.thndr.Calculation
import com.mk.daftar.core.domain.thndr.CalculatorInput
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.ui.mvi.MviViewModel
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import com.mk.daftar.feature.gold.GoldEffect

/**
 * The calculator's inputs as typed. Fee and spread start at Thndr's defaults. Optional fields (grams, sell price) that
 * are blank are absent; one that is not a positive number leaves every result at a dash rather than guessing.
 */
data class ThndrCalculatorUiState(
    val priceText: String = "",
    val feeText: String = ThndrGold.DEFAULT_PURCHASE_FEE_PERCENT.toPlainString(),
    val gramsText: String = "",
    val sellText: String = "",
    val spreadText: String = ThndrGold.DEFAULT_SPREAD_PERCENT.toPlainString(),
) : UiState {
    /** Null until every required input is a valid number; then the exact results. */
    val calculation: Calculation?
        get() {
            val price = parseThndrDecimal(priceText) ?: return null
            val fee = parseThndrDecimal(feeText) ?: return null
            val spread = parseThndrDecimal(spreadText) ?: return null
            val grams = optional(gramsText) ?: return null
            val sell = optional(sellText) ?: return null
            return (
                ThndrGold.calculate(
                    CalculatorInput(price, fee, grams.value, sell.value, spread),
                ) as? Outcome.Success
                )
                ?.data
        }

    /** The grams typed, when they are valid and positive. */
    val grams: Decimal? get() = optional(gramsText)?.value?.takeIf { it > Decimal.ZERO }

    val priceInvalid: Boolean get() = priceText.isNotBlank() &&
        !(parseThndrDecimal(priceText)?.let { it > Decimal.ZERO } ?: false)
    val feeInvalid: Boolean get() = feeText.isBlank() || parseThndrDecimal(feeText) == null
    val spreadInvalid: Boolean get() = spreadText.isBlank() || parseThndrDecimal(spreadText) == null
    val gramsInvalid: Boolean get() = gramsText.isNotBlank() && grams == null
    val sellInvalid: Boolean get() = sellText.isNotBlank() &&
        optional(sellText)?.value?.let { it > Decimal.ZERO } != true
}

/** A blank optional field is present-but-empty; a malformed one is absent from the outer null. */
private class Optional(val value: Decimal?)

private fun optional(text: String): Optional? =
    if (text.isBlank()) Optional(null) else parseThndrDecimal(text)?.let { Optional(it) }

sealed interface ThndrCalculatorIntent : UiIntent {
    data class PriceChanged(val text: String) : ThndrCalculatorIntent

    data class FeeChanged(val text: String) : ThndrCalculatorIntent

    data class GramsChanged(val text: String) : ThndrCalculatorIntent

    data class SellChanged(val text: String) : ThndrCalculatorIntent

    data class SpreadChanged(val text: String) : ThndrCalculatorIntent
}

/** The Thndr gold calculator. Nothing is stored and nothing leaves the screen; the state dies with it. */
class ThndrCalculatorViewModel :
    MviViewModel<ThndrCalculatorUiState, ThndrCalculatorIntent, GoldEffect>(ThndrCalculatorUiState()) {
    override fun onIntent(intent: ThndrCalculatorIntent) {
        when (intent) {
            is ThndrCalculatorIntent.PriceChanged -> reduce { copy(priceText = intent.text) }
            is ThndrCalculatorIntent.FeeChanged -> reduce { copy(feeText = intent.text) }
            is ThndrCalculatorIntent.GramsChanged -> reduce { copy(gramsText = intent.text) }
            is ThndrCalculatorIntent.SellChanged -> reduce { copy(sellText = intent.text) }
            is ThndrCalculatorIntent.SpreadChanged -> reduce { copy(spreadText = intent.text) }
        }
    }
}
