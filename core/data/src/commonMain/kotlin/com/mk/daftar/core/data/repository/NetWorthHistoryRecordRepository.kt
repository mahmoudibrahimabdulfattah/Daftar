package com.mk.daftar.core.data.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.data.session.VaultHost
import com.mk.daftar.core.database.mapper.toEntity
import com.mk.daftar.core.database.mapper.toModel
import com.mk.daftar.core.domain.repository.NetWorthHistoryRepository
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

internal class NetWorthHistoryRecordRepository(private val host: VaultHost) : NetWorthHistoryRepository {
    override fun observeAll(): Flow<VaultRead<List<NetWorthPoint>>> =
        host.observe { db -> db.netWorthPointDao().observeAll().map { rows -> rows.map { it.toModel() } } }

    override suspend fun record(
        points: List<NetWorthPoint>,
        hourCutoff: Instant,
        dayCutoff: Instant,
    ): Outcome<Unit, StorageError> = host.write { db ->
        db.netWorthPointDao().record(
            points.map { it.toEntity() },
            hourCutoff.toEpochMilliseconds(),
            dayCutoff.toEpochMilliseconds(),
        )
        Outcome.Success(Unit)
    }
}
