package com.mk.daftar.core.database.mapper

import com.mk.daftar.core.database.entity.NetWorthPointEntity
import com.mk.daftar.core.model.NetWorthBucket
import com.mk.daftar.core.model.NetWorthPoint
import kotlin.time.Instant

private const val POINTS = "net_worth_points"

fun NetWorthPointEntity.toModel(): NetWorthPoint = rowGuard(POINTS) {
    NetWorthPoint(
        bucket = enumOf<NetWorthBucket>(POINTS, "kind", kind),
        bucketStart = Instant.fromEpochMilliseconds(bucketStart),
        total = canonicalDecimal(POINTS, "total", total),
        recordedAt = Instant.fromEpochMilliseconds(recordedAt),
    )
}

fun NetWorthPoint.toEntity(): NetWorthPointEntity = NetWorthPointEntity(
    kind = bucket.name,
    bucketStart = bucketStart.toEpochMilliseconds(),
    total = total.toPlainString(),
    recordedAt = recordedAt.toEpochMilliseconds(),
)
