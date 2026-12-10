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
import com.mk.daftar.core.domain.cloud.AutomaticBackupSetup
import com.mk.daftar.core.domain.cloud.AutomaticBackupStatus
import com.mk.daftar.feature.settings.AppBuildInfo
import com.mk.daftar.feature.settings.SettingsUiState
import com.mk.daftar.feature.settings.ui.SettingsContent
import java.io.File
import java.util.Locale
import javax.imageio.ImageIO
import kotlin.test.Test

/** Settings at a 320dp phone with 200% fonts, and at a wide window, in Arabic and English. Written to `build/screens`. */
@OptIn(ExperimentalTestApi::class)
class SettingsLayoutScreens {
    private val out = File(System.getProperty("daftar.screens.dir")).apply { mkdirs() }

    @Test
    fun settingsAtLargeFontsAndNarrowWidth() {
        for ((name, width, height, scale) in listOf(
            Case("settings-320x2400-font2.0", 320, 2400, 2f),
            Case("settings-320x1000-font1.0", 320, 1000, 1f),
            Case("settings-900x900-font1.0", 900, 900, 1f),
        )) {
            for (arabic in listOf(true, false)) {
                Locale.setDefault(Locale.forLanguageTag(if (arabic) "ar" else "en"))
                runDesktopComposeUiTest(width, height) {
                    setContent {
                        val direction = if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr
                        CompositionLocalProvider(
                            LocalDensity provides Density(1f, scale),
                            LocalLayoutDirection provides direction,
                        ) {
                            DaftarTheme(darkTheme = false, arabic = arabic) {
                                SettingsContent(
                                    state = SettingsUiState(),
                                    appInfo = AppBuildInfo("1.0.1", "2"),
                                    onIntent = {},
                                    onChangePin = {},
                                    onOpenPreferences = {},
                                    onOpenAbout = {},
                                    onOpenPrivacy = {},
                                    onOpenExport = {},
                                    cloudOffered = true,
                                    autoBackup = AutomaticBackupStatus(
                                        setup = AutomaticBackupSetup.ENROLLED,
                                        lastUploadedAtMillis = System.currentTimeMillis(),
                                    ),
                                )
                            }
                        }
                    }
                    waitForIdle()
                    val suffix = if (arabic) "ar" else "en"
                    ImageIO.write(onRoot().captureToImage().toAwtImage(), "png", File(out, "$name-$suffix.png"))
                }
            }
        }
    }

    private data class Case(val name: String, val width: Int, val height: Int, val scale: Float)
}
