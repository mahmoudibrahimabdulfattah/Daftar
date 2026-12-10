package com.mk.daftar.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarNotePanel
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarSettingGroup
import com.mk.daftar.core.designsystem.component.DaftarSettingRow
import com.mk.daftar.core.designsystem.component.DaftarSettingTrailing
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.component.actionCursor
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.repository.AppLanguage
import com.mk.daftar.core.domain.repository.InactivityTimeout
import com.mk.daftar.core.domain.repository.ThemeMode
import com.mk.daftar.core.navigation.LeaveRequest
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.feature.settings.PreferenceSheet
import com.mk.daftar.feature.settings.PreferencesIntent
import com.mk.daftar.feature.settings.PreferencesUiState
import com.mk.daftar.feature.settings.PreferencesViewModel
import com.mk.daftar.feature.settings.resources.Res
import com.mk.daftar.feature.settings.resources.prefs_done
import com.mk.daftar.feature.settings.resources.prefs_lock_note
import com.mk.daftar.feature.settings.resources.prefs_numerals_title
import com.mk.daftar.feature.settings.resources.prefs_save_failed_body
import com.mk.daftar.feature.settings.resources.prefs_save_failed_title
import com.mk.daftar.feature.settings.resources.prefs_title
import com.mk.daftar.feature.settings.resources.prefs_unreadable
import com.mk.daftar.feature.settings.resources.settings_language_title
import com.mk.daftar.feature.settings.resources.settings_theme_title
import com.mk.daftar.feature.settings.resources.settings_timeout_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/**
 * Theme, language and the inactivity timeout. Choices apply through the committed preference: the screen shows what the
 * store has accepted, and a failed write keeps the previous value. Done only returns.
 */
@Composable
fun PreferencesScreen(modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: PreferencesViewModel = koinViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    PreferencesContent(
        state = state,
        onIntent = viewModel::onIntent,
        onBack = { navigator.requestLeave(LeaveRequest.Back) },
        modifier = modifier,
    )
}

/** The stateless preferences page. Its sheets are part of the page, so a screenshot can show each one. */
@Composable
fun PreferencesContent(
    state: PreferencesUiState,
    onIntent: (PreferencesIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val prefs = state.shown
    SettingsPage(title = stringResource(Res.string.prefs_title), modifier = modifier, onBack = onBack) {
        if (state.unreadable) {
            SettingsNote(message = stringResource(Res.string.prefs_unreadable))
        }
        DaftarSettingGroup {
            val themes = listOf(ThemeMode.LIGHT, ThemeMode.SYSTEM, ThemeMode.DARK)
            DaftarSettingRow(
                title = stringResource(Res.string.settings_theme_title),
                leadingIcon = DaftarIcons.ThemeAuto,
                trailing = DaftarSettingTrailing.Segmented(
                    options = themes.map { themeLabel(it) },
                    selectedIndex = themes.indexOf(prefs.themeMode),
                    onSelect = { onIntent(PreferencesIntent.SelectTheme(themes[it])) },
                    icons = listOf(DaftarIcons.Sun, DaftarIcons.ThemeAuto, DaftarIcons.Moon),
                ),
            )
            val languages = AppLanguage.entries
            DaftarSettingRow(
                title = stringResource(Res.string.settings_language_title),
                leadingIcon = DaftarIcons.Globe,
                trailing = DaftarSettingTrailing.Segmented(
                    options = languages.map { languageLabel(it) },
                    selectedIndex = languages.indexOf(prefs.language),
                    onSelect = { onIntent(PreferencesIntent.SelectLanguage(languages[it])) },
                    fullWidth = true,
                ),
            )
            val timeouts = InactivityTimeout.entries
            DaftarSettingRow(
                title = stringResource(Res.string.settings_timeout_title),
                leadingIcon = DaftarIcons.Hourglass,
                trailing = DaftarSettingTrailing.Segmented(
                    options = timeouts.map { timeoutLabel(it) },
                    selectedIndex = timeouts.indexOf(prefs.inactivityTimeout),
                    onSelect = { onIntent(PreferencesIntent.SelectTimeout(timeouts[it])) },
                    fullWidth = true,
                ),
            )
            DaftarSettingRow(
                title = stringResource(Res.string.prefs_numerals_title),
                leadingIcon = DaftarIcons.Numerals,
                trailing = DaftarSettingTrailing.Value(LTR_SAMPLE),
                showDivider = false,
            )
        }
        SettingsNote(message = stringResource(Res.string.prefs_lock_note), icon = DaftarIcons.DoorLock)

        if (state.saveFailed) {
            DaftarNotePanel(modifier = Modifier.fillMaxWidth(), tone = DaftarNoteTone.Error, icon = DaftarIcons.Alert) {
                Text(
                    text = stringResource(Res.string.prefs_save_failed_title),
                    style = DaftarTheme.typography.noteBody,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(stringResource(Res.string.prefs_save_failed_body), style = DaftarTheme.typography.noteBody)
            }
        }

        Spacer(Modifier.height(DaftarSpacing.xs))
        PrimaryButton(onClick = onBack, fullWidth = true, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.prefs_done))
        }
    }
}

/** A sample figure with the numeral rules applied: ASCII digits, comma grouping, a decimal point, in an LTR isolate. */
private const val LTR_SAMPLE: String = "⁦1,076,212.74 EGP⁩"
