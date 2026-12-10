package com.mk.daftar.core.data.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.datastore.DaftarPreferencesDataSource
import com.mk.daftar.core.domain.repository.OnboardingRepository
import com.mk.daftar.core.domain.storage.StorageError
import kotlinx.coroutines.flow.Flow

/** The onboarding flag over the non-sensitive preferences store. Readable while the vault is locked or absent. */
internal class OnboardingRecordRepository(private val source: DaftarPreferencesDataSource) : OnboardingRepository {
    override fun observeDone(): Flow<Boolean?> = source.observeOnboardingDone()

    override suspend fun markDone(): Outcome<Unit, StorageError> = source.setOnboardingDone(true)
}
