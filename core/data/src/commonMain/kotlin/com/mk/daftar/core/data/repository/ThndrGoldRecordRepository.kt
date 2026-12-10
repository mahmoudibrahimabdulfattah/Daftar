package com.mk.daftar.core.data.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.data.records.RecordRules
import com.mk.daftar.core.data.session.VaultHost
import com.mk.daftar.core.data.session.missingOrConflict
import com.mk.daftar.core.database.dao.LedgerWrite
import com.mk.daftar.core.database.mapper.toEntity
import com.mk.daftar.core.database.mapper.toStored
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

private val CAIRO = TimeZone.of("Africa/Cairo")

internal class ThndrGoldRecordRepository(private val host: VaultHost) : ThndrGoldRepository {
    override fun observeAll(): Flow<VaultRead<List<Stored<ThndrGoldTrade>>>> =
        host.observe { db -> db.thndrGoldTradeDao().observeAll().map { rows -> rows.map { it.toStored() } } }

    override fun observe(id: ThndrGoldTradeId): Flow<VaultRead<Stored<ThndrGoldTrade>?>> =
        host.observe { db -> db.thndrGoldTradeDao().observe(id.value).map { row -> row?.toStored() } }

    override suspend fun create(input: ThndrGoldTradeInput): Outcome<Stored<ThndrGoldTrade>, StorageError> =
        host.write { db ->
            val now = host.now()
            if (!input.isAcceptable(now, dateIsNew = true)) return@write Outcome.Failure(StorageError.InvalidInput)
            val trade = input.toTrade(ThndrGoldTradeId(host.ids.nextId()), createdAt = now, updatedAt = now)
            when (db.thndrGoldTradeDao().insertIfHolds(trade.toEntity(RecordRules.FIRST_REVISION))) {
                LedgerWrite.WRITTEN -> Outcome.Success(Stored(trade, RecordRules.FIRST_REVISION))
                else -> Outcome.Failure(StorageError.InvalidInput)
            }
        }

    override suspend fun update(
        id: ThndrGoldTradeId,
        expectedRevision: Long,
        input: ThndrGoldTradeInput,
    ): Outcome<Stored<ThndrGoldTrade>, StorageError> = host.write { db ->
        val dao = db.thndrGoldTradeDao()
        val previous = dao.get(id.value)?.toStored() ?: return@write Outcome.Failure(StorageError.NotFound)
        if (!RecordRules.matches(previous.revision, expectedRevision)) {
            return@write Outcome.Failure(StorageError.Conflict)
        }
        val now = host.now()
        // A stored date is only re-checked when the user changes it, so a restored future date stays editable.
        if (!input.isAcceptable(now, dateIsNew = input.tradedOn != previous.value.tradedOn)) {
            return@write Outcome.Failure(StorageError.InvalidInput)
        }
        val updated = input.toTrade(
            id = id,
            createdAt = previous.value.createdAt,
            updatedAt = RecordRules.editedAt(now, previous.value.updatedAt),
        )
        val next = RecordRules.nextRevision(expectedRevision)
        when (dao.updateIfRevisionAndHolds(updated.toEntity(next), expectedRevision)) {
            LedgerWrite.WRITTEN -> Outcome.Success(Stored(updated, next))
            LedgerWrite.OVERSOLD -> Outcome.Failure(StorageError.InvalidInput)
            LedgerWrite.STALE -> Outcome.Failure(missingOrConflict(exists = dao.get(id.value) != null))
        }
    }

    override suspend fun delete(id: ThndrGoldTradeId, expectedRevision: Long): Outcome<Unit, StorageError> =
        host.write { db ->
            val dao = db.thndrGoldTradeDao()
            when (dao.deleteIfRevisionAndHolds(id.value, expectedRevision)) {
                LedgerWrite.WRITTEN -> Outcome.Success(Unit)
                LedgerWrite.OVERSOLD -> Outcome.Failure(StorageError.InvalidInput)
                LedgerWrite.STALE -> Outcome.Failure(missingOrConflict(exists = dao.get(id.value) != null))
            }
        }
}

private fun ThndrGoldTradeInput.toTrade(id: ThndrGoldTradeId, createdAt: Instant, updatedAt: Instant) =
    ThndrGoldTrade.create(
        id, kind, tradedOn, pricePerGram, grams, feePercent, createdAt, updatedAt, compareBuyId,
    )

/** The model's bounds, plus a trade date no later than today in Cairo when the date is new or changed. */
private fun ThndrGoldTradeInput.isAcceptable(now: Instant, dateIsNew: Boolean): Boolean {
    if (tradedOn.year !in ThndrGoldTrade.MIN_YEAR..ThndrGoldTrade.MAX_YEAR) return false
    if (!ThndrGoldTrade.isValidPricePerGram(pricePerGram) || !ThndrGoldTrade.isValidGrams(grams)) return false
    if (!ThndrGoldTrade.isValidFeePercent(feePercent)) return false
    if (kind == GoldTradeKind.BUY && compareBuyId != null) return false
    return !dateIsNew || tradedOn <= now.toLocalDateTime(CAIRO).date
}
