package com.mk.daftar.core.cloud.di

import com.mk.daftar.core.account.desktop.DesktopCloudSessionHolder
import com.mk.daftar.core.cloud.CloudStore
import com.mk.daftar.core.cloud.RestFirestoreCloudStore
import com.mk.daftar.core.cloud.credentials
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import com.mk.daftar.core.domain.cloud.UnsupportedAutomaticBackup
import org.koin.core.module.Module
import org.koin.dsl.module

/** Firestore over REST with the desktop Firebase session. Without a configuration every call fails as unavailable. */
internal actual fun platformCloudModule(appVersion: String): Module = module {
    single<CloudStore> { RestFirestoreCloudStore(get<DesktopCloudSessionHolder>().session?.credentials()) }
    // Desktop lists, downloads and deletes the automatic copy; its uploads stay manual.
    single<AutomaticBackup> { UnsupportedAutomaticBackup }
}
