package com.mk.daftar.desktop

import androidx.compose.foundation.pager.rememberPagerState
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
import com.mk.daftar.core.domain.repository.AppLanguage
import com.mk.daftar.core.domain.repository.ThemeMode
import com.mk.daftar.feature.auth.OnboardingStatus
import com.mk.daftar.feature.auth.OnboardingUiState
import com.mk.daftar.feature.auth.ui.ONBOARDING_PAGE_COUNT
import com.mk.daftar.feature.auth.ui.OnboardingContent
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test

/** The onboarding welcome page and the illustrated pages at a 320dp phone with 100% and 200% fonts, and wide. */
@OptIn(ExperimentalTestApi::class)
class OnboardingScreens {
    private val out = File(System.getProperty("daftar.screens.dir")).apply { mkdirs() }

    @Test
    fun onboardingAtLargeFontsAndNarrowWidth() {
        val cases = buildList {
            for (page in listOf(0, 1, 3)) {
                add(Case("onboarding-p$page-320x900-font1.0", 320, 900, 1f, page))
                add(Case("onboarding-p$page-320x900-font2.0", 320, 900, 2f, page))
                add(Case("onboarding-p$page-900x900-font1.0", 900, 900, 1f, page))
            }
            add(Case("onboarding-p0-360x400-font1.0", 360, 400, 1f, 0))
            add(Case("onboarding-p2-dark-320x900-font1.0", 320, 900, 1f, 2, dark = true))
        }
        for (case in cases) {
            for (arabic in listOf(true, false)) {
                Locale.setDefault(Locale.forLanguageTag(if (arabic) "ar" else "en"))
                runDesktopComposeUiTest(case.width, case.height) {
                    setContent {
                        val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                        CompositionLocalProvider(
                            LocalDensity provides Density(1f, case.scale),
                            LocalLayoutDirection provides direction,
                        ) {
                            DaftarTheme(darkTheme = case.dark, arabic = arabic) {
                                OnboardingContent(
                                    state = OnboardingUiState(
                                        status = OnboardingStatus.Pending,
                                        language = if (arabic) AppLanguage.AR else AppLanguage.EN,
                                        theme = if (case.dark) ThemeMode.DARK else ThemeMode.SYSTEM,
                                    ),
                                    pager = rememberPagerState(initialPage = case.page) { ONBOARDING_PAGE_COUNT },
                                    onIntent = {},
                                    onNewNotebook = {},
                                    onRestore = {},
                                )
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

    private data class Case(
        val name: String,
        val width: Int,
        val height: Int,
        val scale: Float,
        val page: Int,
        val dark: Boolean = false,
    )
}
