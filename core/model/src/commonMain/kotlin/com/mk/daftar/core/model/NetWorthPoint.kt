package com.mk.daftar.core.model

import kotlin.time.Instant

/** The size of one recorded net-worth bucket. */
enum class NetWorthBucket { HOUR, DAY }

/**
 * The total net worth in EGP at the end of one local hour or day bucket. [bucketStart] is the start of that bucket
 * (whole milliseconds) and [total] the latest complete total seen inside it: exact, never negative (every balance is
 * non-negative), with at most the two presentation decimals. [recordedAt] is when it was last written.
 */
data class NetWorthPoint(
    val bucket: NetWorthBucket,
    val bucketStart: Instant,
    val total: Decimal,
    val recordedAt: Instant,
) {
    init {
        require(isWholeMillis(bucketStart) && isWholeMillis(recordedAt)) { "times are whole milliseconds" }
        require(bucketStart.toEpochMilliseconds() >= 0 && recordedAt.toEpochMilliseconds() >= 0) {
            "times are not negative"
        }
        require(isValidTotal(total)) { "total is outside the allowed range" }
    }

    companion object {
        /** Zero or more, with at most two decimals and within the decimal digit limits. */
        fun isValidTotal(total: Decimal): Boolean =
            total >= Decimal.ZERO && total.fractionDigits <= TOTAL_FRACTION_DIGITS

        const val TOTAL_FRACTION_DIGITS: Int = 2

        private fun isWholeMillis(at: Instant) = at.nanosecondsOfSecond % NANOS_PER_MILLI == 0

        private const val NANOS_PER_MILLI = 1_000_000
    }
}
