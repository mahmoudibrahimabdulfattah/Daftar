package com.mk.daftar.feature.gold.list

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** No Thndr gold trades, read in step with [follow]: the same lock state and generation, so valuations stay complete. */
internal class NoThndrGold(private val follow: Flow<VaultRead<*>>) : ThndrGoldRepository {
    override fun observeAll(): Flow<VaultRead<List<Stored<ThndrGoldTrade>>>> = follow.map { read ->
        when (read) {
            is VaultRead.Ready -> VaultRead.Ready(read.generation, emptyList())
            VaultRead.Locked -> VaultRead.Locked
            VaultRead.Loading -> VaultRead.Loading
            is VaultRead.Failed -> read
        }
    }

    override fun observe(id: ThndrGoldTradeId): Flow<VaultRead<Stored<ThndrGoldTrade>?>> = error("unused")

    override suspend fun create(input: ThndrGoldTradeInput): Outcome<Stored<ThndrGoldTrade>, StorageError> =
        error("unused")

    override suspend fun update(
        id: ThndrGoldTradeId,
        expectedRevision: Long,
        input: ThndrGoldTradeInput,
    ): Outcome<Stored<ThndrGoldTrade>, StorageError> = error("unused")

    override suspend fun delete(id: ThndrGoldTradeId, expectedRevision: Long): Outcome<Unit, StorageError> =
        error("unused")
}
