package com.mk.daftar.core.model

import kotlin.time.Instant
import kotlinx.datetime.LocalDate

/** Which way a Thndr gold trade moved grams. */
enum class GoldTradeKind {
    /** Grams bought: [ThndrGoldTrade.total] is the amount paid, fee included. */
    BUY,

    /** Grams sold: [ThndrGoldTrade.total] is the net proceeds, fee deducted. */
    SELL,
}

/**
 * One purchase or sale of Thndr digital 24K gold. There is a single ledger and no account entity: the grams still held
 * are the bought grams minus the sold grams.
 *
 * [pricePerGram] is EGP per gram of 24K. [fee] is stored exactly as `pricePerGram x grams x feePercent x 0.01` with no
 * rounding, and [total] is that value plus the fee for a buy or minus the fee for a sale, so a corrupt row or backup
 * cannot disagree with its inputs. Use [create] to build a trade from the user's entry.
 *
 * [compareBuyId] is the buy a sale is compared with, and only a sale has one. Null means the sale was saved before the
 * comparison existed. It is not a foreign key: the buy it names may have been deleted.
 */
data class ThndrGoldTrade(
    val id: ThndrGoldTradeId,
    val kind: GoldTradeKind,
    val tradedOn: LocalDate,
    val pricePerGram: Decimal,
    val grams: Decimal,
    val feePercent: Decimal,
    val fee: Decimal,
    val total: Decimal,
    val createdAt: Instant,
    val updatedAt: Instant,
    val compareBuyId: ThndrGoldTradeId? = null,
) {
    init {
        require(kind == GoldTradeKind.SELL || compareBuyId == null) { "only a sale compares with a buy" }
        requireOrdered(createdAt, updatedAt)
        require(tradedOn.year in MIN_YEAR..MAX_YEAR) { "trade date is outside the supported years" }
        require(isValidPricePerGram(pricePerGram)) { "price per gram is outside the allowed range" }
        require(isValidGrams(grams)) { "grams are outside the allowed range" }
        require(isValidFeePercent(feePercent)) { "fee percent is outside the allowed range" }
        val expectedFee = feeOf(pricePerGram, grams, feePercent)
        require(fee == expectedFee) { "fee does not match price, grams and fee percent" }
        require(total == totalOf(kind, pricePerGram, grams, expectedFee)) { "total does not match the trade" }
    }

    companion object {
        /** The largest price per gram: 999,999,999.99 EGP. */
        val MAX_PRICE_PER_GRAM: Decimal = Decimal.parseCanonical("999999999.99")

        /** The largest weight of one trade: 999,999.9999 grams. */
        val MAX_GRAMS: Decimal = Decimal.parseCanonical("999999.9999")

        /** The fee percent is below this bound. */
        val FEE_PERCENT_BOUND: Decimal = Decimal.parseCanonical("100")

        const val PRICE_FRACTION_DIGITS: Int = 2
        const val GRAMS_FRACTION_DIGITS: Int = 4
        const val FEE_PERCENT_FRACTION_DIGITS: Int = 4

        /** Longest exact fee or total: 2 + 4 + 4 + 2 fraction digits. */
        const val MAX_STORED_FRACTION_DIGITS: Int = 12

        /** The default fee percent of a buy. */
        val DEFAULT_BUY_FEE_PERCENT: Decimal = Decimal.parseCanonical("1.5")

        /** The default fee percent of a sale. */
        val DEFAULT_SELL_FEE_PERCENT: Decimal = Decimal.ZERO

        const val MIN_YEAR: Int = 1900
        const val MAX_YEAR: Int = 9999

        private val PERCENT_TO_FRACTION = Decimal.parseCanonical("0.01")

        fun isValidPricePerGram(price: Decimal): Boolean =
            price > Decimal.ZERO && price <= MAX_PRICE_PER_GRAM && price.fractionDigits <= PRICE_FRACTION_DIGITS

        fun isValidGrams(grams: Decimal): Boolean =
            grams > Decimal.ZERO && grams <= MAX_GRAMS && grams.fractionDigits <= GRAMS_FRACTION_DIGITS

        fun isValidFeePercent(percent: Decimal): Boolean = percent >= Decimal.ZERO && percent < FEE_PERCENT_BOUND &&
            percent.fractionDigits <= FEE_PERCENT_FRACTION_DIGITS

        /** The exact fee in EGP, never rounded. */
        fun feeOf(pricePerGram: Decimal, grams: Decimal, feePercent: Decimal): Decimal =
            pricePerGram * grams * feePercent * PERCENT_TO_FRACTION

        /** A buy's total is value plus [fee]; a sale's is value minus [fee]. */
        fun totalOf(kind: GoldTradeKind, pricePerGram: Decimal, grams: Decimal, fee: Decimal): Decimal {
            val value = pricePerGram * grams
            return if (kind == GoldTradeKind.BUY) value + fee else value - fee
        }

        fun create(
            id: ThndrGoldTradeId,
            kind: GoldTradeKind,
            tradedOn: LocalDate,
            pricePerGram: Decimal,
            grams: Decimal,
            feePercent: Decimal,
            createdAt: Instant,
            updatedAt: Instant,
            compareBuyId: ThndrGoldTradeId? = null,
        ): ThndrGoldTrade {
            val fee = feeOf(pricePerGram, grams, feePercent)
            return ThndrGoldTrade(
                id = id,
                kind = kind,
                tradedOn = tradedOn,
                pricePerGram = pricePerGram,
                grams = grams,
                feePercent = feePercent,
                fee = fee,
                total = totalOf(kind, pricePerGram, grams, fee),
                createdAt = createdAt,
                updatedAt = updatedAt,
                compareBuyId = compareBuyId,
            )
        }
    }
}
