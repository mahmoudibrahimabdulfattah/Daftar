package com.mk.daftar.core.domain.trading

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal

/** When the shares are sold relative to the purchase; it sets the stamp-duty rate. */
enum class SettlementType { T0, T1, T2 }

/** One recipient's fee: [rate] (a fraction, 0.0001 is 0.01%) of the order value, clamped to [min]..[max] (no cap if null). */
data class FeeRule(val rate: Decimal, val min: Decimal, val max: Decimal?)

/** Every third-party fee rule in one place: four recipients plus the stamp-duty rate per settlement type. */
data class TradingFeeConfig(
    val egx: FeeRule,
    val mcdr: FeeRule,
    val fra: FeeRule,
    val riskInsurance: FeeRule,
    val stampDutyRates: Map<SettlementType, Decimal>,
) {
    companion object {
        private fun d(text: String) = Decimal.parseCanonical(text)

        /** Thndr's published EGX order fees. */
        val THNDR_EGX = TradingFeeConfig(
            egx = FeeRule(d("0.0001"), d("0"), d("5000")),
            mcdr = FeeRule(d("0.0001"), d("0"), d("5000")),
            fra = FeeRule(d("0.00005"), d("1"), d("250")),
            riskInsurance = FeeRule(d("0.00005"), d("0"), d("5000")),
            stampDutyRates = mapOf(
                SettlementType.T0 to d("0.00025"),
                SettlementType.T1 to d("0.0005"),
                SettlementType.T2 to d("0.0005"),
            ),
        )
    }
}

/** The automatic third-party fee of one order, per recipient, and their [total]. */
data class ThirdPartyFees(
    val egx: Decimal,
    val mcdr: Decimal,
    val fra: Decimal,
    val riskInsurance: Decimal,
    val stampDuty: Decimal,
) {
    val total: Decimal get() = egx + mcdr + fra + riskInsurance + stampDuty
}

/** What the user is solving for. [ProfitPercent] is a whole percent of the total cost. Only a P/L target may be negative. */
sealed interface TradingTarget {
    data class SellPrice(val price: Decimal) : TradingTarget

    data class ProfitAmount(val amount: Decimal) : TradingTarget

    data class ProfitPercent(val percent: Decimal) : TradingTarget
}

/** What the user keeps between sessions: the brokerage per side (fixed EGP), the settlement type and the tick. */
data class TradingFeeSettings(
    val buyBrokerage: Decimal = Decimal.ZERO,
    val sellBrokerage: Decimal = Decimal.ZERO,
    val settlement: SettlementType = SettlementType.T2,
    val tick: Decimal = TradingCalculator.DEFAULT_TICK,
)

/** A non-null override replaces that side's automatic third-party fee with a fixed EGP amount. */
data class TradingInput(
    val quantity: Decimal,
    val buyPrice: Decimal,
    val target: TradingTarget,
    val settings: TradingFeeSettings = TradingFeeSettings(),
    val buyThirdPartyOverride: Decimal? = null,
    val sellThirdPartyOverride: Decimal? = null,
    val config: TradingFeeConfig = TradingFeeConfig.THNDR_EGX,
)

/** Why an input was refused, one case per kind of mistake. */
sealed interface TradingInputError {
    data object QuantityNotPositiveInteger : TradingInputError

    data object PriceNotPositive : TradingInputError

    data object FeeNegative : TradingInputError

    data object TickNotPositive : TradingInputError

    data object TargetOutOfRange : TradingInputError
}

/**
 * Exact results. [sellPrice] is the price used: the entered one, or the required one rounded up to the tick, and every
 * achieved figure comes from it. [targetAmount] and [targetPercent] are the requested target (null for a sell price
 * target), unchanged by tick rounding. Break-even is rounded up to the tick as well. [buyFees] and [sellFees] are the
 * automatic third-party estimates; [buyThirdParty] and [sellThirdParty] are the amounts used (an override, if any).
 */
