package com.mk.daftar.feature.investments

import com.mk.daftar.core.common.NumericInput
import com.mk.daftar.core.common.NumericInputPolicy
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding

/** One typed field: nothing typed yet, something that is not a number, or its exact value. */
internal sealed interface Entry {
    data object Blank : Entry

    data object Invalid : Entry

    data class Value(val value: Decimal) : Entry
}

private val Unsigned = NumericInputPolicy.USER_ENTRY.copy(maxFractionDigits = 4)
private val Signed = Unsigned.copy(allowSign = true)

/** The value typed in [text]. A lone minus is a sign waiting for its digits, so it reads as blank. Arabic digits are accepted. */
internal fun entryOf(text: String, signed: Boolean = false): Entry {
    if (text.isBlank() || text.trim() in setOf("-", "−")) return Entry.Blank
    val canonical = (NumericInput.normalize(text, if (signed) Signed else Unsigned) as? Outcome.Success)?.data
    return canonical?.let { Decimal.parseCanonicalOrNull(it) }?.let { Entry.Value(it) } ?: Entry.Invalid
}

/** Which colour a result takes, judged on the rounded figure so "-0.00" is never shown as a loss. */
internal enum class TradingSign { Profit, Loss, Even }

internal fun Decimal.tradingSign(): TradingSign {
    val rounded = roundToScale(2, DecimalRounding.HALF_UP)
    return when {
        rounded > Decimal.ZERO -> TradingSign.Profit
        rounded < Decimal.ZERO -> TradingSign.Loss
        else -> TradingSign.Even
    }
}

/** [scale] places, HALF_UP, ASCII digits, optionally grouped. A figure that rounds to zero carries no minus. */
internal fun Decimal.fixed(scale: Int, group: Boolean = false): String {
    val rounded = roundToScale(scale, DecimalRounding.HALF_UP).toPlainString()
    val digits = rounded.removePrefix("-")
    val whole = digits.substringBefore('.')
    val fraction = digits.substringAfter('.', "").padEnd(scale, '0')
    val shownWhole = if (group) whole.reversed().chunked(3).joinToString(",").reversed() else whole
    val body = if (scale == 0) shownWhole else "$shownWhole.$fraction"
    return if (rounded.startsWith("-") && body.any { it in '1'..'9' }) "-$body" else body
}

internal fun Decimal.tradingMoney(): String = fixed(2, group = true)

/** A profit or loss with its sign always shown: +229.68, −77.08, 0.00. */
internal fun Decimal.tradingSignedMoney(): String = fixed(2, group = true).signedBy(tradingSign())

internal fun Decimal.tradingSignedPercent(): String = fixed(2).signedBy(tradingSign())

private fun String.signedBy(sign: TradingSign): String = when (sign) {
    TradingSign.Profit -> "+$this"
    TradingSign.Loss -> "−${removePrefix("-")}"
    TradingSign.Even -> removePrefix("-")
}

private const val LRI = "⁦"
private const val PDI = "⁩"

/** A number run kept left to right inside Arabic text. */
internal fun String.isolated(): String = "$LRI$this$PDI"
