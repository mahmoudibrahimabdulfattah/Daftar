package com.mk.daftar.feature.cloud

import com.mk.daftar.core.domain.cloud.CloudBackupVersion
import kotlin.time.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toLocalDateTime

/** One stored version as the recovery list shows it. [latest] is set only when the newest version is unambiguous. */
internal data class RecoveryVersion(val version: CloudBackupVersion, val latest: Boolean)

/**
 * Newest first; a version without a date goes last, in its original order. "Latest" is marked only when there are at
 * least two versions, every one has a date, and the first is strictly newer than the second, so the marker is never a guess.
 */
internal fun recoveryVersionsOf(versions: List<CloudBackupVersion>): List<RecoveryVersion> {
    val sorted = versions.sortedByDescending { it.createdAtMillis ?: Long.MIN_VALUE }
    val dates = sorted.map { it.createdAtMillis }
    val unambiguous = dates.size >= 2 && dates.all { it != null } && dates[0]!! > dates[1]!!
    return sorted.mapIndexed { index, version -> RecoveryVersion(version, latest = unambiguous && index == 0) }
}

/** Whole Cairo calendar days from the backup to now; a backup dated in the future counts as today. */
internal fun daysAgo(createdAtMillis: Long, nowMillis: Long): Int {
    val created = Instant.fromEpochMilliseconds(createdAtMillis).toLocalDateTime(CAIRO).date
    val today = Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(CAIRO).date
    return created.daysUntil(today).coerceAtLeast(0)
}

internal val CAIRO: TimeZone = TimeZone.of("Africa/Cairo")
