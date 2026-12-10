package com.mk.daftar.core.database.mapper

import com.mk.daftar.core.database.entity.ThndrGoldTradeEntity
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId

private const val TRADES = "thndr_gold_trades"

/** The stored trade, validated by the model, with its revision. A row that fails validation is never repaired. */
fun ThndrGoldTradeEntity.toStored(): Stored<ThndrGoldTrade> {
    val trade = rowGuard(TRADES) {
        ThndrGoldTrade(
            id = ThndrGoldTradeId(id),
            kind = GoldTradeKind.entries.firstOrNull { it.name == kind } ?: corrupt(TRADES, "kind"),
            tradedOn = localDateOf(TRADES, "traded_on", tradedOn),
            pricePerGram = canonicalDecimal(TRADES, "price_per_gram", pricePerGram),
            grams = canonicalDecimal(TRADES, "grams", grams),
            feePercent = canonicalDecimal(TRADES, "fee_percent", feePercent),
            fee = canonicalDecimal(TRADES, "fee", fee),
            total = canonicalDecimal(TRADES, "total", total),
            createdAt = instantOf(TRADES, "created", createdSeconds, createdNanos),
            updatedAt = instantOf(TRADES, "updated", updatedSeconds, updatedNanos),
            compareBuyId = compareBuyId?.let { ThndrGoldTradeId(it) },
        )
    }
    return Stored(trade, checkRevision(TRADES, revision))
}

fun ThndrGoldTrade.toEntity(revision: Long): ThndrGoldTradeEntity = ThndrGoldTradeEntity(
    id = id.value,
    createdSeconds = createdAt.epochSeconds,
    createdNanos = createdAt.nanosecondsOfSecond,
    updatedSeconds = updatedAt.epochSeconds,
    updatedNanos = updatedAt.nanosecondsOfSecond,
    revision = revision,
    kind = kind.name,
    tradedOn = tradedOn.toString(),
    pricePerGram = pricePerGram.toPlainString(),
    grams = grams.toPlainString(),
    feePercent = feePercent.toPlainString(),
    fee = fee.toPlainString(),
    total = total.toPlainString(),
    compareBuyId = compareBuyId?.value,
)
