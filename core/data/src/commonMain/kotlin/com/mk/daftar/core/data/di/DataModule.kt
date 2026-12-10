package com.mk.daftar.core.data.di

import com.mk.daftar.core.backup.BackupSnapshotSource
import com.mk.daftar.core.backup.RestoreEngine
import com.mk.daftar.core.data.backup.VaultBackupSnapshotReader
import com.mk.daftar.core.data.backup.VaultChangeTracker
import com.mk.daftar.core.data.ids.IdGenerator
import com.mk.daftar.core.data.ids.UuidV4Generator
import com.mk.daftar.core.data.repository.BankRecordRepository
import com.mk.daftar.core.data.repository.CashRecordRepository
import com.mk.daftar.core.data.repository.FirstRunGuideRecordRepository
import com.mk.daftar.core.data.repository.GoldRecordRepository
import com.mk.daftar.core.data.repository.InvestmentRecordRepository
import com.mk.daftar.core.data.repository.JournalRecordRepository
import com.mk.daftar.core.data.repository.NetWorthHistoryRecordRepository
import com.mk.daftar.core.data.repository.OnboardingRecordRepository
import com.mk.daftar.core.data.repository.PriceRecordRepository
import com.mk.daftar.core.data.repository.ThndrGoldRecordRepository
import com.mk.daftar.core.data.repository.TradingSettingsRecordRepository
import com.mk.daftar.core.data.repository.UpdateSnoozeRecordRepository
import com.mk.daftar.core.data.repository.UserPreferencesRecordRepository
import com.mk.daftar.core.data.repository.ZakatYearRecordRepository
import com.mk.daftar.core.data.restore.GenerationRestoreEngine
import com.mk.daftar.core.data.restore.RestorePreferences
import com.mk.daftar.core.data.restore.RestorePreferencesInstaller
import com.mk.daftar.core.data.restore.RoomStagingFactory
import com.mk.daftar.core.data.restore.VaultGenerationStore
import com.mk.daftar.core.data.session.DaftarVaultSession
import com.mk.daftar.core.data.session.VaultAuthenticator
import com.mk.daftar.core.data.session.activeGeneration
import com.mk.daftar.core.domain.repository.BankRepository
import com.mk.daftar.core.domain.repository.CashRepository
import com.mk.daftar.core.domain.repository.FirstRunGuideRepository
import com.mk.daftar.core.domain.repository.GoldRepository
import com.mk.daftar.core.domain.repository.InvestmentDraftIds
import com.mk.daftar.core.domain.repository.InvestmentRepository
import com.mk.daftar.core.domain.repository.JournalRepository
import com.mk.daftar.core.domain.repository.NetWorthHistoryRepository
import com.mk.daftar.core.domain.repository.OnboardingRepository
import com.mk.daftar.core.domain.repository.PriceRepository
import com.mk.daftar.core.domain.repository.ThndrGoldRepository
import com.mk.daftar.core.domain.repository.TradingSettingsRepository
import com.mk.daftar.core.domain.repository.UserPreferencesRepository
import com.mk.daftar.core.domain.repository.ZakatYearRepository
import com.mk.daftar.core.domain.session.VaultChangeSource
import com.mk.daftar.core.domain.session.VaultReplacementHook
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.domain.update.UpdateSnoozeRepository
import com.mk.daftar.core.model.InvestmentAccountId
import com.mk.daftar.core.network.FxNetworkDataSource
import com.mk.daftar.core.network.GoldNetworkDataSource
import com.mk.daftar.core.security.PostCommitInstaller
import com.mk.daftar.core.security.SessionLeases
import com.mk.daftar.core.security.VaultGenerations
import com.mk.daftar.core.security.VaultSecurity
import kotlin.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Data-layer bindings. Nothing here opens the database: the session is created eagerly, but Room opens only after a
 * successful unlock. Expects [VaultSecurity], the datastore module, and the network module from the application graph.
 * The platform part supplies the database location.
 */
val dataModule: Module = module {
    includes(dataPlatformModule)
    single<Clock> { Clock.System }
    single<IdGenerator> { UuidV4Generator() }
    single<DaftarVaultSession> {
        DaftarVaultSession(
            security = get<VaultSecurity>(),
            activeGeneration = { get<VaultGenerations>().activeGeneration() },
            databases = get(),
            clock = get(),
            ids = get(),
        )
    }
    single<VaultSession> { get<DaftarVaultSession>() }
    single { VaultAuthenticator(security = get(), session = get(), preferences = get()) }
    single<GoldRepository> { GoldRecordRepository(get<DaftarVaultSession>().host) }
    single<BankRepository> { BankRecordRepository(get<DaftarVaultSession>().host) }
    single<CashRepository> { CashRecordRepository(get<DaftarVaultSession>().host) }
    single<InvestmentRepository> { InvestmentRecordRepository(get<DaftarVaultSession>().host) }
    single<InvestmentDraftIds> {
        val ids: IdGenerator = get()
        InvestmentDraftIds { InvestmentAccountId(ids.nextId()) }
    }
    single<ThndrGoldRepository> { ThndrGoldRecordRepository(get<DaftarVaultSession>().host) }
    single<NetWorthHistoryRepository> { NetWorthHistoryRecordRepository(get<DaftarVaultSession>().host) }
    single<JournalRepository> { JournalRecordRepository(get<DaftarVaultSession>().host) }
    single<ZakatYearRepository> { ZakatYearRecordRepository(get<DaftarVaultSession>().host) }
    single<PriceRepository> {
        PriceRecordRepository(
            host = get<DaftarVaultSession>().host,
            gold = get<GoldNetworkDataSource>(),
            fx = get<FxNetworkDataSource>(),
        )
    }
    single<UserPreferencesRepository> { UserPreferencesRecordRepository(get()) }
    single<TradingSettingsRepository> { TradingSettingsRecordRepository(get()) }
    single<FirstRunGuideRepository> { FirstRunGuideRecordRepository(get()) }
    single<OnboardingRepository> { OnboardingRecordRepository(get()) }
    single<UpdateSnoozeRepository> { UpdateSnoozeRecordRepository(get()) }
    single<BackupSnapshotSource> { VaultBackupSnapshotReader(get<DaftarVaultSession>().host, get()) }
    single<VaultChangeSource> {
        VaultChangeTracker(get<VaultSession>(), get<DaftarVaultSession>().host, get())
    }
    single<SessionLeases> { get<DaftarVaultSession>() }
    single<PostCommitInstaller> { RestorePreferencesInstaller(get()) }
    single<RestoreEngine> {
        val session = get<DaftarVaultSession>()
        val generations = get<VaultGenerations>()
        GenerationRestoreEngine(
            store = VaultGenerationStore(generations),
            staging = RoomStagingFactory(generations, get(), Dispatchers.IO),
            lockSession = { session.lock() },
            preferencesPayload = RestorePreferences::encode,
            // Resolved at call time, so a build without automatic backup simply has no hook.
            afterCommit = { getOrNull<VaultReplacementHook>()?.vaultReplaced() },
        )
    }
}

/** Platform bindings: the database builder for this platform's private, device-only location. */
internal expect val dataPlatformModule: Module
