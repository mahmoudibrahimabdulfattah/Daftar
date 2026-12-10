package com.mk.daftar.core.cloud.automatic

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import java.util.concurrent.Executors
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The upload job is one unique, network-constrained run, replaced by every new plan and removed on cancel. */
class AutomaticBackupWorkDeviceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var manager: WorkManager

    @BeforeTest
    fun setUp() {
        val configuration = Configuration.Builder().setExecutor(Executors.newSingleThreadExecutor()).build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, configuration)
        manager = WorkManager.getInstance(context)
    }

    @AfterTest
    fun tearDown() {
        manager.cancelAllWork().result.get()
    }

    private fun infos(): List<WorkInfo> = manager.getWorkInfosForUniqueWork(AUTOMATIC_BACKUP_WORK).get()

    @Test
    fun schedulingEnqueuesOneNetworkConstrainedRun() {
        WorkManagerAutomaticBackupScheduler(context).schedule(delayMillis = 300_000)
        val live = infos().filter { it.state == WorkInfo.State.ENQUEUED }
        assertEquals(1, live.size)
        assertEquals(NetworkType.CONNECTED, live.single().constraints.requiredNetworkType)
        assertTrue(live.single().constraints.requiresBatteryNotLow())
    }

    @Test
    fun aNewPlanReplacesTheEarlierOneAndCancelRemovesIt() {
        val scheduler = WorkManagerAutomaticBackupScheduler(context)
        scheduler.schedule(delayMillis = 300_000)
        scheduler.schedule(delayMillis = 60_000)
        assertEquals(1, infos().count { it.state == WorkInfo.State.ENQUEUED })

        scheduler.cancel()
        assertTrue(infos().none { it.state == WorkInfo.State.ENQUEUED })
    }
}
