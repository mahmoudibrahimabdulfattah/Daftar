package com.mk.daftar.core.database.schema

import com.mk.daftar.core.model.GoldTradeKind
import com.mk.daftar.core.model.ThndrGoldTrade

/**
 * Validation triggers added by schema version 5, beside the earlier sets and never instead of them. They cover the
 * Thndr gold trade table: identity, timestamps, the revision step, the kind, the date shape, and the exact decimal
 * rules and bounds of every number. Bounds are checked as canonical text, never through REAL arithmetic, with the same
 * decimal rules version 1 uses. The limits come from [ThndrGoldTrade], so the SQL cannot drift from the Kotlin type.
 * The exact fee and total formula is enforced by the model, not here.
 */
internal object ValidationTriggersV5 {
    const val VERSION: Int = 5
    private const val PREFIX = "daftar_v5_"
    private const val NANOS_MAX = 999_999_999

    // 999,999,999.99 x 999,999.9999 x 1.99 < 2 x 10^15, so a fee or total has at most 16 integer digits.
    private const val MAX_INTEGER_DIGITS_OF_FEE_OR_TOTAL = 16

    private class Check(val failure: String, val message: String)

    /** Every statement, in creation order. */
    val statements: List<String> by lazy { buildStatements() }

    /** The trigger names this version creates, used to verify an opened database. */
    val triggerNames: List<String> by lazy {
        statements.map { it.substringAfter("CREATE TRIGGER IF NOT EXISTS ").substringBefore(' ') }
    }

    private fun buildStatements(): List<String> = buildList {
        add(tradeTrigger(insert = true))
        add(tradeTrigger(insert = false))
    }

    private fun tradeTrigger(insert: Boolean): String {
        val kinds = GoldTradeKind.entries.joinToString(", ") { "'${it.name}'" }
        val maxPrice = ThndrGoldTrade.MAX_PRICE_PER_GRAM.toPlainString()
        val maxGrams = ThndrGoldTrade.MAX_GRAMS.toPlainString()
        val checks = mutableListOf(
            Check("NEW.id = '' OR NEW.id <> trim(NEW.id)", "id must be nonblank and trimmed"),
            Check(
                "NEW.created_nanos < 0 OR NEW.created_nanos > $NANOS_MAX OR " +
                    "NEW.updated_nanos < 0 OR NEW.updated_nanos > $NANOS_MAX",
                "nanoseconds must be within 0..999999999",
            ),
            Check(
                "NEW.updated_seconds < NEW.created_seconds OR " +
                    "(NEW.updated_seconds = NEW.created_seconds AND NEW.updated_nanos < NEW.created_nanos)",
                "updatedAt must not be before createdAt",
            ),
            Check("NEW.revision < 1", "revision must be at least 1"),
            Check("NEW.kind IS NULL OR NEW.kind NOT IN ($kinds)", "kind must be BUY or SELL"),
            Check(
                "NEW.traded_on IS NULL OR NEW.traded_on NOT GLOB '[0-9][0-9][0-9][0-9]-[0-9][0-9]-[0-9][0-9]' OR " +
                    "date(NEW.traded_on) IS NOT NEW.traded_on",
                "traded_on must be an ISO date",
            ),
            Check(
                ValidationTriggersV1.decimalInvalid(
                    "price_per_gram",
                    ThndrGoldTrade.PRICE_FRACTION_DIGITS,
                    positive = true,
                ),
                "price per gram must be a positive canonical decimal with at most two decimals",
            ),
            Check(bound("price_per_gram", maxPrice), "price per gram must not exceed $maxPrice"),
            Check(
                ValidationTriggersV1.decimalInvalid("grams", ThndrGoldTrade.GRAMS_FRACTION_DIGITS, positive = true),
                "grams must be a positive canonical decimal with at most four decimals",
            ),
            Check(bound("grams", maxGrams), "grams must not exceed $maxGrams"),
            Check(
                ValidationTriggersV1.decimalInvalid(
                    "fee_percent",
                    ThndrGoldTrade.FEE_PERCENT_FRACTION_DIGITS,
                    positive = false,
                ),
                "fee percent must be a canonical decimal with at most four decimals",
            ),
            // Canonical text: below 100 means at most two integer digits.
            Check(integerDigits("fee_percent") + " > 2", "fee percent must be below 100"),
            Check(
                ValidationTriggersV1.decimalInvalid(
                    "fee",
                    ThndrGoldTrade.MAX_STORED_FRACTION_DIGITS,
                    positive = false,
                ),
                "fee must be a canonical decimal",
            ),
            Check(
                integerDigits("fee") + " > $MAX_INTEGER_DIGITS_OF_FEE_OR_TOTAL",
                "fee has too many integer digits",
            ),
            Check(
                ValidationTriggersV1.decimalInvalid(
                    "total",
                    ThndrGoldTrade.MAX_STORED_FRACTION_DIGITS,
                    positive = false,
                ),
                "total must be a canonical decimal",
            ),
            Check(
                integerDigits("total") + " > $MAX_INTEGER_DIGITS_OF_FEE_OR_TOTAL",
                "total has too many integer digits",
            ),
        )
        if (!insert) {
            checks += Check("NEW.id <> OLD.id", "id is immutable")
            checks += Check(
                "NEW.created_seconds <> OLD.created_seconds OR NEW.created_nanos <> OLD.created_nanos",
                "creation time is immutable",
            )
            checks += Check("NEW.revision <> OLD.revision + 1", "revision must increase by one on each edit")
        }
        val event = if (insert) "INSERT" else "UPDATE"
        val name = "${PREFIX}thndr_gold_trades_${event.lowercase()}"
        val body = checks.joinToString("\n") { "  SELECT RAISE(ABORT, '${it.message}') WHERE ${it.failure};" }
        return "CREATE TRIGGER IF NOT EXISTS $name BEFORE $event ON thndr_gold_trades\nBEGIN\n$body\nEND"
    }

    private fun integerDigits(column: String): String =
        "(CASE WHEN instr(NEW.$column, '.') > 0 THEN instr(NEW.$column, '.') - 1 ELSE length(NEW.$column) END)"

    /**
     * The bound as canonical text: no more integer digits than [max] has, and no larger than [max]'s text when it has
     * exactly as many. Canonical text has no sign, grouping or leading zeros, so text order equals numeric order here.
     */
    private fun bound(column: String, max: String): String {
        val digits = max.substringBefore('.').length
        val c = "NEW.$column"
        return "${integerDigits(column)} > $digits OR (${integerDigits(column)} = $digits AND $c > '$max')"
    }
}
