package com.mk.daftar.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarIcon
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarPinBadge
import com.mk.daftar.core.designsystem.component.DaftarSettingGroup
import com.mk.daftar.core.designsystem.component.DaftarSettingRow
import com.mk.daftar.core.designsystem.component.DaftarSettingTrailing
import com.mk.daftar.core.designsystem.component.DaftarStatusTone
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.core.designsystem.component.OutlineButton
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import com.mk.daftar.core.domain.cloud.AutomaticBackupActivity
import com.mk.daftar.core.domain.cloud.AutomaticBackupSetup
import com.mk.daftar.core.domain.cloud.AutomaticBackupStatus
import com.mk.daftar.core.domain.cloud.CloudAvailability
import com.mk.daftar.core.domain.cloud.CloudBackupRepository
import com.mk.daftar.core.domain.repository.AppLanguage
import com.mk.daftar.core.domain.repository.ThemeMode
import com.mk.daftar.core.domain.repository.UserPreferences
import com.mk.daftar.core.domain.session.PendingRestoreRequest
import com.mk.daftar.core.domain.session.VaultSession
import com.mk.daftar.core.navigation.AboutRoute
import com.mk.daftar.core.navigation.BackupExportRoute
import com.mk.daftar.core.navigation.ChangePinRoute
import com.mk.daftar.core.navigation.CloudRoute
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.navigation.PreferencesRoute
import com.mk.daftar.core.navigation.RecoveryKeyRoute
import com.mk.daftar.core.navigation.TopLevelDestination
import com.mk.daftar.feature.settings.AppBuildInfo
import com.mk.daftar.feature.settings.BiometricAvailability
import com.mk.daftar.feature.settings.BiometricPinSheet
import com.mk.daftar.feature.settings.BiometricSettings
import com.mk.daftar.feature.settings.PreferencesIntent
import com.mk.daftar.feature.settings.PreferencesViewModel
import com.mk.daftar.feature.settings.SecurityActionFailure
import com.mk.daftar.feature.settings.SettingsIntent
import com.mk.daftar.feature.settings.SettingsUiState
import com.mk.daftar.feature.settings.SettingsViewModel
import com.mk.daftar.feature.settings.resources.Res
import com.mk.daftar.feature.settings.resources.bio_enable_action
import com.mk.daftar.feature.settings.resources.bio_sheet_body
import com.mk.daftar.feature.settings.resources.bio_sheet_heading
import com.mk.daftar.feature.settings.resources.settings_about_title
import com.mk.daftar.feature.settings.resources.settings_auto_attention
import com.mk.daftar.feature.settings.resources.settings_auto_uploading
import com.mk.daftar.feature.settings.resources.settings_auto_waiting
import com.mk.daftar.feature.settings.resources.settings_backup_heading
import com.mk.daftar.feature.settings.resources.settings_backup_title
import com.mk.daftar.feature.settings.resources.settings_biometrics_invalidated
import com.mk.daftar.feature.settings.resources.settings_biometrics_not_enrolled
import com.mk.daftar.feature.settings.resources.settings_biometrics_title
import com.mk.daftar.feature.settings.resources.settings_biometrics_unavailable
import com.mk.daftar.feature.settings.resources.settings_cancel
import com.mk.daftar.feature.settings.resources.settings_cloud_title
import com.mk.daftar.feature.settings.resources.settings_footer
import com.mk.daftar.feature.settings.resources.settings_language_title
import com.mk.daftar.feature.settings.resources.settings_pin_change
import com.mk.daftar.feature.settings.resources.settings_pin_title
import com.mk.daftar.feature.settings.resources.settings_privacy_title
import com.mk.daftar.feature.settings.resources.settings_recovery_off
import com.mk.daftar.feature.settings.resources.settings_recovery_on
import com.mk.daftar.feature.settings.resources.settings_recovery_title
import com.mk.daftar.feature.settings.resources.settings_restore_confirm_body
import com.mk.daftar.feature.settings.resources.settings_restore_confirm_note
import com.mk.daftar.feature.settings.resources.settings_restore_confirm_title
import com.mk.daftar.feature.settings.resources.settings_restore_save_first
import com.mk.daftar.feature.settings.resources.settings_restore_title
import com.mk.daftar.feature.settings.resources.settings_restore_without_saving
import com.mk.daftar.feature.settings.resources.settings_section_about
import com.mk.daftar.feature.settings.resources.settings_section_appearance
import com.mk.daftar.feature.settings.resources.settings_section_security
import com.mk.daftar.feature.settings.resources.settings_theme_title
import com.mk.daftar.feature.settings.resources.settings_timeout_title
import com.mk.daftar.feature.settings.resources.settings_title
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Settings tab. It reads the security state and the preferences, and turns biometrics on or off. Every change waits
 * for the security layer or the preference store to commit it. Rows that open another screen go through the navigator.
 */
