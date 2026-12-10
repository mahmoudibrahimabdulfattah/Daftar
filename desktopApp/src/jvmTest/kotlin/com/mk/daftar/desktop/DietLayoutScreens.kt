package com.mk.daftar.desktop

import androidx.compose.runtime.Composable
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
import com.mk.daftar.core.domain.cloud.AutomaticBackupSetup
import com.mk.daftar.core.domain.cloud.AutomaticBackupStatus
import com.mk.daftar.core.domain.cloud.CloudAvailability
import com.mk.daftar.core.domain.cloud.CloudBackupVersion
import com.mk.daftar.core.domain.cloud.CloudProvider
import com.mk.daftar.core.domain.refresh.PriceRefreshController
import com.mk.daftar.core.domain.refresh.PriceRefreshStatus
import com.mk.daftar.core.model.Decimal
import com.mk.daftar.core.model.GoldForm
import com.mk.daftar.core.model.GoldHoldingId
import com.mk.daftar.core.model.GoldKarat
import com.mk.daftar.feature.cloud.CloudContent
import com.mk.daftar.feature.cloud.CloudMode
import com.mk.daftar.feature.cloud.CloudUiState
import com.mk.daftar.feature.cloud.CloudView
import com.mk.daftar.feature.gold.GoldPhase
import com.mk.daftar.feature.gold.list.GoldHoldingRow
import com.mk.daftar.feature.gold.list.GoldListUiState
import com.mk.daftar.feature.gold.list.GoldSummary
import com.mk.daftar.feature.gold.ui.GoldListContent
import com.mk.daftar.feature.settings.PreferencesUiState
import com.mk.daftar.feature.settings.ui.PreferencesContent
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module

/** Text-diet screens (gold list, cloud, preferences) at 320dp, fonts 1.0 and 2.0, Arabic and English. */
@OptIn(ExperimentalTestApi::class)
class DietLayoutScreens {
    private val out = File(System.getProperty("daftar.screens.dir")).apply { mkdirs() }

    private fun d(text: String) = Decimal.parseCanonical(text)

    private val gold = GoldListUiState(
        phase = GoldPhase.Ready,
        rows = listOf(
            GoldHoldingRow(GoldHoldingId("a"), GoldKarat.K21, GoldForm.JEWELRY, d("26.77"), "خاتم", d("131230.10")),
            GoldHoldingRow(GoldHoldingId("b"), GoldKarat.K24, GoldForm.BAR, d("10"), null, null),
        ),
        summary = GoldSummary(d("36.77"), null, d("131230.10"), 1),
    )

    private val cloud = CloudUiState(
        mode = CloudMode.SETTINGS,
        availability = CloudAvailability.AVAILABLE,
        provider = CloudProvider.GOOGLE,
        view = CloudView.Versions,
        versions = listOf(
            CloudBackupVersion(0, "a", 40_000, "x", System.currentTimeMillis() - 86_400_000L),
            CloudBackupVersion(1, "b", 41_000, "y", System.currentTimeMillis() - 3 * 86_400_000L),
            CloudBackupVersion(3, "c", 42_000, "z", System.currentTimeMillis() - 3_600_000L),
        ),
        auto = AutomaticBackupStatus(
            setup = AutomaticBackupSetup.ENROLLED,
            lastUploadedAtMillis = System.currentTimeMillis() - 3_600_000L,
        ),
    )

    private val idleRefresh = object : PriceRefreshController {
        override val status: StateFlow<PriceRefreshStatus> = MutableStateFlow(PriceRefreshStatus.Idle)

        override fun start() = Unit

        override fun refresh() = Unit
    }

    @Test
    fun dietScreens() {
        startKoin { modules(module { single<PriceRefreshController> { idleRefresh } }) }
        try {
            render()
        } finally {
            stopKoin()
        }
    }

    private fun render() {
        val screens: List<Pair<String, @Composable () -> Unit>> = listOf(
            "gold" to { GoldListContent(state = gold, onIntent = {}, onBack = {}) },
            "cloud" to { CloudContent(state = cloud, onIntent = {}, onBack = {}) },
            "prefs" to { PreferencesContent(state = PreferencesUiState(), onIntent = {}, onBack = {}) },
        )
        for ((screen, content) in screens) {
            for ((scale, tag) in listOf(1f to "font1.0", 2f to "font2.0")) {
                for (arabic in listOf(true, false)) {
                    Locale.setDefault(Locale.forLanguageTag(if (arabic) "ar" else "en"))
                    runDesktopComposeUiTest(320, if (scale > 1f) 2000 else 1000) {
                        setContent {
                            val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                            CompositionLocalProvider(
                                LocalDensity provides Density(1f, scale),
                                LocalLayoutDirection provides direction,
                            ) {
                                DaftarTheme(darkTheme = false, arabic = arabic) { content() }
                            }
                        }
                        waitForIdle()
                        val suffix = if (arabic) "ar" else "en"
                        val file = File(out, "diet-$screen-320-$tag-$suffix.png")
                        ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", file)
                    }
                }
            }
        }
    }
}
