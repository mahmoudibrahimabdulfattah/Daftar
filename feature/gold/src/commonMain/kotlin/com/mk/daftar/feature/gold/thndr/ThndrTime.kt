package com.mk.daftar.feature.gold.thndr

import kotlin.time.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** The zone every Thndr trade day is chosen and shown in. */
internal val CairoZone: TimeZone = TimeZone.of("Africa/Cairo")

internal fun cairoLocalOf(instant: Instant): LocalDateTime = instant.toLocalDateTime(CairoZone)
