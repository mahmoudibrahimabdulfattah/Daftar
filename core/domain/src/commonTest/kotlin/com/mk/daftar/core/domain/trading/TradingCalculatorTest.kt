package com.mk.daftar.core.domain.trading

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TradingCalculatorTest {
    private fun d(text: String) = Decimal.parseCanonical(text)

    private fun fixed(text: String) = TradingFee.Fixed(d(text))

    private fun percent(text: String) = TradingFee.Percent(d(text))

    private fun run(
        quantity: String = "70",
        buy: String = "138.10",
        target: TradingTarget = TradingTarget.SellPrice(d("138.80")),
        settings: TradingFeeSettings = TradingFeeSettings(buyFee = fixed("2"), sellFee = fixed("3")),
    ) = TradingCalculator.calculate(TradingInput(d(quantity), d(buy), target, settings))

    private fun ok(outcome: Outcome<TradingResult, TradingInputError>): TradingResult =
        assertIs<Outcome.Success<TradingResult>>(outcome).data

    private fun failure(outcome: Outcome<TradingResult, TradingInputError>): TradingInputError =
        assertIs<Outcome.Failure<TradingInputError>>(outcome).error

    @Test
    fun scenarioOneFromTheSellPrice() {
        val r = ok(run())
        assertEquals(d("9667"), r.buyValue)
        assertEquals(d("9669"), r.totalCost)
        assertEquals(d("9716"), r.sellValue)
        assertEquals(d("9713"), r.netSell)
        assertEquals(d("5"), r.totalFees)
        assertEquals(d("44"), r.netProfit)
        assertEquals(Decimal.fromLong(4400).divide(Decimal.fromLong(9669)), r.profitPercent)
        assertEquals(d("138.80"), r.sellPrice)
        assertEquals(null, r.targetAmount)
    }

    @Test
    fun breakEvenIsRoundedUpToTheTick() {
        val r = ok(run())
        // (9669 + 3) / 70 = 138.1714...
        assertEquals(d("138.18"), r.breakEvenPrice)
        assertEquals(d("0.08"), r.breakEvenDifference)
        assertEquals(Decimal.fromLong(8).divide(d("138.10")), r.breakEvenDifferencePercent)
    }

    @Test
    fun aLossIsNegative() {
        val r = ok(run(target = TradingTarget.SellPrice(d("137"))))
        assertEquals(d("9590"), r.sellValue)
        assertEquals(d("-82"), r.netProfit)
        assertEquals(Decimal.fromLong(-8200).divide(d("9669")), r.profitPercent)
    }

    @Test
    fun noFeesAndAnExactMultipleStay() {
        val r = ok(run(settings = TradingFeeSettings(), target = TradingTarget.ProfitAmount(d("70"))))
        assertEquals(d("139.1"), r.sellPrice)
        assertEquals(d("70"), r.netProfit)
        assertEquals(d("0"), r.totalFees)
        assertEquals(d("138.1"), r.breakEvenPrice)
        assertEquals(d("0"), r.breakEvenDifference)
    }

    @Test
    fun percentFeesAreTakenOnEachSidesValue() {
        val settings = TradingFeeSettings(buyFee = percent("0.5"), sellFee = percent("1"), otherBuyFee = d("1"))
        val r = ok(run(quantity = "100", buy = "10", target = TradingTarget.SellPrice(d("12")), settings = settings))
        assertEquals(d("1000"), r.buyValue)
        assertEquals(d("1006"), r.totalCost) // 1000 + 5 + 1
        assertEquals(d("1200"), r.sellValue)
        assertEquals(d("1188"), r.netSell)
        assertEquals(d("18"), r.totalFees) // 5 + 1 + 12
        assertEquals(d("182"), r.netProfit)
        // 1006 / (100 * 0.99) = 10.1616... rounds up to 10.17
        assertEquals(d("10.17"), r.breakEvenPrice)
    }

    @Test
    fun fixedSellFeesJoinTheRequiredPrice() {
        val settings = TradingFeeSettings(sellFee = fixed("3"), otherSellFee = d("2"))
        val r = ok(run(quantity = "10", buy = "50", target = TradingTarget.ProfitAmount(d("95")), settings = settings))
        assertEquals(d("60"), r.sellPrice) // (500 + 95 + 5) / 10
        assertEquals(d("95"), r.netProfit)
        assertEquals(d("95"), r.targetAmount)
        assertEquals(d("5"), r.totalFees)
    }

    @Test
    fun aPercentTargetFindsThePriceAndReportsTheRequestedTarget() {
        val r = ok(run(target = TradingTarget.ProfitPercent(d("2"))))
        // target = 9669 * 0.02 = 193.38; (9669 + 193.38 + 3) / 70 = 140.934...
        assertEquals(d("193.38"), r.targetAmount)
        assertEquals(d("2"), r.targetPercent)
        assertEquals(d("140.94"), r.sellPrice)
        // achieved from the rounded price, not the target
        assertEquals(d("9865.8"), r.sellValue)
        assertEquals(d("9862.8"), r.netSell)
        assertEquals(d("193.8"), r.netProfit)
    }

    @Test
    fun anAmountTargetGivesPriceAndPercent() {
        val r = ok(run(target = TradingTarget.ProfitAmount(d("500"))))
        assertEquals(d("500"), r.targetAmount)
        assertEquals(Decimal.fromLong(50000).divide(d("9669")), r.targetPercent)
        // (9669 + 500 + 3) / 70 = 145.31...
        assertEquals(d("145.32"), r.sellPrice)
        assertEquals(d("10172.4"), r.sellValue)
        assertEquals(d("10169.4"), r.netSell)
    }

    @Test
    fun aStopLossOfTwoPercentGivesAPriceBelowTheBuyPrice() {
        val r = ok(run(target = TradingTarget.ProfitPercent(d("-2"))))
        assertEquals(d("-193.38"), r.targetAmount)
        // (9669 - 193.38 + 3) / 70 = 135.408...
        assertEquals(d("135.41"), r.sellPrice)
        assertEquals(true, r.netProfit < Decimal.ZERO)
        assertEquals(true, r.sellPrice < d("138.10"))
    }

    @Test
    fun tickRoundsUpAndAnExactMultipleStays() {
        val flat = TradingFeeSettings(tick = d("0.05"))
        assertEquals(
            d("10.05"),
            ok(
                run(quantity = "1", buy = "10", settings = flat, target = TradingTarget.ProfitAmount(d("0.01"))),
            ).sellPrice,
        )
        assertEquals(
            d("10.05"),
            ok(
                run(quantity = "1", buy = "10", settings = flat, target = TradingTarget.ProfitAmount(d("0.05"))),
            ).sellPrice,
        )
        assertEquals(
            d("10.1"),
            ok(
                run(quantity = "1", buy = "10", settings = flat, target = TradingTarget.ProfitAmount(d("0.06"))),
            ).sellPrice,
        )
        val fine = TradingFeeSettings(tick = d("0.001"))
        assertEquals(
            d("1.001"),
            ok(
                run(quantity = "3", buy = "1", settings = fine, target = TradingTarget.ProfitAmount(d("0.002"))),
            ).sellPrice,
        )
        assertEquals(
            d("1.001"),
            ok(
                run(quantity = "3", buy = "1", settings = fine, target = TradingTarget.ProfitAmount(d("0.003"))),
            ).sellPrice,
        )
        assertEquals(
            d("1.002"),
            ok(
                run(quantity = "3", buy = "1", settings = fine, target = TradingTarget.ProfitAmount(d("0.0031"))),
            ).sellPrice,
        )
    }

    @Test
    fun anEnteredSellPriceIsNeverRounded() {
        val r = ok(run(settings = TradingFeeSettings(tick = d("0.5")), target = TradingTarget.SellPrice(d("138.123"))))
        assertEquals(d("138.123"), r.sellPrice)
    }

    @Test
    fun thereIsNoFloatDrift() {
        // 0.1 + 0.2 style sums stay exact.
        val r =
            ok(
                run(
                    quantity = "3",
                    buy = "0.1",
                    target = TradingTarget.SellPrice(d("0.2")),
                    settings = TradingFeeSettings(),
                ),
            )
        assertEquals(d("0.3"), r.totalCost)
        assertEquals(d("0.6"), r.sellValue)
        assertEquals(d("0.3"), r.netProfit)
        assertEquals(d("100"), r.profitPercent)
    }

    @Test
    fun invalidInputsAreRefusedNotThrown() {
        assertEquals(TradingInputError.QuantityNotPositiveInteger, failure(run(quantity = "0")))
        assertEquals(TradingInputError.QuantityNotPositiveInteger, failure(run(quantity = "-3")))
        assertEquals(TradingInputError.QuantityNotPositiveInteger, failure(run(quantity = "1.5")))
        assertEquals(TradingInputError.PriceNotPositive, failure(run(buy = "0")))
        assertEquals(TradingInputError.SellPriceNotPositive, failure(run(target = TradingTarget.SellPrice(d("0")))))
        assertEquals(TradingInputError.SellPriceNotPositive, failure(run(target = TradingTarget.SellPrice(d("-1")))))
        assertEquals(TradingInputError.FeeNegative, failure(run(settings = TradingFeeSettings(buyFee = fixed("-1")))))
        assertEquals(
            TradingInputError.FeeNegative,
            failure(run(settings = TradingFeeSettings(sellFee = percent("-1")))),
        )
        assertEquals(TradingInputError.FeeNegative, failure(run(settings = TradingFeeSettings(otherBuyFee = d("-1")))))
        assertEquals(TradingInputError.FeeNegative, failure(run(settings = TradingFeeSettings(otherSellFee = d("-1")))))
        assertEquals(
            TradingInputError.RateOutOfRange,
            failure(run(settings = TradingFeeSettings(sellFee = percent("100")))),
        )
        assertEquals(
            TradingInputError.RateOutOfRange,
            failure(run(settings = TradingFeeSettings(buyFee = percent("150")))),
        )
        assertEquals(TradingInputError.TickNotPositive, failure(run(settings = TradingFeeSettings(tick = d("0")))))
    }

    @Test
    fun targetLimitsAreRefused() {
        assertEquals(TradingInputError.TargetOutOfRange, failure(run(target = TradingTarget.ProfitPercent(d("-100")))))
        assertEquals(TradingInputError.TargetOutOfRange, failure(run(target = TradingTarget.ProfitPercent(d("-250")))))
        assertEquals(TradingInputError.TargetOutOfRange, failure(run(target = TradingTarget.ProfitAmount(d("-9669")))))
        ok(run(target = TradingTarget.ProfitAmount(d("-9668"))))
    }

    @Test
    fun aHugeLossOnAnEnteredPriceIsStillCalculated() {
        val r = ok(run(target = TradingTarget.SellPrice(d("0.01"))))
        assertEquals(true, r.profitPercent < d("-99"))
    }

    @Test
    fun settingsErrorSeesTheSameMistakes() {
        assertEquals(null, TradingCalculator.settingsError(TradingFeeSettings()))
        assertEquals(
            TradingInputError.RateOutOfRange,
            TradingCalculator.settingsError(TradingFeeSettings(buyFee = percent("100"))),
        )
        assertEquals(
            TradingInputError.TickNotPositive,
            TradingCalculator.settingsError(TradingFeeSettings(tick = d("-1"))),
        )
    }
}