@Composable
fun SettingsScreen(modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: SettingsViewModel = koinViewModel()
    val preferences: PreferencesViewModel = koinViewModel()
    val automatic: AutomaticBackup = koinInject()
    val autoBackup by automatic.status.collectAsStateWithLifecycle()
    val state by viewModel.state.collectAsStateWithLifecycle()
    val appInfo: AppBuildInfo = koinInject()
    val cloud: CloudBackupRepository = koinInject()
    val uriHandler = LocalUriHandler.current
    val pendingRestore: PendingRestoreRequest = koinInject()
    val session: VaultSession = koinInject()
    val scope = rememberCoroutineScope()
    // Device settings may have changed biometric enrollment while the app was away: read the platform again.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onIntent(SettingsIntent.Refresh) }
    SettingsContent(
        state = state,
        appInfo = appInfo,
        onIntent = viewModel::onIntent,
        onChangePin = { navigator.goTo(ChangePinRoute) },
        onOpenRecoveryKey = { navigator.goTo(RecoveryKeyRoute) },
        onOpenPreferences = { navigator.goTo(PreferencesRoute) },
        onOpenAbout = { navigator.goTo(AboutRoute) },
        onOpenPrivacy = { uriHandler.openUri(PRIVACY_POLICY_URL) },
        onOpenExport = { navigator.goTo(BackupExportRoute) },
        // The lock opens the restore screen: the request is read by the gate once the session is locked.
        onRestoreWithoutSaving = {
            pendingRestore.request()
            scope.launch { session.lock() }
        },
        cloudOffered = cloud.availability == CloudAvailability.AVAILABLE,
        onOpenCloud = { navigator.goTo(CloudRoute) },
        onSelectTheme = { preferences.onIntent(PreferencesIntent.SelectTheme(it)) },
        onSelectLanguage = { preferences.onIntent(PreferencesIntent.SelectLanguage(it)) },
        autoBackup = autoBackup,
        modifier = modifier,
    )
}

