package com.mk.daftar.feature.cloud

import com.mk.daftar.core.domain.cloud.CloudBackupVersion
import kotlin.test.Test
import kotlin.test.assertEquals

class RecoveryVersionsTest {
    private fun version(slot: Int, at: Long?) =
        CloudBackupVersion(slot = slot, backupId = "b$slot", size = 1, sha256 = "h", createdAtMillis = at)

    @Test
    fun ordersNewestFirstAndMarksLatest() {
        val rows = recoveryVersionsOf(listOf(version(0, 100), version(1, 300), version(2, 200)))
        assertEquals(listOf(1, 2, 0), rows.map { it.version.slot })
        assertEquals(listOf(true, false, false), rows.map { it.latest })
    }

    @Test
    fun noMarkerWhenTheTopTwoAreTied() {
        val rows = recoveryVersionsOf(listOf(version(0, 300), version(1, 300), version(2, 100)))
        assertEquals(listOf(false, false, false), rows.map { it.latest })
    }

    @Test
    fun noMarkerWhenAnyDateIsMissingAndUndatedGoLast() {
        val rows = recoveryVersionsOf(listOf(version(0, null), version(1, 300), version(2, 200)))
        assertEquals(listOf(1, 2, 0), rows.map { it.version.slot })
        assertEquals(listOf(false, false, false), rows.map { it.latest })
    }

    @Test
    fun aSingleVersionIsNotMarked() {
        assertEquals(listOf(false), recoveryVersionsOf(listOf(version(0, 300))).map { it.latest })
    }

    @Test
    fun daysAreCairoCalendarDays() {
        val day = 86_400_000L
        // 2026-01-10T22:30Z is already 11 Jan in Cairo (UTC+2), so 12 hours later is still the same Cairo day.
        val late = 1_768_084_200_000L
        assertEquals(0, daysAgo(late, late + 12 * 3_600_000L))
        assertEquals(1, daysAgo(late, late + day))
        assertEquals(0, daysAgo(late + day, late))
    }
}
