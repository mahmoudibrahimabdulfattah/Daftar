package com.mk.daftar.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.backup.BackupPasswordProblem
import com.mk.daftar.core.designsystem.component.DaftarFieldKind
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarPinBadge
import com.mk.daftar.core.designsystem.component.DaftarTextField
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.cloud.AutomaticBackupError
import com.mk.daftar.core.navigation.LocalNavigator
import com.mk.daftar.core.ui.mvi.CollectEffects
import com.mk.daftar.feature.settings.AutoBackupSetupEffect
import com.mk.daftar.feature.settings.AutoBackupSetupIntent
import com.mk.daftar.feature.settings.AutoBackupSetupUiState
import com.mk.daftar.feature.settings.AutoBackupSetupViewModel
import com.mk.daftar.feature.settings.AutoSetupStage
import com.mk.daftar.feature.settings.resources.Res
import com.mk.daftar.feature.settings.resources.autosetup_change_title
import com.mk.daftar.feature.settings.resources.autosetup_confirm_label
import com.mk.daftar.feature.settings.resources.autosetup_confirm_mismatch
import com.mk.daftar.feature.settings.resources.autosetup_continue
import com.mk.daftar.feature.settings.resources.autosetup_done
import com.mk.daftar.feature.settings.resources.autosetup_done_body
import com.mk.daftar.feature.settings.resources.autosetup_done_heading
import com.mk.daftar.feature.settings.resources.autosetup_error_failed
import com.mk.daftar.feature.settings.resources.autosetup_error_hardware
import com.mk.daftar.feature.settings.resources.autosetup_error_locked
import com.mk.daftar.feature.settings.resources.autosetup_error_memory
import com.mk.daftar.feature.settings.resources.autosetup_error_not_signed_in
import com.mk.daftar.feature.settings.resources.autosetup_error_throttled
import com.mk.daftar.feature.settings.resources.autosetup_existing
import com.mk.daftar.feature.settings.resources.autosetup_existing_auto
import com.mk.daftar.feature.settings.resources.autosetup_intro
import com.mk.daftar.feature.settings.resources.autosetup_password_hint
import com.mk.daftar.feature.settings.resources.autosetup_password_invalid
import com.mk.daftar.feature.settings.resources.autosetup_password_label
import com.mk.daftar.feature.settings.resources.autosetup_password_long
import com.mk.daftar.feature.settings.resources.autosetup_password_short
import com.mk.daftar.feature.settings.resources.autosetup_password_warning
import com.mk.daftar.feature.settings.resources.autosetup_pin_heading
import com.mk.daftar.feature.settings.resources.autosetup_pin_label
import com.mk.daftar.feature.settings.resources.autosetup_replace
import com.mk.daftar.feature.settings.resources.autosetup_setup_title
import com.mk.daftar.feature.settings.resources.autosetup_working
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** Setting or changing the automatic backup password. Leaving the screen drops every draft with the view model. */
@Composable
fun AutoBackupSetupScreen(changePassword: Boolean, modifier: Modifier = Modifier) {
    val navigator = LocalNavigator.current
    val viewModel: AutoBackupSetupViewModel = koinViewModel(parameters = { parametersOf(changePassword) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            AutoBackupSetupEffect.Close -> navigator.goBack()
        }
    }
    AutoBackupSetupContent(state = state, onIntent = viewModel::onIntent, modifier = modifier)
}

@Composable
fun AutoBackupSetupContent(
    state: AutoBackupSetupUiState,
    onIntent: (AutoBackupSetupIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    SettingsPage(
        title = stringResource(
            if (state.changePassword) Res.string.autosetup_change_title else Res.string.autosetup_setup_title,
        ),
        modifier = if (state.stage == AutoSetupStage.PIN) {
            modifier.pinHardwareKeys(
                onDigit = { onIntent(AutoBackupSetupIntent.Digit(it)) },
                onErase = { onIntent(AutoBackupSetupIntent.Erase) },
                onSubmit = { onIntent(AutoBackupSetupIntent.Submit) },
            )
        } else {
            modifier
        },
        onBack = if (state.stage == AutoSetupStage.WORKING) null else ({ onIntent(AutoBackupSetupIntent.Back) }),
    ) {
        when (state.stage) {
            AutoSetupStage.FORM -> FormStep(state, onIntent)
            AutoSetupStage.PIN -> PinStep(state, onIntent)
            AutoSetupStage.WORKING -> WorkingStep()
            AutoSetupStage.DONE -> DoneStep(onIntent)
        }
    }
}

@Composable
private fun FormStep(state: AutoBackupSetupUiState, onIntent: (AutoBackupSetupIntent) -> Unit) {
    val colors = DaftarTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        Text(
            text = stringResource(Res.string.autosetup_intro),
            style = DaftarTheme.typography.supportingBody,
            color = colors.ink,
        )
        if (state.hasOtherBackups) {
            SettingsNote(
                message = stringResource(Res.string.autosetup_existing),
                tone = DaftarNoteTone.Warning,
                icon = DaftarIcons.Alert,
            )
        }
        if (state.replaced != null) {
            SettingsNote(
                message = stringResource(Res.string.autosetup_existing_auto),
                tone = DaftarNoteTone.Warning,
                icon = DaftarIcons.Alert,
            )
        }
        setupErrorMessage(state.error)?.let {
            SettingsNote(message = it, tone = DaftarNoteTone.Error, icon = DaftarIcons.Alert)
        }
        DaftarTextField(
            value = state.password,
            onValueChange = { onIntent(AutoBackupSetupIntent.PasswordChanged(it)) },
            label = stringResource(Res.string.autosetup_password_label),
            kind = DaftarFieldKind.Password,
            helper = passwordHelper(state),
            invalid = state.showPasswordError,
        )
        DaftarTextField(
            value = state.confirm,
            onValueChange = { onIntent(AutoBackupSetupIntent.ConfirmChanged(it)) },
            label = stringResource(Res.string.autosetup_confirm_label),
            kind = DaftarFieldKind.Password,
            helper = if (state.confirmMismatch) stringResource(Res.string.autosetup_confirm_mismatch) else null,
            invalid = state.confirmMismatch,
        )
        SettingsNote(
            message = stringResource(Res.string.autosetup_password_warning),
            tone = DaftarNoteTone.Warning,
            icon = DaftarIcons.Alert,
        )
        PrimaryButton(
            onClick = { onIntent(AutoBackupSetupIntent.Continue) },
            enabled = state.existing != null,
            fullWidth = true,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                stringResource(
                    if (state.replaced !=
                        null
                    ) {
                        Res.string.autosetup_replace
                    } else {
                        Res.string.autosetup_continue
                    },
                ),
            )
        }
    }
}

