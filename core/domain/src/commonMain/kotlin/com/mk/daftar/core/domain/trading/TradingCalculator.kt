package com.mk.daftar.core.domain.trading

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding

/** A commission: a fixed amount in EGP, or a whole percent (1.5 means 1.5%) of that side's gross value. */
sealed interface TradingFee {
    data class Fixed(val amount: Decimal) : TradingFee

    data class Percent(val rate: Decimal) : TradingFee
}

/** What the user is solving for. [ProfitPercent] is a whole percent of the total cost. Only a P/L target may be negative. */
sealed interface TradingTarget {
    data class SellPrice(val price: Decimal) : TradingTarget

    data class ProfitAmount(val amount: Decimal) : TradingTarget

    data class ProfitPercent(val percent: Decimal) : TradingTarget
}

/** The fees and tick the user keeps between sessions. */
data class TradingFeeSettings(
    val buyFee: TradingFee = TradingFee.Fixed(Decimal.ZERO),
    val sellFee: TradingFee = TradingFee.Fixed(Decimal.ZERO),
    val otherBuyFee: Decimal = Decimal.ZERO,
    val otherSellFee: Decimal = Decimal.ZERO,
    val tick: Decimal = TradingCalculator.DEFAULT_TICK,
)

data class TradingInput(
    val quantity: Decimal,
    val buyPrice: Decimal,
    val target: TradingTarget,
    val settings: TradingFeeSettings = TradingFeeSettings(),
)

/** Why an input was refused, one case per kind of mistake. */
sealed interface TradingInputError {
    data object QuantityNotPositiveInteger : TradingInputError

    data object PriceNotPositive : TradingInputError

    data object SellPriceNotPositive : TradingInputError

    data object FeeNegative : TradingInputError

    data object RateOutOfRange : TradingInputError

    data object TickNotPositive : TradingInputError

    data object TargetOutOfRange : TradingInputError
}

/**
 * Exact results. [sellPrice] is the price used: the entered one, or the required one rounded up to the tick, and every
 * achieved figure comes from it. [targetAmount] and [targetPercent] are the requested target (null for a sell price
 * target), unchanged by tick rounding. Break-even is rounded up to the tick as well.
 */
data class TradingResult(
    val buyValue: Decimal,
    val totalCost: Decimal,
    val sellPrice: Decimal,
    val sellValue: Decimal,
    val netSell: Decimal,
    val totalFees: Decimal,
    val netProfit: Decimal,
    val profitPercent: Decimal,
    val targetAmount: Decimal?,
    val targetPercent: Decimal?,
    val breakEvenPrice: Decimal,
    val breakEvenDifference: Decimal,
    val breakEvenDifferencePercent: Decimal,
)

/** Stock trade math: exact decimals, no rounding except the upward tick on required and break-even prices. */
object TradingCalculator {
    val DEFAULT_TICK = Decimal.parseCanonical("0.01")
    private val HUNDRED = Decimal.fromLong(100)
    private val CENT = Decimal.parseCanonical("0.01")

    /** The first problem with the fee settings, or null when they can be used and saved. */
    fun settingsError(settings: TradingFeeSettings): TradingInputError? = when {
        feeError(settings.buyFee) != null -> feeError(settings.buyFee)
        feeError(settings.sellFee) != null -> feeError(settings.sellFee)
        settings.otherBuyFee < Decimal.ZERO || settings.otherSellFee < Decimal.ZERO -> TradingInputError.FeeNegative
        settings.tick <= Decimal.ZERO -> TradingInputError.TickNotPositive
        else -> null
    }

    private fun feeError(fee: TradingFee): TradingInputError? = when (fee) {
        is TradingFee.Fixed -> if (fee.amount < Decimal.ZERO) TradingInputError.FeeNegative else null

        is TradingFee.Percent -> when {
            fee.rate < Decimal.ZERO -> TradingInputError.FeeNegative
            fee.rate >= HUNDRED -> TradingInputError.RateOutOfRange
            else -> null
        }
    }

    fun calculate(input: TradingInput): Outcome<TradingResult, TradingInputError> {
        val q = input.quantity
        val buy = input.buyPrice
        val settings = input.settings
        val target = input.target
        val error = when {
            q <= Decimal.ZERO || q.fractionDigits != 0 -> TradingInputError.QuantityNotPositiveInteger
            buy <= Decimal.ZERO -> TradingInputError.PriceNotPositive
            else -> settingsError(settings)
        }
        if (error != null) return Outcome.Failure(error)

        val buyValue = q * buy
        val buyCommission = when (val fee = settings.buyFee) {
            is TradingFee.Fixed -> fee.amount
            is TradingFee.Percent -> buyValue * fee.rate * CENT
        }
        val cost = buyValue + buyCommission + settings.otherBuyFee
        val sellRate = (settings.sellFee as? TradingFee.Percent)?.rate?.times(CENT) ?: Decimal.ZERO
        val fixedSellFees = ((settings.sellFee as? TradingFee.Fixed)?.amount ?: Decimal.ZERO) + settings.otherSellFee
        val keep = q * (Decimal.ONE - sellRate)

        // The smallest tick multiple that reaches [profit]; one division, then rounded up to a whole number of ticks.
        fun priceFor(profit: Decimal): Decimal =
            (cost + profit + fixedSellFees).divide(keep * settings.tick).roundToScale(0, DecimalRounding.UP) *
                settings.tick

        val targetAmount: Decimal? = when (target) {
            is TradingTarget.SellPrice -> null

            is TradingTarget.ProfitAmount -> target.amount

            // A percent at or below -100 is a target at or below -cost, refused just below.
            is TradingTarget.ProfitPercent -> cost * target.percent * CENT
        }
        if (targetAmount != null && targetAmount + cost <= Decimal.ZERO) {
            return Outcome.Failure(TradingInputError.TargetOutOfRange)
        }
        val sell = when (target) {
            is TradingTarget.SellPrice -> target.price
            else -> priceFor(targetAmount!!)
        }
        if (sell <= Decimal.ZERO) return Outcome.Failure(TradingInputError.SellPriceNotPositive)

        val sellValue = q * sell
        val sellCommission = sellValue * sellRate + (settings.sellFee as? TradingFee.Fixed)?.amount.orZero()
        val netSell = sellValue - sellCommission - settings.otherSellFee
        val profit = netSell - cost
        val breakEven = priceFor(Decimal.ZERO)
        return Outcome.Success(
            TradingResult(
                buyValue = buyValue,
                totalCost = cost,
                sellPrice = sell,
                sellValue = sellValue,
                netSell = netSell,
                totalFees = buyCommission + settings.otherBuyFee + sellCommission + settings.otherSellFee,
                netProfit = profit,
                profitPercent = (profit * HUNDRED).divide(cost),
                targetAmount = targetAmount,
                targetPercent = targetAmount?.let { (it * HUNDRED).divide(cost) },
                breakEvenPrice = breakEven,
                breakEvenDifference = breakEven - buy,
                breakEvenDifferencePercent = ((breakEven - buy) * HUNDRED).divide(buy),
            ),
        )
    }

    private fun Decimal?.orZero(): Decimal = this ?: Decimal.ZERO
}
