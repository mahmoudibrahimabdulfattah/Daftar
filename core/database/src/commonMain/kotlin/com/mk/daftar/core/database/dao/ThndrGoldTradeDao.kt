package com.mk.daftar.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.mk.daftar.core.database.entity.ThndrGoldTradeEntity
import com.mk.daftar.core.database.mapper.toStored
import com.mk.daftar.core.domain.repository.ledgerHoldsAfterEverySale
import kotlinx.coroutines.flow.Flow

/** The result of one ledger write. Only [WRITTEN] changed anything. */
enum class LedgerWrite {
    WRITTEN,

    /** The row is missing or its revision is not the expected one. */
    STALE,

    /** The change would leave a sale with more grams than were held. */
    OVERSOLD,
}

@Dao
abstract class ThndrGoldTradeDao {
    @Query(
        "SELECT * FROM thndr_gold_trades ORDER BY traded_on ASC, created_seconds ASC, created_nanos ASC, id ASC",
    )
    abstract fun observeAll(): Flow<List<ThndrGoldTradeEntity>>

    @Query("SELECT * FROM thndr_gold_trades WHERE id = :id")
    abstract fun observe(id: String): Flow<ThndrGoldTradeEntity?>

    @Query("SELECT * FROM thndr_gold_trades WHERE id = :id")
    abstract suspend fun get(id: String): ThndrGoldTradeEntity?

    @Query("SELECT * FROM thndr_gold_trades")
    protected abstract suspend fun all(): List<ThndrGoldTradeEntity>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    protected abstract suspend fun insertRow(entity: ThndrGoldTradeEntity): Long

    @Update
    protected abstract suspend fun updateRow(entity: ThndrGoldTradeEntity): Int

    @Query("DELETE FROM thndr_gold_trades WHERE id = :id")
    protected abstract suspend fun deleteRow(id: String): Int

    /** Inserts [entity] unless the ledger with it would oversell. The check and the write share one transaction. */
    @Transaction
    open suspend fun insertIfHolds(entity: ThndrGoldTradeEntity): LedgerWrite {
        if (!holds(all().map { it.toStored().value } + entity.toStored().value)) return LedgerWrite.OVERSOLD
        insertRow(entity)
        return LedgerWrite.WRITTEN
    }

    /** Replaces the row at [expectedRevision] unless the ledger with the edit would oversell. */
    @Transaction
    open suspend fun updateIfRevisionAndHolds(entity: ThndrGoldTradeEntity, expectedRevision: Long): LedgerWrite {
        val rows = all()
        if (rows.firstOrNull { it.id == entity.id }?.revision != expectedRevision) return LedgerWrite.STALE
        val trades = rows.filter { it.id != entity.id }.map { it.toStored().value } + entity.toStored().value
        if (!holds(trades)) return LedgerWrite.OVERSOLD
        check(updateRow(entity) == 1) { "ledger row changed mid-transaction" }
        return LedgerWrite.WRITTEN
    }

    /** Deletes the row at [expectedRevision] unless the ledger without it would oversell. */
    @Transaction
    open suspend fun deleteIfRevisionAndHolds(id: String, expectedRevision: Long): LedgerWrite {
        val rows = all()
        if (rows.firstOrNull { it.id == id }?.revision != expectedRevision) return LedgerWrite.STALE
        if (!holds(rows.filter { it.id != id }.map { it.toStored().value })) return LedgerWrite.OVERSOLD
        check(deleteRow(id) == 1) { "ledger row changed mid-transaction" }
        return LedgerWrite.WRITTEN
    }

    private fun holds(trades: List<com.mk.daftar.core.model.ThndrGoldTrade>) = ledgerHoldsAfterEverySale(trades)
}
