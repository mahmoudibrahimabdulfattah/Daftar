package com.mk.daftar.core.database.schema

/**
 * Validation triggers added by schema version 6, beside the earlier sets and never instead of them. They cover the
 * Thndr gold trade's `compare_buy_id`: a portable identifier when present, and only a sale may have one. The buy it
 * names is not checked here because it may have been deleted.
 */
internal object ValidationTriggersV6 {
    const val VERSION: Int = 6
    private const val PREFIX = "daftar_v6_"

    /** Every statement, in creation order. */
    val statements: List<String> by lazy { listOf(trigger(insert = true), trigger(insert = false)) }

    /** The trigger names this version creates, used to verify an opened database. */
    val triggerNames: List<String> by lazy {
        statements.map { it.substringAfter("CREATE TRIGGER IF NOT EXISTS ").substringBefore(' ') }
    }

    private fun trigger(insert: Boolean): String {
        val event = if (insert) "INSERT" else "UPDATE"
        return "CREATE TRIGGER IF NOT EXISTS ${PREFIX}thndr_gold_trades_compare_${event.lowercase()} " +
            "BEFORE $event ON thndr_gold_trades\nBEGIN\n" +
            "  SELECT RAISE(ABORT, 'compare buy id must be nonblank and trimmed') " +
            "WHERE NEW.compare_buy_id IS NOT NULL AND (NEW.compare_buy_id = '' OR " +
            "NEW.compare_buy_id <> trim(NEW.compare_buy_id));\n" +
            "  SELECT RAISE(ABORT, 'only a sale compares with a buy') " +
            "WHERE NEW.kind <> 'SELL' AND NEW.compare_buy_id IS NOT NULL;\n" +
            "END"
    }
}
