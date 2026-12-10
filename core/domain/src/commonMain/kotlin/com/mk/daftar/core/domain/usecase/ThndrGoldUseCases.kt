package com.mk.daftar.core.domain.usecase

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.PriceRepository
import com.mk.daftar.core.domain.repository.ThndrGoldLedgerOrder
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.thndr.GoldPosition
import com.mk.daftar.core.domain.thndr.GoldTrade
import com.mk.daftar.core.domain.thndr.ThndrGold
import com.mk.daftar.core.domain.thndr.position
import com.mk.daftar.core.domain.valuation.SelectedQuote
import com.mk.daftar.core.domain.valuation.goldSellKey
import com.mk.daftar.core.domain.valuation.selectQuotes
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldKarat
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlin.time.Clock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

// The Thndr gold ledger delegates to its repository unchanged, like every other record type.

class ObserveThndrGoldTradesUseCase(private val repository: ThndrGoldRepository) {
    operator fun invoke(): Flow<VaultRead<List<Stored<ThndrGoldTrade>>>> = repository.observeAll()
}

class ObserveThndrGoldTradeUseCase(private val repository: ThndrGoldRepository) {
    operator fun invoke(id: ThndrGoldTradeId): Flow<VaultRead<Stored<ThndrGoldTrade>?>> = repository.observe(id)
}

class CreateThndrGoldTradeUseCase(private val repository: ThndrGoldRepository) {
    suspend operator fun invoke(input: ThndrGoldTradeInput): Outcome<Stored<ThndrGoldTrade>, StorageError> =
        repository.create(input)
}

class UpdateThndrGoldTradeUseCase(private val repository: ThndrGoldRepository) {
    suspend operator fun invoke(
        id: ThndrGoldTradeId,
        expectedRevision: Long,
        input: ThndrGoldTradeInput,
    ): Outcome<Stored<ThndrGoldTrade>, StorageError> = repository.update(id, expectedRevision, input)
}

class DeleteThndrGoldTradeUseCase(private val repository: ThndrGoldRepository) {
    suspend operator fun invoke(id: ThndrGoldTradeId, expectedRevision: Long): Outcome<Unit, StorageError> =
        repository.delete(id, expectedRevision)
}

/** Grams still held: bought minus sold, exact. Order never changes the sum. */
fun remainingThndrGrams(trades: List<ThndrGoldTrade>): Decimal = trades.fold(Decimal.ZERO) { held, trade ->
    if (trade.kind == GoldTradeKind.BUY) held + trade.grams else held - trade.grams
}

/**
 * The Thndr gold screen's data: [trades] newest first for display, the [position] replayed in ledger order, and the
 * 24K sell [quote] (null when none is usable) to value the remaining grams.
 */
data class ThndrGoldOverview(
    val trades: List<Stored<ThndrGoldTrade>>,
    val position: GoldPosition,
    val quote: SelectedQuote?,
)

/** The overview from one generation-checked frame of the ledger and the quotes. */
class ObserveThndrGoldOverviewUseCase(
    private val session: VaultSession,
    private val repository: ThndrGoldRepository,
    private val prices: PriceRepository,
    private val clock: Clock,
) {
    operator fun invoke(): Flow<VaultRead<ThndrGoldOverview>> = observeInSession(session) { generation ->
        combine(repository.observeAll(), prices.observeQuotes(), clockTicks(clock)) { tradeRead, quoteRead, _ ->
            val now = clock.now()
            if (tradeRead is VaultRead.Failed) return@combine tradeRead
            if (quoteRead is VaultRead.Failed) return@combine quoteRead
            val stored = tradeRead.valueOf(generation) ?: return@combine VaultRead.Loading
            val snapshot = quoteRead.valueOf(generation) ?: return@combine VaultRead.Loading
            val ledger = stored.sortedWith { a, b -> ThndrGoldLedgerOrder.compare(a.value, b.value) }
            val replay = ledger.map { (trade, _) ->
                if (trade.kind == GoldTradeKind.BUY) {
                    GoldTrade.Purchase(trade.pricePerGram, trade.grams, trade.feePercent)
                } else {
                    GoldTrade.Sale(trade.pricePerGram, trade.grams, trade.feePercent)
                }
            }
            when (val result = ThndrGold.position(replay)) {
                // A stored ledger always holds; reaching this means the rows are corrupt.
                is Outcome.Failure -> VaultRead.Failed(StorageError.CorruptData)

                is Outcome.Success -> VaultRead.Ready(
                    generation,
                    ThndrGoldOverview(
                        ledger.asReversed(),
                        result.data,
                        selectQuotes(snapshot, now)[goldSellKey(GoldKarat.K24)],
                    ),
                )
            }
        }
    }
}
