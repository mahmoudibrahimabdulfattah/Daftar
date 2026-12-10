package com.mk.daftar.core.domain.trading

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class TradingCalculatorTest {
    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun fees(value: String, settlement: SettlementType = SettlementType.T2) =
        TradingCalculator.calculateThirdPartyFees(d(value), settlement)

    private fun run(
        quantity: String = "100",
        buy: String = "50",
        target: TradingTarget = TradingTarget.SellPrice(d("60")),
        settings: TradingFeeSettings = TradingFeeSettings(),
        buyOverride: String? = null,
        sellOverride: String? = null,
    ) = TradingCalculator.calculate(
        TradingInput(d(quantity), d(buy), target, settings, buyOverride?.let(::d), sellOverride?.let(::d)),
    )

    private fun ok(outcome: Outcome<TradingResult, TradingInputError>): TradingResult =
        assertIs<Outcome.Success<TradingResult>>(outcome).data

    private fun failure(outcome: Outcome<TradingResult, TradingInputError>): TradingInputError =
        assertIs<Outcome.Failure<TradingInputError>>(outcome).error

    @Test
    fun theOwnersExample() {
        val r = ok(run())
        assertEquals(d("5000"), r.buyValue)
        assertEquals(d("6000"), r.sellValue)
        assertEquals(d("4.75"), r.buyThirdParty)
        assertEquals(d("5.5"), r.sellThirdParty)
        assertEquals(d("10.25"), r.totalFees)
        assertEquals(d("5004.75"), r.totalCost)
        assertEquals(d("5994.5"), r.netSell)
        assertEquals(d("989.75"), r.netProfit)
        assertEquals(d("1000"), r.grossProfit)
        assertEquals(d("0"), r.totalBrokerage)
        assertEquals(d("10.25"), r.totalThirdParty)
        assertEquals(d("98975").divide(d("5004.75")), r.profitPercent)
        assertEquals(d("19.78"), r.profitPercent.roundToScale(2, DecimalRounding.HALF_UP))
    }

    @Test
    fun thndrsOwnExampleFiveThousandAtTPlusTwo() {
        val f = fees("5000")
        assertEquals(d("2.5"), f.stampDuty)
        assertEquals(d("1"), f.fra)
        assertEquals(d("0.5"), f.egx)
        assertEquals(d("0.5"), f.mcdr)
        assertEquals(d("0.25"), f.riskInsurance)
        assertEquals(d("4.75"), f.total)
    }

    @Test
    fun stampDutyFollowsTheSettlementType() {
        assertEquals(d("2.5"), fees("10000", SettlementType.T0).stampDuty)
        assertEquals(d("5"), fees("10000", SettlementType.T1).stampDuty)
        assertEquals(d("5"), fees("10000", SettlementType.T2).stampDuty)
    }

    @Test
    fun fraHasAMinimumOfOneAndACapOf250() {
        assertEquals(d("1"), fees("100").fra)
        assertEquals(d("1"), fees("20000").fra)
        assertEquals(d("1.5"), fees("30000").fra)
        assertEquals(d("250"), fees("5000000").fra)
        assertEquals(d("250"), fees("900000000").fra)
    }

    @Test
    fun egxMcdrAndRiskAreCappedAtFiveThousand() {
        val f = fees("900000000")
        assertEquals(d("5000"), f.egx)
        assertEquals(d("5000"), f.mcdr)
        assertEquals(d("5000"), f.riskInsurance)
        assertEquals(d("450000"), f.stampDuty)
        assertEquals(d("0.0001") * d("40000000"), fees("40000000").egx)
        assertEquals(d("2000"), fees("40000000").riskInsurance)
    }

    @Test
    fun aZeroOrderCostsNothing() {
        assertEquals(d("0"), fees("0").total)
        assertEquals(d("0"), fees("0").fra)
    }

    @Test
    fun anOverrideReplacesOnlyItsOwnSide() {
        val r = ok(run(buyOverride = "10"))
        assertEquals(d("10"), r.buyThirdParty)
        assertEquals(d("4.75"), r.buyFees.total)
        assertEquals(d("5.5"), r.sellThirdParty)
        assertEquals(d("5010"), r.totalCost)
        val sellSide = ok(run(sellOverride = "0"))
        assertEquals(d("0"), sellSide.sellThirdParty)
        assertEquals(d("5004.75"), sellSide.totalCost)
        assertEquals(d("6000"), sellSide.netSell)
    }

    @Test
    fun brokerageIsAddedOnTopOnEachSide() {
        val r = ok(run(settings = TradingFeeSettings(buyBrokerage = d("3"), sellBrokerage = d("4"))))
        assertEquals(d("5007.75"), r.totalCost)
        assertEquals(d("5990.5"), r.netSell)
        assertEquals(d("7"), r.totalBrokerage)
        assertEquals(d("17.25"), r.totalFees)
        assertEquals(d("982.75"), r.netProfit)
    }

    @Test
    fun profitLossAndGrossVersusNet() {
        val loss = ok(run(target = TradingTarget.SellPrice(d("49"))))
        assertEquals(d("-100"), loss.grossProfit)
        assertTrue(loss.netProfit < d("-100"))
        // 4900 sold: 0.49+0.49+1+0.245... FRA min 1, stamp 2.45 -> 4.675; net = 4895.325 - 5004.75
        assertEquals(d("-109.425"), loss.netProfit)
        val even = ok(run(target = TradingTarget.SellPrice(d("50"))))
        assertEquals(d("0"), even.grossProfit)
        assertEquals(d("-9.5"), even.netProfit)
    }

    private fun profitAt(price: Decimal, settings: TradingFeeSettings, sellOverride: String?, q: String, buy: String) =
        ok(run(q, buy, TradingTarget.SellPrice(price), settings, sellOverride = sellOverride)).netProfit

    /** [price] reaches [target] and one tick lower does not. */
    private fun assertSmallestTick(
        price: Decimal,
        target: Decimal,
        settings: TradingFeeSettings,
        sellOverride: String?,
        q: String,
        buy: String,
    ) {
        assertTrue(profitAt(price, settings, sellOverride, q, buy) >= target)
        val below = price - settings.tick
        if (below > Decimal.ZERO) assertTrue(profitAt(below, settings, sellOverride, q, buy) < target)
    }

    @Test
    fun theSolverFindsTheSmallestTickAcrossFeeBoundaries() {
        val tick = TradingFeeSettings(tick = d("0.05"))
        // Cases straddle FRA's minimum (value 20,000) and cap (value 5,000,000) on the sell side.
        for ((q, buy) in listOf("100" to "50", "1000" to "19", "3" to "7.3", "200000" to "24", "50000" to "100")) {
            for (settings in listOf(TradingFeeSettings(), tick, TradingFeeSettings(sellBrokerage = d("7")))) {
                for (percent in listOf("0", "2", "-2", "15")) {
                    val r = ok(run(q, buy, TradingTarget.ProfitPercent(d(percent)), settings))
                    assertSmallestTick(r.sellPrice, r.targetAmount!!, settings, null, q, buy)
                }
                val amount = ok(run(q, buy, TradingTarget.ProfitAmount(d("500")), settings))
                assertSmallestTick(amount.sellPrice, d("500"), settings, null, q, buy)
            }
        }
    }

    @Test
    fun theSolverHoldsWithASellOverride() {
        val settings = TradingFeeSettings(tick = d("0.01"))
        val r = ok(run("100", "50", TradingTarget.ProfitAmount(d("200")), settings, sellOverride = "12.5"))
        assertSmallestTick(r.sellPrice, d("200"), settings, "12.5", "100", "50")
        // 5004.75 + 200 + 12.5 = 5217.25 over 100 shares
        assertEquals(d("52.18"), r.sellPrice)
        assertEquals(d("12.5"), r.sellThirdParty)
    }

    @Test
    fun breakEvenIsTheSmallestTickThatCoversTheFees() {
        val r = ok(run())
        assertSmallestTick(r.breakEvenPrice, Decimal.ZERO, TradingFeeSettings(), null, "100", "50")
        assertEquals(r.breakEvenPrice - d("50"), r.breakEvenDifference)
    }

    @Test
    fun aPercentTargetReportsTheRequestedTargetAndTheAchievedResult() {
        val r = ok(run(target = TradingTarget.ProfitPercent(d("2"))))
        assertEquals(d("100.095"), r.targetAmount)
        assertEquals(d("2"), r.targetPercent)
        assertTrue(r.netProfit >= d("100.095"))
    }

    @Test
    fun tickRoundsUpAndAnEnteredPriceIsNeverRounded() {
        val coarse = TradingFeeSettings(tick = d("0.5"))
        val r = ok(run(quantity = "1", buy = "10", settings = coarse, target = TradingTarget.ProfitAmount(d("0.01"))))
        assertEquals(d("12.5"), r.sellPrice) // 12 falls short by the fixed FRA minimum
        assertEquals(d("138.123"), ok(run(settings = coarse, target = TradingTarget.SellPrice(d("138.123")))).sellPrice)
    }

    @Test
    fun invalidInputsAreRefusedNotThrown() {
        assertEquals(TradingInputError.QuantityNotPositiveInteger, failure(run(quantity = "0")))
        assertEquals(TradingInputError.QuantityNotPositiveInteger, failure(run(quantity = "-3")))
        assertEquals(TradingInputError.QuantityNotPositiveInteger, failure(run(quantity = "1.5")))
        assertEquals(TradingInputError.PriceNotPositive, failure(run(buy = "0")))
        assertEquals(TradingInputError.PriceNotPositive, failure(run(target = TradingTarget.SellPrice(d("0")))))
        assertEquals(TradingInputError.PriceNotPositive, failure(run(target = TradingTarget.SellPrice(d("-1")))))
        assertEquals(TradingInputError.FeeNegative, failure(run(settings = TradingFeeSettings(buyBrokerage = d("-1")))))
        assertEquals(
            TradingInputError.FeeNegative,
            failure(run(settings = TradingFeeSettings(sellBrokerage = d("-1")))),
        )
        assertEquals(TradingInputError.FeeNegative, failure(run(buyOverride = "-1")))
        assertEquals(TradingInputError.FeeNegative, failure(run(sellOverride = "-0.01")))
        assertEquals(TradingInputError.TickNotPositive, failure(run(settings = TradingFeeSettings(tick = d("0")))))
    }

    @Test
    fun targetLimitsAreRefused() {
        val cost = ok(run()).totalCost
        assertEquals(TradingInputError.TargetOutOfRange, failure(run(target = TradingTarget.ProfitPercent(d("-100")))))
        assertEquals(TradingInputError.TargetOutOfRange, failure(run(target = TradingTarget.ProfitPercent(d("-250")))))
        assertEquals(
            TradingInputError.TargetOutOfRange,
            failure(run(target = TradingTarget.ProfitAmount(Decimal.ZERO - cost))),
        )
        ok(run(target = TradingTarget.ProfitAmount(d("-5000"))))
    }

    @Test
    fun aHugeLossOnAnEnteredPriceIsStillCalculated() {
        assertTrue(ok(run(target = TradingTarget.SellPrice(d("0.01")))).profitPercent < d("-99"))
    }

    @Test
    fun settingsErrorSeesTheSameMistakes() {
        assertEquals(null, TradingCalculator.settingsError(TradingFeeSettings()))
        assertEquals(
            TradingInputError.FeeNegative,
            TradingCalculator.settingsError(TradingFeeSettings(buyBrokerage = d("-1"))),
        )
        assertEquals(
            TradingInputError.TickNotPositive,
            TradingCalculator.settingsError(TradingFeeSettings(tick = d("-1"))),
        )
    }
}