@Composable
private fun passwordHelper(state: AutoBackupSetupUiState): String = if (state.showPasswordError) {
    stringResource(
        when (state.passwordProblem) {
            BackupPasswordProblem.TOO_SHORT -> Res.string.autosetup_password_short
            BackupPasswordProblem.TOO_LONG -> Res.string.autosetup_password_long
            BackupPasswordProblem.INVALID_CHARACTERS -> Res.string.autosetup_password_invalid
            null -> Res.string.autosetup_password_hint
        },
    )
} else {
    stringResource(Res.string.autosetup_password_hint)
}

@Composable
private fun PinStep(state: AutoBackupSetupUiState, onIntent: (AutoBackupSetupIntent) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
    ) {
        DaftarPinBadge(DaftarIcons.Pin)
        Text(
            text = stringResource(Res.string.autosetup_pin_heading),
            style = DaftarTheme.typography.screenHeading,
            color = DaftarTheme.colors.ink,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        PinField(
            label = stringResource(Res.string.autosetup_pin_label),
            enteredCount = state.enteredCount,
            enabled = state.pinEnabled,
            invalid = state.error == AutomaticBackupError.WRONG_PIN,
        )
        setupErrorMessage(state.error)?.let {
            SettingsNote(message = it, tone = DaftarNoteTone.Error, icon = DaftarIcons.Alert)
        }
        PinKeypad(
            enabled = state.pinEnabled,
            onDigit = { digit -> onIntent(AutoBackupSetupIntent.Digit('0'.code + digit)) },
            onErase = { onIntent(AutoBackupSetupIntent.Erase) },
        )
        PrimaryButton(
            onClick = { onIntent(AutoBackupSetupIntent.Submit) },
            enabled = state.canSubmitPin,
            fullWidth = true,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.autosetup_continue))
        }
    }
}

@Composable
private fun WorkingStep() {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.md),
    ) {
        CircularProgressIndicator(color = DaftarTheme.colors.primary)
        Text(
            text = stringResource(Res.string.autosetup_working),
            style = DaftarTheme.typography.sectionHeading,
            color = DaftarTheme.colors.ink,
            modifier = Modifier.semantics { heading() },
        )
    }
}

@Composable
private fun DoneStep(onIntent: (AutoBackupSetupIntent) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
    ) {
        Text(
            text = stringResource(Res.string.autosetup_done_heading),
            style = DaftarTheme.typography.screenHeading,
            color = DaftarTheme.colors.ink,
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.autosetup_done_body),
            style = DaftarTheme.typography.supportingBody,
            color = DaftarTheme.colors.muted,
        )
        PrimaryButton(
            onClick = { onIntent(AutoBackupSetupIntent.Close) },
            fullWidth = true,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(Res.string.autosetup_done))
        }
    }
}

@Composable
private fun setupErrorMessage(error: AutomaticBackupError?): String? = when (error) {
    null -> null

    AutomaticBackupError.WRONG_PIN -> pinFailureMessage(com.mk.daftar.feature.settings.SecurityActionFailure.WrongPin)

    AutomaticBackupError.PIN_THROTTLED -> stringResource(Res.string.autosetup_error_throttled)

    AutomaticBackupError.NOT_SIGNED_IN -> stringResource(Res.string.autosetup_error_not_signed_in)

    AutomaticBackupError.HARDWARE_UNAVAILABLE, AutomaticBackupError.UNSUPPORTED ->
        stringResource(Res.string.autosetup_error_hardware)

    AutomaticBackupError.INSUFFICIENT_MEMORY -> stringResource(Res.string.autosetup_error_memory)

    AutomaticBackupError.LOCKED -> stringResource(Res.string.autosetup_error_locked)

    AutomaticBackupError.PASSWORD_INVALID, AutomaticBackupError.FAILED -> stringResource(
        Res.string.autosetup_error_failed,
    )
}
