package com.mk.daftar.feature.gold.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.thndr.GoldPosition
import com.mk.daftar.core.domain.thndr.PurchaseCost
import com.mk.daftar.core.domain.thndr.SaleComparison
import com.mk.daftar.core.domain.thndr.SaleResult
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.domain.thndr.compareWithBuy
import com.mk.daftar.core.domain.thndr.eligibleCompareBuys
import com.mk.daftar.core.domain.thndr.previewSale
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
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

/**
 * The text the user typed and the chosen date. Nothing here is a number until it is parsed. [pickedBuyId] is the buy the
 * user chose to compare a sale with; null means none was chosen, so the latest eligible buy applies.
 */
data class ThndrTradeDraft(
    val priceText: String,
    val gramsText: String,
    val feeText: String,
    val date: LocalDate,
    val pickedBuyId: String? = null,
)

/** A draft in its normalized meaning, so dirtiness is a value comparison and a reformatted number is not a change. */
data class ThndrTradeValues(
    val price: String,
    val grams: String,
    val fee: String,
    val date: LocalDate,
    val pickedBuyId: String? = null,
)

internal fun ThndrTradeDraft.values(): ThndrTradeValues = ThndrTradeValues(
    price = canonicalThndrText(priceText) ?: priceText.trim(),
    grams = canonicalThndrText(gramsText) ?: gramsText.trim(),
    fee = canonicalThndrText(feeText) ?: feeText.trim(),
    date = date,
    pickedBuyId = pickedBuyId,
)

internal fun ThndrTradeValues.toDraft(): ThndrTradeDraft = ThndrTradeDraft(price, grams, fee, date, pickedBuyId)

internal fun ThndrGoldTrade.toDraft(): ThndrTradeDraft = ThndrTradeDraft(
    priceText = pricePerGram.toPlainString(),
    gramsText = grams.toPlainString(),
    feeText = feePercent.toPlainString(),
    date = tradedOn,
    pickedBuyId = compareBuyId?.value,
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
    /** Every buy in the ledger, for a sale's comparison. */
    val buys: List<ThndrGoldTrade> = emptyList(),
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

    /** The buys this sale may be compared with on its current date, newest first. */
    val eligibleBuys: List<ThndrGoldTrade>
        get() = if (kind == GoldTradeKind.SELL) eligibleCompareBuys(buys, draft.date) else emptyList()

    /** The picked buy while it is eligible, else (when nothing was picked) the latest eligible buy. */
    val compareBuy: ThndrGoldTrade?
        get() = draft.pickedBuyId.let { picked ->
            if (picked == null) eligibleBuys.firstOrNull() else eligibleBuys.firstOrNull { it.id.value == picked }
        }

    /** No buy is dated on or before the sale: nothing to choose, and the sale saves without one. */
    val compareEmpty: Boolean get() = kind == GoldTradeKind.SELL && eligibleBuys.isEmpty()

    /** A choice was made and is no longer eligible while others are: another must be chosen before saving. */
    val compareInvalid: Boolean
        get() = kind == GoldTradeKind.SELL && draft.pickedBuyId != null && !compareEmpty && compareBuy == null

    /** The sale against [compareBuy], exact; null until the sale previews. Never part of the average-cost result. */
    val comparison: SaleComparison?
        get() {
            val sale = sale ?: return null
            val grams = grams ?: return null
            return compareBuy?.let { SaleComparison.Result(it, compareWithBuy(sale.proceeds, grams, it)) }
                ?: SaleComparison.Unavailable
        }

    val canSave: Boolean
        get() = price != null && grams != null && feePercent != null && !oversold && !dateInvalid &&
            !compareInvalid && (kind == GoldTradeKind.BUY || others != null)

    val dirty: Boolean get() = draft.values() != baseline
}

sealed interface ThndrTradeIntent : UiIntent {
    data class PriceChanged(val text: String) : ThndrTradeIntent

    data class GramsChanged(val text: String) : ThndrTradeIntent

    data class FeeChanged(val text: String) : ThndrTradeIntent

    /** The day picked in the Cairo calendar. A future day is refused. */
    data class DateChosen(val date: LocalDate) : ThndrTradeIntent

    /** The buy a sale is compared with. Ignored unless it is eligible on the sale's date. */
    data class CompareBuyChosen(val id: ThndrGoldTradeId) : ThndrTradeIntent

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
