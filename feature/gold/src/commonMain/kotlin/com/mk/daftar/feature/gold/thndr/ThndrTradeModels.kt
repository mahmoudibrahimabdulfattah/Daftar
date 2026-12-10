package com.mk.daftar.feature.gold.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.thndr.GoldPosition
import com.mk.daftar.core.domain.thndr.PurchaseCost
import com.mk.daftar.core.domain.thndr.SaleResult
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.domain.thndr.previewSale
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import com.mk.daftar.feature.gold.GoldBusy
import com.mk.daftar.feature.gold.GoldFailure
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.editor.GoldConfirmation
import kotlinx.datetime.LocalDate

/** What the trade editor opens for: a new purchase or sale, or one recorded trade by its ID. */
sealed interface ThndrTradeTarget {
    data class New(val sell: Boolean) : ThndrTradeTarget

    data class Existing(val tradeId: String) : ThndrTradeTarget
}

/** The text the user typed and the chosen date. Nothing here is a number until it is parsed. */
data class ThndrTradeDraft(val priceText: String, val gramsText: String, val feeText: String, val date: LocalDate)

/** A draft in its normalized meaning, so dirtiness is a value comparison and a reformatted number is not a change. */
data class ThndrTradeValues(val price: String, val grams: String, val fee: String, val date: LocalDate)

internal fun ThndrTradeDraft.values(): ThndrTradeValues = ThndrTradeValues(
    price = canonicalThndrText(priceText) ?: priceText.trim(),
    grams = canonicalThndrText(gramsText) ?: gramsText.trim(),
    fee = canonicalThndrText(feeText) ?: feeText.trim(),
    date = date,
)

internal fun ThndrTradeValues.toDraft(): ThndrTradeDraft = ThndrTradeDraft(price, grams, fee, date)

internal fun ThndrGoldTrade.toDraft(): ThndrTradeDraft = ThndrTradeDraft(
    priceText = pricePerGram.toPlainString(),
    gramsText = grams.toPlainString(),
    feeText = feePercent.toPlainString(),
    date = tradedOn,
)

internal fun defaultFeeText(kind: GoldTradeKind): String =
    (if (kind == GoldTradeKind.BUY) ThndrGoldTrade.DEFAULT_BUY_FEE_PERCENT else ThndrGoldTrade.DEFAULT_SELL_FEE_PERCENT)
        .toPlainString()

/**
 * The trade editor's state. [others] is the position of every other trade in the ledger, so a sale previews against what
 * would be held without the trade being edited. Every result below follows the draft on each keystroke.
 */
data class ThndrTradeUiState(
    val phase: GoldPhase = GoldPhase.Loading,
    val kind: GoldTradeKind = GoldTradeKind.BUY,
    val isNew: Boolean = true,
    val draft: ThndrTradeDraft,
    val baseline: ThndrTradeValues,
    val others: GoldPosition? = null,
    val dateInvalid: Boolean = false,
    val conflict: Boolean = false,
    val busy: GoldBusy? = null,
    val failure: GoldFailure? = null,
    val confirmation: GoldConfirmation? = null,
    val concealed: Boolean = false,
    val completed: Boolean = false,
) : UiState {
    val price: Decimal? get() = parseThndrDecimal(draft.priceText)?.takeIf { ThndrGoldTrade.isValidPricePerGram(it) }
    val grams: Decimal? get() = parseThndrDecimal(draft.gramsText)?.takeIf { ThndrGoldTrade.isValidGrams(it) }
    val feePercent: Decimal? get() = parseThndrDecimal(draft.feeText)?.takeIf { ThndrGoldTrade.isValidFeePercent(it) }

    /** A field shows an error once it holds something that is not allowed; an empty field is only unfinished. */
    val priceInvalid: Boolean get() = draft.priceText.isNotBlank() && price == null
    val gramsInvalid: Boolean get() = draft.gramsText.isNotBlank() && grams == null
    val feeInvalid: Boolean get() = draft.feeText.isBlank() || feePercent == null

    val heldGrams: Decimal? get() = others?.remainingGrams

    /** A sale of more grams than the rest of the ledger holds. */
    val oversold: Boolean
        get() = kind == GoldTradeKind.SELL && grams != null && heldGrams != null && grams!! > heldGrams!!

    val purchase: PurchaseCost?
        get() {
            if (kind != GoldTradeKind.BUY) return null
            val price = price ?: return null
            val grams = grams ?: return null
            val fee = feePercent ?: return null
            return (ThndrGold.purchaseCost(price, grams, fee) as? Outcome.Success)?.data
        }

    val sale: SaleResult?
        get() {
            if (kind != GoldTradeKind.SELL) return null
            val position = others ?: return null
            val price = price ?: return null
            val grams = grams ?: return null
            val fee = feePercent ?: return null
            return (ThndrGold.previewSale(position, price, grams, fee) as? Outcome.Success)?.data
        }

    val canSave: Boolean
        get() = price != null && grams != null && feePercent != null && !oversold && !dateInvalid &&
            (kind == GoldTradeKind.BUY || others != null)

    val dirty: Boolean get() = draft.values() != baseline
}

sealed interface ThndrTradeIntent : UiIntent {
    data class PriceChanged(val text: String) : ThndrTradeIntent

    data class GramsChanged(val text: String) : ThndrTradeIntent

    data class FeeChanged(val text: String) : ThndrTradeIntent

    /** The day picked in the Cairo calendar. A future day is refused. */
    data class DateChosen(val date: LocalDate) : ThndrTradeIntent

    data object Save : ThndrTradeIntent

    data object DismissFailure : ThndrTradeIntent

    data object RequestDelete : ThndrTradeIntent

    data object ConfirmDelete : ThndrTradeIntent

    data object RequestReload : ThndrTradeIntent

    data object ConfirmReload : ThndrTradeIntent

    data object ConfirmDiscard : ThndrTradeIntent

    data object DismissConfirmation : ThndrTradeIntent

    data object RevealForm : ThndrTradeIntent
}
