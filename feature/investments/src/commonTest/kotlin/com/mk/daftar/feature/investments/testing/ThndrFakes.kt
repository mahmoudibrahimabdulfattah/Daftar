package com.mk.daftar.feature.investments.testing

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.ManualQuoteInput
import com.mk.daftar.core.domain.repository.PriceRepository
import com.mk.daftar.core.domain.repository.QuoteSnapshot
import com.mk.daftar.core.domain.repository.RefreshReport
import com.mk.daftar.core.domain.repository.RemoteQuoteRecord
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.repository.ledgerHoldsAfterEverySale
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.session.VaultSessionState
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.domain.usecase.ObserveThndrGoldOverviewUseCase
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldKarat
import com.mk.daftar.core.model.GoldPrice
import com.mk.daftar.core.model.GoldQuote
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.MerchantSide
import com.mk.daftar.core.model.QuoteKey
import com.mk.daftar.core.model.QuoteProvenance
import com.mk.daftar.core.model.QuoteProvider
import com.mk.daftar.core.model.SourceTime
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.datetime.LocalDate

internal fun dec(text: String): Decimal = Decimal.parseCanonical(text)

internal class FakeSession : VaultSession {
    override val state: StateFlow<VaultSessionState> = MutableStateFlow(VaultSessionState.Open(1))

    override suspend fun lock() = Unit
}

/** Only the quote read is real; every other member fails loudly so a test cannot pass on a path it did not mean. */
internal class FakePriceRepository(initial: QuoteSnapshot = QuoteSnapshot(emptyList(), emptyList())) :
    PriceRepository {
    val quotes = MutableStateFlow<VaultRead<QuoteSnapshot>>(VaultRead.Ready(1, initial))

    override fun observeQuotes(): Flow<VaultRead<QuoteSnapshot>> = quotes

    override suspend fun refresh(): Outcome<RefreshReport, StorageError> = error("not used")

    override suspend fun setManual(input: ManualQuoteInput, expectedRevision: Long?): Outcome<Unit, StorageError> =
        error("not used")

    override suspend fun removeOverride(key: QuoteKey, expectedRevision: Long): Outcome<Unit, StorageError> =
        error("not used")

    override suspend fun deleteManual(key: QuoteKey, expectedRevision: Long): Outcome<Unit, StorageError> =
        error("not used")
}

internal fun emptyQuotes(): QuoteSnapshot = QuoteSnapshot(emptyList(), emptyList())

/** A fresh live 24K sell quote, which values Thndr gold. */
internal fun k24Quote(value: String, fetchedAt: Instant = NOW): QuoteSnapshot {
    val key = QuoteKey.Gold(GoldKarat.K24, MerchantSide.SELLS_TO_CUSTOMER)
    val provenance = QuoteProvenance.live(
        QuoteProvider.ISAGHA,
        "https://example.test/ISAGHA",
        SourceTime.Unknown,
        fetchedAt,
    )
    return QuoteSnapshot(
        remote = listOf(RemoteQuoteRecord(GoldQuote(key, GoldPrice(dec(value)), provenance), null, null)),
        manual = emptyList(),
    )
}

internal fun thndrTrade(
    id: String,
    kind: GoldTradeKind,
    day: String,
    price: String,
    grams: String,
    feePercent: String = "0",
): ThndrGoldTrade = ThndrGoldTrade.create(
    id = ThndrGoldTradeId(id),
    kind = kind,
    tradedOn = LocalDate.parse(day),
    pricePerGram = dec(price),
    grams = dec(grams),
    feePercent = dec(feePercent),
    createdAt = NOW,
    updatedAt = NOW,
)

/** An in-memory ledger with the data layer's contract: revisions, and the whole-ledger check on every write. */
internal class FakeThndrRepository(initial: List<ThndrGoldTrade> = emptyList()) : ThndrGoldRepository {
    private val records = MutableStateFlow(initial.map { Stored(it, 1) })
    private var counter = 0

