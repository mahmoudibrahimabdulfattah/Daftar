package com.mk.daftar.feature.gold.thndr

import com.mk.daftar.feature.gold.testing.dec
import kotlin.test.Test
import kotlin.test.assertEquals

class ThndrFormatTest {
    @Test
    fun aLossShowsItsMagnitudeWithoutAMinusAndEachFigureIsAnIsolatedRun() {
        val line = ifSoldLine(dec("-373.28"), dec("-1.47"), "ج.م")
        assertEquals(ResultSign.Loss, line.sign)
        assertEquals("⁦373.28 ج.م⁩", line.money)
        assertEquals("⁦1.47%⁩", line.percent)
    }

    @Test
    fun aProfitShowsItsMagnitude() {
        val line = ifSoldLine(dec("1234.5"), dec("2.1"), "EGP")
        assertEquals(ResultSign.Profit, line.sign)
        assertEquals("⁦1,234.50 EGP⁩", line.money)
        assertEquals("⁦2.10%⁩", line.percent)
    }

    @Test
    fun aResultThatRoundsToZeroIsNeutralAndNeverShowsANegativeZero() {
        val line = ifSoldLine(dec("-0.004"), null, "EGP")
        assertEquals(ResultSign.Neutral, line.sign)
        assertEquals("⁦0.00 EGP⁩", line.money)
        assertEquals("⁦—⁩", line.percent)
    }
}
