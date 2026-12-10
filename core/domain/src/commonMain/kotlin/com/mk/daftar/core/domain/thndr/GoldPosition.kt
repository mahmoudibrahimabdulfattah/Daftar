package com.mk.daftar.core.domain.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal

/** One Thndr gold trade. Prices are per gram, fees are whole percents of the trade value. */
sealed interface GoldTrade {
    val pricePerGram: Decimal
    val grams: Decimal
    val feePercent: Decimal

    data class Purchase(
        override val pricePerGram: Decimal,
        override val grams: Decimal,
        override val feePercent: Decimal,
    ) : GoldTrade

    data class Sale(
        override val pricePerGram: Decimal,
        override val grams: Decimal,
        override val feePercent: Decimal = ThndrGold.DEFAULT_SELL_FEE_PERCENT,
    ) : GoldTrade
}

/** Why a trade list or a sale preview was refused. */
sealed interface ThndrGoldLedgerError {
    /** The trade at [index] sells more grams than were held at that point. */
    data class Oversold(val index: Int) : ThndrGoldLedgerError
}

/** Realized result of one sale against the average cost, fees included. [profitPercent] is null for a zero cost. */
data class SaleResult(
    val proceeds: Decimal,
    val costOfSold: Decimal,
    val netProfit: Decimal,
    val profitPercent: Decimal?,
)

/** Holdings after a trade list. [averageCostPerGram] is also the position's break-even sell price. */
data class GoldPosition(
    val remainingGrams: Decimal,
    val remainingCost: Decimal,
    val averageCostPerGram: Decimal?,
    val realizedProfit: Decimal,
    val totalPurchasedGrams: Decimal,
    val saleResults: List<SaleResult>,
)

/** Paper value and profit of the remaining grams at a current price. */
data class Unrealized(val value: Decimal, val profit: Decimal, val profitPercent: Decimal?)

private fun GoldPosition.sellAgainst(sale: GoldTrade): SaleResult? {
    if (sale.grams > remainingGrams) return null
    val cost = if (sale.grams == remainingGrams) remainingCost else (remainingCost * sale.grams).divide(remainingGrams)
    val proceeds = ThndrGold.saleProceeds(sale.pricePerGram, sale.grams, sale.feePercent)
    val profit = proceeds - cost
    val percent = if (cost == Decimal.ZERO) null else (profit * Decimal.fromLong(100)).divide(cost)
    return SaleResult(proceeds, cost, profit, percent)
}

private fun average(grams: Decimal, cost: Decimal) = if (grams > Decimal.ZERO) cost.divide(grams) else null

fun ThndrGold.position(trades: List<GoldTrade>): Outcome<GoldPosition, ThndrGoldLedgerError> {
    var state = GoldPosition(Decimal.ZERO, Decimal.ZERO, null, Decimal.ZERO, Decimal.ZERO, emptyList())
    trades.forEachIndexed { index, trade ->
        state = when (trade) {
            is GoldTrade.Purchase -> {
                val grams = state.remainingGrams + trade.grams
                val cost =
                    state.remainingCost +
                        purchaseCostUnchecked(trade.pricePerGram, trade.grams, trade.feePercent).totalPaid
                state.copy(
                    remainingGrams = grams,
                    remainingCost = cost,
                    averageCostPerGram = average(grams, cost),
                    totalPurchasedGrams = state.totalPurchasedGrams + trade.grams,
                )
            }

            is GoldTrade.Sale -> {
                val result = state.sellAgainst(trade) ?: return Outcome.Failure(ThndrGoldLedgerError.Oversold(index))
                val grams = state.remainingGrams - trade.grams
                val cost = state.remainingCost - result.costOfSold
                state.copy(
                    remainingGrams = grams,
                    remainingCost = cost,
                    averageCostPerGram = average(grams, cost),
                    realizedProfit = state.realizedProfit + result.netProfit,
                    saleResults = state.saleResults + result,
                )
            }
        }
    }
    return Outcome.Success(state)
}

/** Previews selling [grams] from [position] with the same rules as [position]; the error index is 0. */
fun ThndrGold.previewSale(
    position: GoldPosition,
    pricePerGram: Decimal,
    grams: Decimal,
    feePercent: Decimal,
): Outcome<SaleResult, ThndrGoldLedgerError> = position.sellAgainst(GoldTrade.Sale(pricePerGram, grams, feePercent))
    ?.let { Outcome.Success(it) } ?: Outcome.Failure(ThndrGoldLedgerError.Oversold(0))

fun ThndrGold.unrealized(position: GoldPosition, currentPricePerGram: Decimal): Unrealized {
    val value = position.remainingGrams * currentPricePerGram
    val profit = value - position.remainingCost
    val percent = if (position.remainingCost ==
        Decimal.ZERO
    ) {
        null
    } else {
        (profit * Decimal.fromLong(100)).divide(position.remainingCost)
    }
    return Unrealized(value, profit, percent)
}
