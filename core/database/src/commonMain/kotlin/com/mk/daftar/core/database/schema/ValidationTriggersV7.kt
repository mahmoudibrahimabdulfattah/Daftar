package com.mk.daftar.core.database.schema

/**
 * Validation triggers added by schema version 7, beside the earlier sets and never instead of them. They cover the
 * net-worth history: a known kind, non-negative times, and a canonical EGP total with at most two decimals. Every
 * balance is non-negative, so a total is too and the decimal rule refuses a sign.
 */
internal object ValidationTriggersV7 {
    const val VERSION: Int = 7
    private const val PREFIX = "daftar_v7_"

    /** Every statement, in creation order. */
    val statements: List<String> by lazy { listOf(trigger(insert = true), trigger(insert = false)) }

    /** The trigger names this version creates, used to verify an opened database. */
    val triggerNames: List<String> by lazy {
        statements.map { it.substringAfter("CREATE TRIGGER IF NOT EXISTS ").substringBefore(' ') }
    }

    private fun trigger(insert: Boolean): String {
        val event = if (insert) "INSERT" else "UPDATE"
        return "CREATE TRIGGER IF NOT EXISTS ${PREFIX}net_worth_points_${event.lowercase()} " +
            "BEFORE $event ON net_worth_points\nBEGIN\n" +
            "  SELECT RAISE(ABORT, 'kind must be HOUR or DAY') " +
            "WHERE NEW.kind IS NULL OR NEW.kind NOT IN ('HOUR', 'DAY');\n" +
            "  SELECT RAISE(ABORT, 'times must not be negative') " +
            "WHERE NEW.bucket_start < 0 OR NEW.recorded_at < 0;\n" +
            "  SELECT RAISE(ABORT, 'total must be a canonical decimal with at most two decimals') " +
            "WHERE ${ValidationTriggersV1.decimalInvalid("total", 2, positive = false)};\n" +
            "END"
    }
}
