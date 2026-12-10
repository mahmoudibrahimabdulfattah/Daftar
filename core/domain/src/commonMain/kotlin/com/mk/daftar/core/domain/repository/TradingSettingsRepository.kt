package com.mk.daftar.core.domain.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.trading.TradingFeeSettings

/**
 * The trading calculator's commissions, other fees and tick, kept between sessions as non-sensitive preferences. Trades,
 * prices, targets and results are never stored.
 */
interface TradingSettingsRepository {
    /** The stored settings; anything absent, unreadable or invalid is its default. */
    suspend fun load(): TradingFeeSettings

    suspend fun save(settings: TradingFeeSettings): Outcome<Unit, StorageError>
}
