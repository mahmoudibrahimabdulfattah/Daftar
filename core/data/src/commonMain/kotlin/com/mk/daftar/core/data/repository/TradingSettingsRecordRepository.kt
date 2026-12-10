package com.mk.daftar.core.data.repository

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.datastore.DaftarPreferencesDataSource
import com.mk.daftar.core.domain.repository.TradingSettingsRepository
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.trading.TradingFeeSettings

/** The trading calculator's fee settings over the non-sensitive preferences store. */
internal class TradingSettingsRecordRepository(private val source: DaftarPreferencesDataSource) :
    TradingSettingsRepository {
    override suspend fun load(): TradingFeeSettings = source.tradingSettings()

    override suspend fun save(settings: TradingFeeSettings): Outcome<Unit, StorageError> =
        source.setTradingSettings(settings)
}
