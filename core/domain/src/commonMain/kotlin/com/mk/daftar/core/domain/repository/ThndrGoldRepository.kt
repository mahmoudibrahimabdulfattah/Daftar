package com.mk.daftar.core.domain.repository

import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlinx.datetime.LocalDate

/**
 * The user's entry for one Thndr gold trade. The data layer computes the fee and total and assigns the ID, timestamps
 * and revision; this input carries none of them.
 */
data class ThndrGoldTradeInput(
    val kind: GoldTradeKind,
    val tradedOn: LocalDate,
    val pricePerGram: Decimal,
    val grams: Decimal,
    val feePercent: Decimal,
    /** The buy a sale is compared with; null for a buy and for a sale with no stored choice. */
    val compareBuyId: ThndrGoldTradeId? = null,
)

/**
 * The single Thndr gold ledger, oldest trade first. Every create, update and delete keeps the whole ledger valid: if a
 * change would leave a sale with more grams than were held, it fails with `StorageError.InvalidInput` and writes nothing.
 */
interface ThndrGoldRepository : RecordRepository<ThndrGoldTradeId, ThndrGoldTrade, ThndrGoldTradeInput>

/** The order the ledger is replayed in: trade date, then creation time, then ID. */
val ThndrGoldLedgerOrder: Comparator<ThndrGoldTrade> =
    compareBy<ThndrGoldTrade> { it.tradedOn }.thenBy { it.createdAt }.thenBy { it.id.value }

/**
 * True when, replaying [trades] in ledger order, the grams held never go negative after any sale. Exact decimal
 * comparison, no rounding. An empty ledger holds.
 */
fun ledgerHoldsAfterEverySale(trades: List<ThndrGoldTrade>): Boolean {
    var held = Decimal.ZERO
    for (trade in trades.sortedWith(ThndrGoldLedgerOrder)) {
        held = if (trade.kind == GoldTradeKind.BUY) held + trade.grams else held - trade.grams
        if (held < Decimal.ZERO) return false
    }
    return true
}
