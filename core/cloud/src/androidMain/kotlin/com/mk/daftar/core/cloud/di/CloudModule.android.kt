package com.mk.daftar.core.cloud.di

import com.mk.daftar.core.backup.BackupCodec
import com.mk.daftar.core.backup.CodecAutomaticBackupEncoder
import com.mk.daftar.core.cloud.CloudStore
import com.mk.daftar.core.cloud.FirestoreCloudStore
import com.mk.daftar.core.cloud.automatic.AutomaticBackupEngine
import com.mk.daftar.core.cloud.automatic.AutomaticBackupScheduler
import com.mk.daftar.core.cloud.automatic.AutomaticBackupStorage
import com.mk.daftar.core.cloud.automatic.FileAutomaticBackupStorage
import com.mk.daftar.core.cloud.automatic.WorkManagerAutomaticBackupScheduler
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import com.mk.daftar.core.domain.session.VaultReplacementHook
import java.io.File
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

internal actual fun platformCloudModule(appVersion: String): Module = module {
    single<CloudStore> { FirestoreCloudStore(androidContext()) }
    // The queue lives in the no-backup area: it is never part of an Android backup or a device transfer.
    single<AutomaticBackupStorage> {
        FileAutomaticBackupStorage(File(androidContext().noBackupFilesDir, "auto-backup"))
    }
    single<AutomaticBackupScheduler> { WorkManagerAutomaticBackupScheduler(androidContext()) }
    single {
        AutomaticBackupEngine(
            gateway = get(),
            service = get(),
            snapshots = get(),
            encoder = CodecAutomaticBackupEncoder(get<BackupCodec>()),
            credentials = get(),
            leases = get(),
            changes = get(),
            session = get(),
            storage = get(),
            scheduler = get(),
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
            appVersion = appVersion,
            now = { Clock.System.now().toEpochMilliseconds() },
        )
    }
    single<AutomaticBackup> { get<AutomaticBackupEngine>() }
    single<VaultReplacementHook> { get<AutomaticBackupEngine>() }
}
