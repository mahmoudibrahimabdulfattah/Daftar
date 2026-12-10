package com.mk.daftar.core.domain.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.storage.StorageError
import kotlinx.coroutines.flow.Flow

/**
 * Whether the first-launch onboarding was completed or skipped on this device. A flag only: it holds no identity and no
 * record, is readable while no vault exists, and survives a vault reset (the owner is not new to the app).
 */
interface OnboardingRepository {
    /** The stored flag. Null while the preferences cannot be read, so onboarding is never shown on a guess. */
    fun observeDone(): Flow<Boolean?>

    /** Marks onboarding done. Idempotent. */
    suspend fun markDone(): Outcome<Unit, StorageError>
}
