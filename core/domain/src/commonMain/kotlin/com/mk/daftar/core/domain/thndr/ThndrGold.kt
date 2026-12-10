package com.mk.daftar.core.domain.thndr

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal

/** Why a Thndr calculator or purchase input was refused, one case per field. */
sealed interface ThndrGoldInputError {
    data object PriceNotPositive : ThndrGoldInputError

    data object FeeOutOfRange : ThndrGoldInputError

    data object SpreadOutOfRange : ThndrGoldInputError

    data object GramsNotPositive : ThndrGoldInputError

    data object SellPriceNotPositive : ThndrGoldInputError
}

/** What a purchase costs. [effectiveCostPerGram] is the break-even sell price. All values are exact. */
data class PurchaseCost(
    val valueBeforeFee: Decimal,
    val fee: Decimal,
    val totalPaid: Decimal,
    val effectiveCostPerGram: Decimal,
)

/** Calculator inputs. Percents are whole percents (1.5 means 1.5%). */
data class CalculatorInput(
    val purchasePricePerGram: Decimal,
    val feePercent: Decimal,
    val grams: Decimal?,
    val currentSellPrice: Decimal?,
    val spreadPercent: Decimal,
)

/** Result of selling at the entered price. The spread is not applied to an entered sell price. */
data class SellOutcome(val profitPerGram: Decimal, val profitPercent: Decimal, val netProfit: Decimal?)

/** A target profit row: the sell price that reaches it and the displayed (ask) price that corresponds to it. */
data class TargetRow(
    val profitPercent: Int,
    val targetSellPrice: Decimal,
    val estimatedAskPrice: Decimal,
    val targetNetProfit: Decimal?,
)

/**
 * Exact calculator output. [requiredRisePercent] is the rise of the displayed (ask) price above the purchase price that
 * is needed to break even, so its base is the purchase price, not the break-even price.
 */
data class Calculation(
    val feePerGram: Decimal,
    val actualCostPerGram: Decimal,
    val breakEvenSellPrice: Decimal,
    val estimatedBreakEvenAskPrice: Decimal,
    val requiredRisePercent: Decimal,
    val sell: SellOutcome?,
    val targets: List<TargetRow>,
)

/** Thndr digital gold math: exact decimals, never rounded here; each division is the last step of its output. */
object ThndrGold {
    val DEFAULT_PURCHASE_FEE_PERCENT = Decimal.parseCanonical("1.5")
    val DEFAULT_SELL_FEE_PERCENT = Decimal.ZERO
    val DEFAULT_SPREAD_PERCENT = Decimal.parseCanonical("1.3233")
    val TARGET_PROFIT_PERCENTS = listOf(0, 1, 2, 3, 5, 10, 15, 20)

    private val HUNDRED = Decimal.fromLong(100)
    private val CENT = Decimal.parseCanonical("0.01")

    private fun feeValid(fee: Decimal) = fee >= Decimal.ZERO && fee < HUNDRED

    fun purchaseCost(
        pricePerGram: Decimal,
        grams: Decimal,
        feePercent: Decimal,
    ): Outcome<PurchaseCost, ThndrGoldInputError> = when {
        pricePerGram <= Decimal.ZERO -> Outcome.Failure(ThndrGoldInputError.PriceNotPositive)
        grams <= Decimal.ZERO -> Outcome.Failure(ThndrGoldInputError.GramsNotPositive)
        !feeValid(feePercent) -> Outcome.Failure(ThndrGoldInputError.FeeOutOfRange)
        else -> Outcome.Success(purchaseCostUnchecked(pricePerGram, grams, feePercent))
    }

    internal fun purchaseCostUnchecked(pricePerGram: Decimal, grams: Decimal, feePercent: Decimal): PurchaseCost {
        val value = pricePerGram * grams
        val fee = value * feePercent * CENT
        val total = value + fee
        return PurchaseCost(value, fee, total, total.divide(grams))
    }

    /** Value of a sale after its fee; the fee is exact (multiply by the percent, then by 0.01). */
    internal fun saleProceeds(pricePerGram: Decimal, grams: Decimal, feePercent: Decimal): Decimal {
        val value = pricePerGram * grams
        return value - value * feePercent * CENT
    }

    fun calculate(input: CalculatorInput): Outcome<Calculation, ThndrGoldInputError> {
        val price = input.purchasePricePerGram
        val spread = input.spreadPercent
        val grams = input.grams
        val sell = input.currentSellPrice
        val error = when {
            price <= Decimal.ZERO -> ThndrGoldInputError.PriceNotPositive
            !feeValid(input.feePercent) -> ThndrGoldInputError.FeeOutOfRange
            !feeValid(spread) -> ThndrGoldInputError.SpreadOutOfRange
            grams != null && grams <= Decimal.ZERO -> ThndrGoldInputError.GramsNotPositive
            sell != null && sell <= Decimal.ZERO -> ThndrGoldInputError.SellPriceNotPositive
            else -> null
        }
        if (error != null) return Outcome.Failure(error)

        val feePerGram = price * input.feePercent * CENT
        val cost = price + feePerGram
        val askFactor = HUNDRED - spread
        // (cost*100/askFactor - price) * 100 / price, folded into one divide.
        val rise = (cost * HUNDRED * HUNDRED - price * askFactor * HUNDRED).divide(price * askFactor)
        val sellOutcome = sell?.let {
            val perGram = it - cost
            SellOutcome(perGram, (perGram * HUNDRED).divide(cost), grams?.let { g -> perGram * g })
        }
        val targets = TARGET_PROFIT_PERCENTS.map { r ->
            val target = cost * Decimal.fromLong(100L + r) * CENT
            TargetRow(r, target, (target * HUNDRED).divide(askFactor), grams?.let { (target - cost) * it })
        }
        return Outcome.Success(
            Calculation(feePerGram, cost, cost, (cost * HUNDRED).divide(askFactor), rise, sellOutcome, targets),
        )
    }
}
