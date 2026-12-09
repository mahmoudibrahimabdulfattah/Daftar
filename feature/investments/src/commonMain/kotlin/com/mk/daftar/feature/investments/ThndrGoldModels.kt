package com.mk.daftar.feature.investments

import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.domain.thndr.unrealized
import com.mk.daftar.core.domain.usecase.ThndrGoldOverview
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTradeId
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import kotlinx.datetime.LocalDate

/**
 * The Thndr gold card on the Investments list. [value] is null when grams are held and no 24K price is usable: the
 * gold is then unvalued, exactly as physical gold is, and is left out of the list total.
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

/** The overview's figures for the list card, and the list total's gold part. */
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
 * The list state with the gold added. The gold's read decides the phase only when it cannot be shown; the accounts keep
 * their own phase otherwise, so an empty account list still shows the Gold group.
 */
internal fun InvestmentListUiState.withGold(read: VaultRead<ThndrGoldOverview>): InvestmentListUiState {
    if (phase == InvestmentPhase.Locked || phase is InvestmentPhase.Failed) return this
    return when (read) {
        VaultRead.Loading -> copy(phase = InvestmentPhase.Loading)

        VaultRead.Locked -> copy(phase = InvestmentPhase.Locked, rows = emptyList(), total = Decimal.ZERO)

        is VaultRead.Failed -> copy(phase = InvestmentPhase.Failed(read.error))

        is VaultRead.Ready -> {
            if (phase == InvestmentPhase.Loading) return this
            val card = read.value.toCard()
            copy(gold = card, total = total + (card.value ?: Decimal.ZERO))
        }
    }
}

/** One purchase or sale as the ledger shows it. [profit] is a sale's realized net profit. */
data class ThndrTradeRow(
    val id: ThndrGoldTradeId,
    val kind: GoldTradeKind,
    val tradedOn: LocalDate,
    val pricePerGram: Decimal,
    val grams: Decimal,
    /** A purchase's total paid, fee included. A sale's net proceeds. */
    val total: Decimal,
    val profit: Decimal?,
)

/** The Thndr gold screen. Without a usable quote the value is null and the position still shows its cost. */
data class ThndrGoldUiState(
    val phase: InvestmentPhase = InvestmentPhase.Loading,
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
    val rows = trades.map { stored ->
        val trade = stored.value
        val profit = if (trade.kind == GoldTradeKind.SELL) position.saleResults[--saleIndex].netProfit else null
        ThndrTradeRow(trade.id, trade.kind, trade.tradedOn, trade.pricePerGram, trade.grams, trade.total, profit)
    }
    return ThndrGoldUiState(
        phase = InvestmentPhase.Ready,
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
