package com.mk.daftar.core.domain.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/** The stored net-worth history of the open vault. */
interface NetWorthHistoryRepository {
    /** Every stored point, oldest first (at most about two thousand). Emits Locked while no session is open. */
    fun observeAll(): Flow<VaultRead<List<NetWorthPoint>>>

    /**
     * Writes [points], skipping any whose bucket already holds the same total, then deletes the hour points before
     * [hourCutoff] and the day points before [dayCutoff]. One transaction. Refused while the vault is locked.
     */
    suspend fun record(
        points: List<NetWorthPoint>,
        hourCutoff: Instant,
        dayCutoff: Instant,
    ): Outcome<Unit, StorageError>
}