/** The stateless Settings page. Screenshots render it with fake state; the route passes the navigation actions. */
@Composable
fun SettingsContent(
    state: SettingsUiState,
    appInfo: AppBuildInfo,
    onIntent: (SettingsIntent) -> Unit,
    onChangePin: () -> Unit,
    onOpenPreferences: () -> Unit,
    onOpenRecoveryKey: () -> Unit = {},
    onOpenAbout: () -> Unit,
    onOpenPrivacy: () -> Unit,
    onOpenExport: () -> Unit,
    onRestoreWithoutSaving: () -> Unit = {},
    cloudOffered: Boolean = false,
    autoBackup: AutomaticBackupStatus? = null,
    onOpenCloud: () -> Unit = {},
    onSelectTheme: (ThemeMode) -> Unit = {},
    onSelectLanguage: (AppLanguage) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val prefs = state.preferences ?: UserPreferences()
    var confirmingRestore by remember { mutableStateOf(false) }
    SettingsPage(
        title = stringResource(Res.string.settings_title),
        modifier = modifier,
        rootDestination = TopLevelDestination.SETTINGS,
    ) {
        GroupLabel(stringResource(Res.string.settings_section_security))
        DaftarSettingGroup {
            DaftarSettingRow(
                title = stringResource(Res.string.settings_pin_title),
                leadingIcon = DaftarIcons.Pin,
                trailing = DaftarSettingTrailing.Link(stringResource(Res.string.settings_pin_change), onChangePin),
            )
            BiometricsRow(state = state, onIntent = onIntent)
            DaftarSettingRow(
                title = stringResource(Res.string.settings_recovery_title),
                leadingIcon = DaftarIcons.Key,
                trailing = DaftarSettingTrailing.Tag(
                    label = stringResource(
                        if (state.recoveryActive == true) {
                            Res.string.settings_recovery_on
                        } else {
                            Res.string.settings_recovery_off
                        },
                    ),
                    tone = if (state.recoveryActive == true) DaftarStatusTone.Positive else DaftarStatusTone.Warning,
                    onClick = onOpenRecoveryKey,
                ),
            )
            DaftarSettingRow(
                title = stringResource(Res.string.settings_timeout_title),
                leadingIcon = DaftarIcons.Hourglass,
                showDivider = false,
                trailing = DaftarSettingTrailing.Link(timeoutLabel(prefs.inactivityTimeout), onOpenPreferences),
            )
        }

        GroupLabel(stringResource(Res.string.settings_section_appearance))
        DaftarSettingGroup {
            val themes = listOf(ThemeMode.LIGHT, ThemeMode.SYSTEM, ThemeMode.DARK)
            DaftarSettingRow(
                title = stringResource(Res.string.settings_theme_title),
                leadingIcon = DaftarIcons.ThemeAuto,
                trailing = DaftarSettingTrailing.Segmented(
                    options = themes.map { themeLabel(it) },
                    selectedIndex = themes.indexOf(prefs.themeMode),
                    onSelect = { onSelectTheme(themes[it]) },
                    icons = listOf(DaftarIcons.Sun, DaftarIcons.ThemeAuto, DaftarIcons.Moon),
                ),
            )
            val languages = AppLanguage.entries
            DaftarSettingRow(
                title = stringResource(Res.string.settings_language_title),
                leadingIcon = DaftarIcons.Globe,
                showDivider = false,
                trailing = DaftarSettingTrailing.Segmented(
                    options = languages.map { languageShortLabel(it) },
                    selectedIndex = languages.indexOf(prefs.language),
                    onSelect = { onSelectLanguage(languages[it]) },
                ),
            )
        }

        GroupLabel(stringResource(Res.string.settings_backup_heading))
        DaftarSettingGroup {
            if (cloudOffered) {
                DaftarSettingRow(
                    title = stringResource(Res.string.settings_cloud_title),
                    leadingIcon = DaftarIcons.CloudUp,
                    trailing = autoBackupTag(autoBackup, onOpenCloud),
                )
            }
            DaftarSettingRow(
                title = stringResource(Res.string.settings_backup_title),
                leadingIcon = DaftarIcons.Export,
                trailing = DaftarSettingTrailing.Chevron(onOpenExport),
            )
            DaftarSettingRow(
                title = stringResource(Res.string.settings_restore_title),
                leadingIcon = DaftarIcons.Import,
                showDivider = false,
                trailing = DaftarSettingTrailing.Chevron { confirmingRestore = true },
            )
        }

        GroupLabel(stringResource(Res.string.settings_section_about))
        DaftarSettingGroup {
            DaftarSettingRow(
                title = stringResource(Res.string.settings_about_title),
                leadingIcon = DaftarIcons.Info,
                trailing = DaftarSettingTrailing.Link("\u2066${appInfo.versionName}\u2069", onOpenAbout),
            )
            DaftarSettingRow(
                title = stringResource(Res.string.settings_privacy_title),
                leadingIcon = DaftarIcons.Shield,
                showDivider = false,
                trailing = DaftarSettingTrailing.Chevron(onOpenPrivacy),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = DaftarSpacing.sm),
            horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DaftarIcon(DaftarIcons.Lock, contentDescription = null, tint = DaftarTheme.colors.muted, size = 16.dp)
            Text(
                text = stringResource(Res.string.settings_footer),
                style = DaftarTheme.typography.fineText,
                color = DaftarTheme.colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false),
            )
        }
    }
    state.biometricSheet?.let { sheet -> BiometricPinSheetContent(sheet = sheet, onIntent = onIntent) }
    if (confirmingRestore) {
        RestoreConfirmationSheet(
            onSaveFirst = {
                confirmingRestore = false
                onOpenExport()
            },
            onRestore = {
                confirmingRestore = false
                onRestoreWithoutSaving()
            },
            onDismiss = { confirmingRestore = false },
        )
    }
}