    val createdInputs = mutableListOf<ThndrGoldTradeInput>()
    val deleteRevisions = mutableListOf<Long>()
    var writeFailure: StorageError? = null

    val current: List<Stored<ThndrGoldTrade>> get() = records.value

    override fun observeAll(): Flow<VaultRead<List<Stored<ThndrGoldTrade>>>> = records.map { VaultRead.Ready(1, it) }

    override fun observe(id: ThndrGoldTradeId): Flow<VaultRead<Stored<ThndrGoldTrade>?>> =
        records.map { list -> VaultRead.Ready(1, list.firstOrNull { it.value.id == id }) }

    override suspend fun create(input: ThndrGoldTradeInput): Outcome<Stored<ThndrGoldTrade>, StorageError> {
        createdInputs += input
        writeFailure?.let { return Outcome.Failure(it) }
        counter++
        val trade = input.toTrade(ThndrGoldTradeId("n$counter"), NOW + counter.seconds)
        if (!ledgerHoldsAfterEverySale(records.value.map { it.value } + trade)) {
            return Outcome.Failure(StorageError.InvalidInput)
        }
        val stored = Stored(trade, 1)
        records.update { it + stored }
        return Outcome.Success(stored)
    }

    override suspend fun update(
        id: ThndrGoldTradeId,
        expectedRevision: Long,
        input: ThndrGoldTradeInput,
    ): Outcome<Stored<ThndrGoldTrade>, StorageError> {
        writeFailure?.let { return Outcome.Failure(it) }
        val old = records.value.firstOrNull { it.value.id == id } ?: return Outcome.Failure(StorageError.NotFound)
        if (old.revision != expectedRevision) return Outcome.Failure(StorageError.Conflict)
        val trade = input.toTrade(id, old.value.createdAt)
        if (!ledgerHoldsAfterEverySale(records.value.map { if (it === old) trade else it.value })) {
            return Outcome.Failure(StorageError.InvalidInput)
        }
        val stored = Stored(trade, old.revision + 1)
        records.update { list -> list.map { if (it === old) stored else it } }
        return Outcome.Success(stored)
    }

    override suspend fun delete(id: ThndrGoldTradeId, expectedRevision: Long): Outcome<Unit, StorageError> {
        deleteRevisions += expectedRevision
        writeFailure?.let { return Outcome.Failure(it) }
        val old = records.value.firstOrNull { it.value.id == id } ?: return Outcome.Failure(StorageError.NotFound)
        if (old.revision != expectedRevision) return Outcome.Failure(StorageError.Conflict)
        if (!ledgerHoldsAfterEverySale(records.value.filter { it !== old }.map { it.value })) {
            return Outcome.Failure(StorageError.InvalidInput)
        }
        records.update { list -> list.filterNot { it === old } }
        return Outcome.Success(Unit)
    }

    /** The trade changes under the user's edit: its revision moves on. */
    fun externalGrams(id: String, grams: String) {
        records.update { list ->
            list.map { s ->
                if (s.value.id.value == id) {
                    Stored(
                        ThndrGoldTrade.create(
                            s.value.id,
                            s.value.kind,
                            s.value.tradedOn,
                            s.value.pricePerGram,
                            dec(grams),
                            s.value.feePercent,
                            s.value.createdAt,
                            s.value.updatedAt,
                        ),
                        s.revision + 1,
                    )
                } else {
                    s
                }
            }
        }
    }

    private fun ThndrGoldTradeInput.toTrade(id: ThndrGoldTradeId, createdAt: Instant) = ThndrGoldTrade.create(
        id = id,
        kind = kind,
        tradedOn = tradedOn,
        pricePerGram = pricePerGram,
        grams = grams,
        feePercent = feePercent,
        createdAt = createdAt,
        updatedAt = createdAt,
    )
}

internal fun overviewOf(repository: ThndrGoldRepository, prices: PriceRepository, clock: Clock) =
    ObserveThndrGoldOverviewUseCase(FakeSession(), repository, prices, clock)
