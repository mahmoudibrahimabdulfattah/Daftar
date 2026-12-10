package com.mk.daftar.feature.gold.thndr

import com.mk.daftar.core.common.NumericInput
import com.mk.daftar.core.common.NumericInputPolicy
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.DecimalRounding

/** Thndr entry allows up to four decimals (grams, fee and spread); each field's own bound is checked after parsing. */
internal val ThndrEntryPolicy: NumericInputPolicy = NumericInputPolicy.USER_ENTRY.copy(maxFractionDigits = 4)

/** The canonical text of typed numeric [text], or null while it is blank or not a number. Arabic digits are accepted. */
internal fun canonicalThndrText(text: String): String? =
    (NumericInput.normalize(text, ThndrEntryPolicy) as? Outcome.Success)?.data

/** The exact value typed in [text], or null while it is blank or not a number. */
internal fun parseThndrDecimal(text: String): Decimal? =
    canonicalThndrText(text)?.let { Decimal.parseCanonicalOrNull(it) }

/** Which colour a result takes, judged on the rounded figure so "-0.00" is never shown as a loss. */
enum class ResultSign { Profit, Loss, Neutral }

private fun Decimal.fixed(scale: Int, group: Boolean): String {
    val rounded = roundToScale(scale, DecimalRounding.HALF_UP).toPlainString()
    val digits = rounded.removePrefix("-")
    val whole = digits.substringBefore('.')
    val fraction = digits.substringAfter('.', "").padEnd(scale, '0')
    val shownWhole = if (group) whole.reversed().chunked(3).joinToString(",").reversed() else whole
    val body = if (scale == 0) shownWhole else "$shownWhole.$fraction"
    return if (rounded.startsWith("-") && body.any { it in '1'..'9' }) "-$body" else body
}

/** Two places, HALF_UP, grouped, ASCII digits. The same figures as the rest of the app. */
internal fun Decimal.thndrMoney(): String = fixed(2, group = true)

/** Grams are shown with four places, as Thndr does. */
internal fun Decimal.thndrGrams(): String = fixed(4, group = true)

internal fun Decimal.thndrPercent(): String = fixed(2, group = false)

internal fun Decimal.resultSign(scale: Int = 2): ResultSign {
    val rounded = roundToScale(scale, DecimalRounding.HALF_UP)
    return when {
        rounded > Decimal.ZERO -> ResultSign.Profit
        rounded < Decimal.ZERO -> ResultSign.Loss
        else -> ResultSign.Neutral
    }
}

private fun String.signed(sign: ResultSign): String = when (sign) {
    ResultSign.Profit -> "+$this"
    ResultSign.Loss -> "−${removePrefix("-")}"
    ResultSign.Neutral -> removePrefix("-")
}

/** A profit or loss with its sign always shown: +229.68, −77.08, 0.00. */
internal fun Decimal.thndrSignedMoney(): String = thndrMoney().signed(resultSign())

internal fun Decimal.thndrSignedPercent(): String = thndrPercent().signed(resultSign())

private const val LRI = "⁦"
private const val PDI = "⁩"

/** A number or figure run kept left to right inside Arabic text. */
internal fun String.isolated(): String = "$LRI$this$PDI"

/**
 * The "if you sold now" result: its [sign] picks the sentence, and the magnitudes carry no minus because the word does.
 * Each number with its unit is one left-to-right run, so it keeps its order inside Arabic text.
 */
internal data class IfSoldLine(val sign: ResultSign, val money: String, val percent: String)

internal fun ifSoldLine(profit: Decimal, percent: Decimal?, unit: String): IfSoldLine = IfSoldLine(
    sign = profit.resultSign(),
    money = "${profit.thndrMoney().removePrefix("-")} $unit".isolated(),
    percent = (percent?.let { "${it.thndrPercent().removePrefix("-")}%" } ?: "—").isolated(),
)
