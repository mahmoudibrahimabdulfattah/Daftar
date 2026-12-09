package com.mk.daftar.core.domain.usecase

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.ThndrGoldTradeInput
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.storage.Stored
import com.mk.daftar.core.domain.storage.VaultRead
import com.mk.daftar.core.model.ThndrGoldTrade
import com.mk.daftar.core.model.ThndrGoldTradeId
import kotlinx.coroutines.flow.Flow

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