data class TradingResult(
    val buyValue: Decimal,
    val totalCost: Decimal,
    val sellPrice: Decimal,
    val sellValue: Decimal,
    val netSell: Decimal,
    val buyFees: ThirdPartyFees,
    val sellFees: ThirdPartyFees,
    val buyThirdParty: Decimal,
    val sellThirdParty: Decimal,
    val totalBrokerage: Decimal,
    val totalThirdParty: Decimal,
    val totalFees: Decimal,
    val grossProfit: Decimal,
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

    /** The first problem with the settings, or null when they can be used and saved. */
    fun settingsError(settings: TradingFeeSettings): TradingInputError? = when {
        settings.buyBrokerage < Decimal.ZERO || settings.sellBrokerage < Decimal.ZERO -> TradingInputError.FeeNegative
        settings.tick <= Decimal.ZERO -> TradingInputError.TickNotPositive
        else -> null
    }

    private fun FeeRule.on(value: Decimal): Decimal {
        val atLeast = (value * rate).let { if (it < min) min else it }
        return if (max != null && atLeast > max) max else atLeast
    }

    /** Each recipient's fee on one order of [orderValue]; an empty order costs nothing, otherwise FRA's minimum applies. */
    fun calculateThirdPartyFees(
        orderValue: Decimal,
        settlement: SettlementType,
        config: TradingFeeConfig = TradingFeeConfig.THNDR_EGX,
    ): ThirdPartyFees = if (orderValue <= Decimal.ZERO) {
        ThirdPartyFees(Decimal.ZERO, Decimal.ZERO, Decimal.ZERO, Decimal.ZERO, Decimal.ZERO)
    } else {
        ThirdPartyFees(
            egx = config.egx.on(orderValue),
            mcdr = config.mcdr.on(orderValue),
            fra = config.fra.on(orderValue),
            riskInsurance = config.riskInsurance.on(orderValue),
            stampDuty = orderValue * config.stampDutyRates.getValue(settlement),
        )
    }

    fun calculate(input: TradingInput): Outcome<TradingResult, TradingInputError> {
        val q = input.quantity
        val buy = input.buyPrice
        val settings = input.settings
        val target = input.target
        val error = when {
            q <= Decimal.ZERO || q.fractionDigits != 0 -> TradingInputError.QuantityNotPositiveInteger

            buy <= Decimal.ZERO -> TradingInputError.PriceNotPositive

            input.buyThirdPartyOverride.isNegative() || input.sellThirdPartyOverride.isNegative() ->
                TradingInputError.FeeNegative

            else -> settingsError(settings)
        }
        if (error != null) return Outcome.Failure(error)

        fun feesOn(value: Decimal) = calculateThirdPartyFees(value, settings.settlement, input.config)
        val buyValue = q * buy
        val buyFees = feesOn(buyValue)
        val buyThirdParty = input.buyThirdPartyOverride ?: buyFees.total
        val cost = buyValue + settings.buyBrokerage + buyThirdParty

        fun sellThirdParty(value: Decimal) = input.sellThirdPartyOverride ?: feesOn(value).total
        fun netProfitAt(price: Decimal): Decimal {
            val value = q * price
            return value - settings.sellBrokerage - sellThirdParty(value) - cost
        }

        /*
         * The smallest tick multiple whose net profit reaches [profit]. Net proceeds rise with the price (the fee rates
         * sum to well under 1, or the fee is a fixed override), so it doubles n to a bound, then bisects on the integer n.
         */
        fun priceFor(profit: Decimal): Decimal? {
            fun reaches(n: Long) = netProfitAt(Decimal.fromLong(n) * settings.tick) >= profit
            var high = 1L
            while (!reaches(high)) {
                if (high > Long.MAX_VALUE / 2) return null
                high *= 2
            }
            var low = 1L
            while (low < high) {
                val mid = low + (high - low) / 2
                if (reaches(mid)) high = mid else low = mid + 1
            }
            return Decimal.fromLong(low) * settings.tick
        }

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
        if (sell == null) return Outcome.Failure(TradingInputError.TargetOutOfRange)
        if (sell <= Decimal.ZERO) return Outcome.Failure(TradingInputError.PriceNotPositive)
        val breakEven = priceFor(Decimal.ZERO) ?: return Outcome.Failure(TradingInputError.TargetOutOfRange)

        val sellValue = q * sell
        val sellFees = feesOn(sellValue)
        val sellThirdParty = input.sellThirdPartyOverride ?: sellFees.total
        val netSell = sellValue - settings.sellBrokerage - sellThirdParty
        val profit = netSell - cost
        val brokerage = settings.buyBrokerage + settings.sellBrokerage
        val thirdParty = buyThirdParty + sellThirdParty
        return Outcome.Success(
            TradingResult(
                buyValue = buyValue,
                totalCost = cost,
                sellPrice = sell,
                sellValue = sellValue,
                netSell = netSell,
                buyFees = buyFees,
                sellFees = sellFees,
                buyThirdParty = buyThirdParty,
                sellThirdParty = sellThirdParty,
                totalBrokerage = brokerage,
                totalThirdParty = thirdParty,
                totalFees = brokerage + thirdParty,
                grossProfit = sellValue - buyValue,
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

    private fun Decimal?.isNegative(): Boolean = this != null && this < Decimal.ZERO
}
