package com.mk.daftar.core.domain.thndr

import com.mk.daftar.core.domain.repository.ThndrGoldLedgerOrder
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import kotlinx.datetime.LocalDate

/**
 * A sale compared with one chosen buy. It is informational only: the average-cost realized profit, the totals and the
 * remaining cost never read it.
 */
sealed interface SaleComparison {
    /** [amount] is the sale's net proceeds minus the sold grams at [buy]'s fee-inclusive cost per gram. */
    data class Result(val buy: ThndrGoldTrade, val amount: Decimal) : SaleComparison

    /** The chosen buy was deleted or is dated after the sale, or there is no buy to compare with. */
    data object Unavailable : SaleComparison
}

/** What a buy cost per gram with its fee: the sell price that breaks even on it. */
fun ThndrGoldTrade.effectiveCostPerGram(): Decimal = total.divide(grams)

/** The buys a sale dated [saleDate] may be compared with: dated on or before it, newest first. */
fun eligibleCompareBuys(trades: List<ThndrGoldTrade>, saleDate: LocalDate): List<ThndrGoldTrade> = trades
    .filter { it.kind == GoldTradeKind.BUY && it.tradedOn <= saleDate }
    .sortedWith(ThndrGoldLedgerOrder.reversed())

/** The buy a sale compares with when none was chosen: the latest eligible one. */
fun defaultCompareBuy(trades: List<ThndrGoldTrade>, saleDate: LocalDate): ThndrGoldTrade? =
    eligibleCompareBuys(trades, saleDate).firstOrNull()

/** [netProceeds] minus [soldGrams] at [buy]'s fee-inclusive cost per gram. Exact; the division is folded and last. */
fun compareWithBuy(netProceeds: Decimal, soldGrams: Decimal, buy: ThndrGoldTrade): Decimal =
    netProceeds - (soldGrams * buy.total).divide(buy.grams)

/**
 * The comparison of [sale] against [trades]. A null [ThndrGoldTrade.compareBuyId] is a sale saved before the feature
 * and uses the default buy; a stored ID is never replaced, so a deleted or later buy gives [SaleComparison.Unavailable].
 */
fun saleComparison(sale: ThndrGoldTrade, trades: List<ThndrGoldTrade>): SaleComparison {
    val eligible = eligibleCompareBuys(trades, sale.tradedOn)
    val buy = if (sale.compareBuyId ==
        null
    ) {
        eligible.firstOrNull()
    } else {
        eligible.firstOrNull { it.id == sale.compareBuyId }
    }
    return buy?.let { SaleComparison.Result(it, compareWithBuy(sale.total, sale.grams, it)) }
        ?: SaleComparison.Unavailable
}
