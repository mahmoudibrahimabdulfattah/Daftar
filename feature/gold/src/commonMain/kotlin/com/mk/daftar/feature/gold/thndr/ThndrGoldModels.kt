package com.mk.daftar.feature.gold.thndr

import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.thndr.SaleComparison
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.domain.thndr.saleComparison
import com.mk.daftar.core.domain.thndr.unrealized
import com.mk.daftar.core.domain.usecase.ThndrGoldOverview
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import com.mk.daftar.feature.gold.GoldPhase
import kotlinx.datetime.LocalDate

/**
 * The Thndr gold card on the Gold list. [value] is null when grams are held and no 24K price is usable: the
 * gold is then unvalued, exactly as physical gold is, and is left out of the gold total.
 */
data class ThndrGoldCard(
    val grams: Decimal,
    val buyCount: Int,
    val sellCount: Int,
    val value: Decimal?,
    val profit: Decimal?,
    val profitPercent: Decimal?,
) {
    val isEmpty: Boolean get() = buyCount + sellCount == 0
}

/** The overview's figures for the list card, and the gold list. */
internal fun ThndrGoldOverview.toCard(): ThndrGoldCard {
    val sells = trades.count { it.value.kind == GoldTradeKind.SELL }
    val grams = position.remainingGrams
    val quote = quote?.value
    val paper = when {
        grams == Decimal.ZERO -> null
        quote == null -> return ThndrGoldCard(grams, trades.size - sells, sells, null, null, null)
        else -> ThndrGold.unrealized(position, quote)
    }
    return ThndrGoldCard(
        grams = grams,
        buyCount = trades.size - sells,
        sellCount = sells,
        value = paper?.value ?: Decimal.ZERO,
        profit = paper?.profit,
        profitPercent = paper?.profitPercent,
    )
}

/**
 * One purchase or sale as the ledger shows it. [profit] is a sale's realized net profit at average cost, and
 * [comparison] the same sale against its chosen buy; both are null for a purchase.
 */
data class ThndrTradeRow(
    val id: ThndrGoldTradeId,
    val kind: GoldTradeKind,
    val tradedOn: LocalDate,
    val pricePerGram: Decimal,
    val grams: Decimal,
    /** A purchase's total paid, fee included. A sale's net proceeds. */
    val total: Decimal,
    val profit: Decimal?,
    val comparison: SaleComparison? = null,
)

/** The Thndr gold screen. Without a usable quote the value is null and the position still shows its cost. */
data class ThndrGoldUiState(
    val phase: GoldPhase = GoldPhase.Loading,
    val grams: Decimal = Decimal.ZERO,
    val value: Decimal? = null,
    val profit: Decimal? = null,
    val profitPercent: Decimal? = null,
    val quotePrice: Decimal? = null,
    val breakEven: Decimal? = null,
    val remainingCost: Decimal = Decimal.ZERO,
    val realizedProfit: Decimal = Decimal.ZERO,
    /** Newest first. */
    val trades: List<ThndrTradeRow> = emptyList(),
    val hidden: Boolean = false,
) : UiState

internal fun ThndrGoldOverview.toScreenState(hidden: Boolean): ThndrGoldUiState {
    val card = toCard()
    // Sale results follow ledger order, which is the reverse of the newest-first list.
    var saleIndex = position.saleResults.size
    val ledger = trades.map { it.value }
    val rows = ledger.map { trade ->
        val sell = trade.kind == GoldTradeKind.SELL
        val profit = if (sell) position.saleResults[--saleIndex].netProfit else null
        val comparison = if (sell) saleComparison(trade, ledger) else null
        ThndrTradeRow(
            trade.id,
            trade.kind,
            trade.tradedOn,
            trade.pricePerGram,
            trade.grams,
            trade.total,
            profit,
            comparison,
        )
    }
    return ThndrGoldUiState(
        phase = GoldPhase.Ready,
        grams = position.remainingGrams,
        value = card.value,
        profit = card.profit,
        profitPercent = card.profitPercent,
        quotePrice = quote?.value,
        breakEven = position.averageCostPerGram,
        remainingCost = position.remainingCost,
        realizedProfit = position.realizedProfit,
        trades = rows,
        hidden = hidden,
    )
}

sealed interface ThndrGoldIntent : UiIntent {
    data class RecordTrade(val sell: Boolean) : ThndrGoldIntent

    data class OpenTrade(val id: ThndrGoldTradeId) : ThndrGoldIntent

    data object OpenCalculator : ThndrGoldIntent

    data object ToggleHidden : ThndrGoldIntent
}