/** Restoring replaces everything, so it is confirmed first. Saving a backup is the primary, safe choice. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RestoreConfirmationSheet(onSaveFirst: () -> Unit, onRestore: () -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DaftarSpacing.md),
            verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        ) {
            Text(
                text = stringResource(Res.string.settings_restore_confirm_title),
                style = DaftarTheme.typography.sectionHeading,
                color = DaftarTheme.colors.ink,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.settings_restore_confirm_body),
                style = DaftarTheme.typography.supportingBody,
                color = DaftarTheme.colors.muted,
            )
            Text(
                text = stringResource(Res.string.settings_restore_confirm_note),
                style = DaftarTheme.typography.fineText,
                color = DaftarTheme.colors.muted,
            )
            PrimaryButton(onClick = onSaveFirst, fullWidth = true, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.settings_restore_save_first))
            }
            OutlineButton(onClick = onRestore, fullWidth = true, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.settings_restore_without_saving))
            }
            DaftarTextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(Res.string.settings_cancel))
            }
            Spacer(Modifier.height(DaftarSpacing.xxl))
        }
    }
}

/**
 * The biometric switch and what the platform says about it. A switch that cannot be turned on says why, in one muted
 * line under the row. Turning it off needs no prompt and is always allowed.
 */
@Composable
private fun BiometricsRow(state: SettingsUiState, onIntent: (SettingsIntent) -> Unit) {
    val settings: BiometricSettings? = state.biometric
    val switchEnabled = settings != null && !state.biometricBusy && (settings.enabled || settings.canEnable)
    val note = settings?.availability?.let { availabilityMessage(it) }
        ?: state.biometricFailure?.let { biometricFailureMessage(it) }
    Column {
        DaftarSettingRow(
            title = stringResource(Res.string.settings_biometrics_title),
            leadingIcon = DaftarIcons.Fingerprint,
            showDivider = note == null,
            trailing = DaftarSettingTrailing.Switch(
                checked = settings?.enabled == true,
                onCheckedChange = { enabled -> onIntent(SettingsIntent.SetBiometricEnabled(enabled)) },
                label = stringResource(Res.string.settings_biometrics_title),
                enabled = switchEnabled,
            ),
        )
        if (note != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = DaftarSpacing.xs),
                horizontalArrangement = Arrangement.spacedBy(DaftarSpacing.xs),
                verticalAlignment = Alignment.Top,
            ) {
                DaftarIcon(DaftarIcons.Alert, contentDescription = null, tint = DaftarTheme.colors.muted, size = 16.dp)
                Text(note, style = DaftarTheme.typography.fineText, color = DaftarTheme.colors.muted)
            }
            HorizontalDivider(color = DaftarTheme.colors.line, thickness = 1.dp)
        }
    }
}

@Composable
private fun availabilityMessage(availability: BiometricAvailability): String? = when (availability) {
    BiometricAvailability.Ready -> null
    BiometricAvailability.NotEnrolled -> stringResource(Res.string.settings_biometrics_not_enrolled)
    BiometricAvailability.Unavailable -> stringResource(Res.string.settings_biometrics_unavailable)
    BiometricAvailability.Invalidated -> stringResource(Res.string.settings_biometrics_invalidated)
}

