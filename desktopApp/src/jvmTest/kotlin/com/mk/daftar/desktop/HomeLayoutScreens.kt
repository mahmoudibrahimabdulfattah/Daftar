package com.mk.daftar.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.usecase.FirstRunGuideState
import com.mk.daftar.core.domain.valuation.AssetCategory
import com.mk.daftar.core.domain.valuation.NetWorthChartPoint
import com.mk.daftar.core.domain.valuation.NetWorthRange
import com.mk.daftar.core.domain.valuation.NetWorthSeries
import com.mk.daftar.core.domain.valuation.NetWorthTrend
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldKarat
import com.mk.daftar.core.model.MerchantSide
import com.mk.daftar.core.model.QuoteKey
import com.mk.daftar.core.ui.shell.LocalDesktopLayout
import com.mk.daftar.feature.home.AllocationPart
import com.mk.daftar.feature.home.CategoryFigures
import com.mk.daftar.feature.home.HomeContent
import com.mk.daftar.feature.home.HomeFigures
import com.mk.daftar.feature.home.HomeLoad
import com.mk.daftar.feature.home.HomeUiState
import com.mk.daftar.feature.home.QuoteBadge
import com.mk.daftar.feature.home.QuoteFigure
import com.mk.daftar.feature.home.QuoteStripFigures
import com.mk.daftar.feature.home.ZakatDueYear
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlinx.datetime.TimeZone

/** The redesigned Home with sample data at several sizes and states, in Arabic and English. Written to `build/screens`. */
@OptIn(ExperimentalTestApi::class)
class HomeLayoutScreens {
    private val out = File(System.getProperty("daftar.screens.dir")).apply { mkdirs() }

    private fun dec(text: String) = Decimal.parseCanonical(text)

    private fun figures(): HomeFigures {
        val amounts = listOf("540000", "380000", "120000", "36212.74")
        val kinds = listOf(AssetCategory.GOLD, AssetCategory.BANKS, AssetCategory.INVESTMENTS, AssetCategory.CASH)
        val percents = listOf(50, 35, 11, 3)
        return HomeFigures(
            isEmpty = false,
            total = dec("1076212.74"),
            subtotal = dec("1076212.74"),
            incomplete = false,
            missingQuotes = emptyList(),
            categories = kinds.mapIndexed { i, k ->
                CategoryFigures(k, 3, dec(amounts[i]), dec(amounts[i]), dec(amounts[i]))
            },
            allocation = kinds.mapIndexed { i, k -> AllocationPart(k, percents[i], dec(amounts[i])) },
            bankCount = 3,
            quotes = QuoteStripFigures(
                quotes = listOf(
                    QuoteFigure(QuoteKey.Gold(GoldKarat.K24, MerchantSide.SELLS_TO_CUSTOMER), dec("6845")),
                    QuoteFigure(QuoteKey.Gold(GoldKarat.K21, MerchantSide.SELLS_TO_CUSTOMER), dec("5990")),
                    QuoteFigure(QuoteKey.Gold(GoldKarat.K18, MerchantSide.SELLS_TO_CUSTOMER), dec("5134")),
                    QuoteFigure(QuoteKey.UsdEgp, dec("54.19")),
                ),
                badge = QuoteBadge.LIVE,
                referenceAt = Clock.System.now(),
            ),
            fxAttributionUrl = null,
        )
    }

    private fun series(range: NetWorthRange, points: Int, down: Boolean = false): NetWorthSeries {
        val now = Clock.System.now()
        var v = 1_040_000.0
        val list = (0 until points).map { i ->
            v *= 1 + (((i * 37) % 11) - (if (down) 6.0 else 3.5)) / 700
            NetWorthChartPoint(
                now - ((points - 1 - i) * 24).toLong().let {
                    (it / 24).days
                },
                dec(v.toLong().toString()),
            )
        }
        val change = list.last().total - list.first().total
        val trend = if (change > Decimal.ZERO) NetWorthTrend.UP else NetWorthTrend.DOWN
        return NetWorthSeries(range, list, change, dec("2.5").let { if (down) dec("-2.5") else it }, trend)
    }

    private fun ready(hidden: Boolean = false, series: NetWorthSeries? = series(NetWorthRange.MONTH, 30)) = HomeUiState(
        load = HomeLoad.Ready(figures()),
        valuesHidden = hidden,
        firstRun = FirstRunGuideState.HasRecords(doneRecorded = true),
        zakatDue = listOf(ZakatDueYear(1448, 2027)),
        recoveryKeyMissing = true,
        series = series,
    )

    private data class Case(
        val name: String,
        val width: Int,
        val height: Int,
        val scale: Float,
        val state: HomeUiState,
        val dark: Boolean = false,
        val desktop: Boolean = false,
    )

    @Test
    fun homeAtSizesAndStates() {
        val empty = series(
            NetWorthRange.MONTH,
            1,
        ).copy(points = emptyList(), change = null, percent = null, trend = NetWorthTrend.EMPTY)
        val single = series(NetWorthRange.MONTH, 2).let {
            it.copy(points = listOf(it.points.last()), change = null, percent = null, trend = NetWorthTrend.SINGLE)
        }
        val flat = series(NetWorthRange.MONTH, 2).let {
            it.copy(
                points = it.points.map { p ->
                    p.copy(total = dec("1076212"))
                },
                change = dec("0"),
                percent = dec("0"),
                trend = NetWorthTrend.FLAT,
            )
        }
        for ((case, arabic) in listOf(
            Case("home-320x1000-font1.0", 320, 1000, 1f, ready()),
            Case("home-320x2600-font2.0", 320, 2600, 2f, ready()),
            Case("home-320x1000-down", 320, 1000, 1f, ready(series = series(NetWorthRange.MONTH, 30, down = true))),
            Case("home-320x1000-flat", 320, 1000, 1f, ready(series = flat)),
            Case("home-320x1000-empty-history", 320, 1000, 1f, ready(series = empty)),
            Case("home-320x1000-single", 320, 1000, 1f, ready(series = single)),
            Case("home-320x1000-hidden", 320, 1000, 1f, ready(hidden = true)),
            Case("home-390x1000-dark", 390, 1000, 1f, ready(), dark = true),
            Case("home-900x900-desktop", 900, 900, 1f, ready(), desktop = true),
            Case("home-1300x900-desktop", 1300, 900, 1f, ready(), desktop = true),
        ).flatMap { c -> listOf(c to true, c to false) }) {
            Locale.setDefault(Locale.forLanguageTag(if (arabic) "ar" else "en"))
            runDesktopComposeUiTest(case.width, case.height) {
                setContent {
                    val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                    CompositionLocalProvider(
                        LocalDensity provides Density(1f, case.scale),
                        LocalLayoutDirection provides direction,
                        LocalDesktopLayout provides case.desktop,
                    ) {
                        DaftarTheme(darkTheme = case.dark, arabic = arabic) {
                            HomeContent(state = case.state, onIntent = {})
                        }
                    }
                }
                waitForIdle()
                val suffix = if (arabic) "ar" else "en"
                ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "${case.name}-$suffix.png"))
            }
        }
    }
}
