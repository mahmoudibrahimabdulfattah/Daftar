package com.mk.daftar.core.database.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.mk.daftar.core.database.entity.NetWorthPointEntity
import kotlinx.coroutines.flow.Flow

@Dao
abstract class NetWorthPointDao {
    @Query("SELECT * FROM net_worth_points ORDER BY bucket_start ASC, kind ASC")
    abstract fun observeAll(): Flow<List<NetWorthPointEntity>>

    @Query("SELECT * FROM net_worth_points WHERE kind = :kind AND bucket_start = :bucketStart")
    abstract suspend fun get(kind: String, bucketStart: Long): NetWorthPointEntity?

    @Upsert
    protected abstract suspend fun upsertRow(entity: NetWorthPointEntity): Long

    @Query("DELETE FROM net_worth_points WHERE kind = :kind AND bucket_start < :cutoff")
    protected abstract suspend fun deleteBefore(kind: String, cutoff: Long): Int

    /**
     * Writes each point unless its bucket already holds the same total (so a repeat costs no write), then drops the
     * points older than the cutoffs. One transaction.
     */
    @Transaction
    open suspend fun record(points: List<NetWorthPointEntity>, hourCutoff: Long, dayCutoff: Long) {
        points.forEach { point ->
            if (get(point.kind, point.bucketStart)?.total != point.total) upsertRow(point)
        }
        deleteBefore("HOUR", hourCutoff)
        deleteBefore("DAY", dayCutoff)
    }
}