/** The PIN prompt that precedes the platform biometric prompt. It is a sheet: the Settings list stays behind it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BiometricPinSheetContent(sheet: BiometricPinSheet, onIntent: (SettingsIntent) -> Unit) {
    // Fully open from the start: the keypad and the action must all show without a swipe.
    ModalBottomSheet(
        onDismissRequest = { onIntent(SettingsIntent.DismissBiometricSheet) },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = DaftarSpacing.md),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
        ) {
            DaftarPinBadge(DaftarIcons.Fingerprint)
            Text(
                text = stringResource(Res.string.bio_sheet_heading),
                style = DaftarTheme.typography.screenHeading,
                color = DaftarTheme.colors.ink,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().semantics { heading() },
            )
            Text(
                text = stringResource(Res.string.bio_sheet_body),
                style = DaftarTheme.typography.supportingBody,
                color = DaftarTheme.colors.muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            PinField(
                label = stringResource(Res.string.settings_pin_title),
                enteredCount = sheet.enteredCount,
                enabled = sheet.inputEnabled,
                invalid = sheet.failure == SecurityActionFailure.WrongPin,
            )
            pinFailureMessage(sheet.failure)?.let { message ->
                SettingsNote(message = message, tone = DaftarNoteTone.Error, icon = DaftarIcons.Alert)
            }
            sheet.retrySeconds?.let { seconds ->
                SettingsNote(message = backoffMessage(seconds), icon = DaftarIcons.Clock)
            }
            PinKeypad(
                enabled = sheet.inputEnabled,
                onDigit = { digit -> onIntent(SettingsIntent.Digit('0'.code + digit)) },
                onErase = { onIntent(SettingsIntent.Erase) },
            )
            PrimaryButton(
                onClick = { onIntent(SettingsIntent.Submit) },
                enabled = sheet.submitEnabled,
                loading = sheet.busy,
                fullWidth = true,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.bio_enable_action))
            }
            DaftarTextButton(
                onClick = { onIntent(SettingsIntent.DismissBiometricSheet) },
                enabled = !sheet.busy,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(Res.string.settings_cancel))
            }
            Spacer(Modifier.height(DaftarSpacing.xxl))
        }
    }
}

private val CAIRO: TimeZone = TimeZone.of("Africa/Cairo")

/** The Google auto backup row's status: the last upload (time today, day and month before), or what it waits for. */
@Composable
private fun autoBackupTag(status: AutomaticBackupStatus?, onOpen: () -> Unit): DaftarSettingTrailing {
    val last = status?.lastUploadedAtMillis
    val label: String?
    var tone = DaftarStatusTone.Positive
    when {
        status == null -> label = null

        status.setup == AutomaticBackupSetup.NEEDS_SETUP -> {
            label = stringResource(Res.string.settings_recovery_off)
            tone = DaftarStatusTone.Warning
        }

        status.setup != AutomaticBackupSetup.ENROLLED -> label = null

        else -> when (status.activity) {
            AutomaticBackupActivity.IDLE -> {
                label = last?.let { uploadStamp(it) }
                if (status.changesPending) tone = DaftarStatusTone.Warning
            }

            AutomaticBackupActivity.PREPARING, AutomaticBackupActivity.UPLOADING ->
                label = stringResource(Res.string.settings_auto_uploading)

            AutomaticBackupActivity.WAITING_FOR_CONNECTION, AutomaticBackupActivity.QUOTA_DELAY -> {
                label = stringResource(Res.string.settings_auto_waiting)
                tone = DaftarStatusTone.Warning
            }

            else -> {
                label = stringResource(Res.string.settings_auto_attention)
                tone = DaftarStatusTone.Warning
            }
        }
    }
    return if (label == null) {
        DaftarSettingTrailing.Chevron(onOpen)
    } else {
        DaftarSettingTrailing.Tag(label, tone, onOpen)
    }
}

/** `14:05` for an upload made today in Cairo, `9/12` for an earlier day; always an LTR isolate. */
private fun uploadStamp(millis: Long): String {
    val local = Instant.fromEpochMilliseconds(millis).toLocalDateTime(CAIRO)
    val today = Clock.System.now().toLocalDateTime(CAIRO).date
    val text = if (local.date == today) {
        "${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
    } else {
        "${local.day}/${local.month.ordinal + 1}"
    }
    return "\u2066$text\u2069"
}
