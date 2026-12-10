package com.mk.daftar.feature.settings

import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.backup.BackupPasswordPolicy
import com.mk.daftar.core.backup.BackupPasswordProblem
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import com.mk.daftar.core.domain.cloud.AutomaticBackupError
import com.mk.daftar.core.domain.cloud.CloudBackupRepository
import com.mk.daftar.core.domain.cloud.CloudBackupVersion
import com.mk.daftar.core.security.PinEntryBuffer
import com.mk.daftar.core.ui.mvi.MviViewModel
import com.mk.daftar.core.ui.mvi.UiEffect
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Where the setup is: the password form, the PIN check, the work, or the end. */
enum class AutoSetupStage { FORM, PIN, WORKING, DONE }

data class AutoBackupSetupUiState(
    val changePassword: Boolean = false,
    val stage: AutoSetupStage = AutoSetupStage.FORM,
    val password: String = "",
    val confirm: String = "",
    val submitAttempted: Boolean = false,
    /** Backups already stored for this account, read before setup so nothing is replaced unseen. Null until read. */
    val existing: List<CloudBackupVersion>? = null,
    val enteredCount: Int = 0,
    val error: AutomaticBackupError? = null,
) : UiState {
    val passwordProblem: BackupPasswordProblem?
        get() = if (password.isEmpty()) null else BackupPasswordPolicy.problem(password)

    val showPasswordError: Boolean
        get() = passwordProblem != null && (submitAttempted || passwordProblem != BackupPasswordProblem.TOO_SHORT)

    val confirmMismatch: Boolean
        get() = confirm.isNotEmpty() && confirm != password

    val canContinue: Boolean
        get() = password.isNotEmpty() && passwordProblem == null && confirm == password

    /** The automatic copy that setting up here would replace. Never set when only the password changes. */
    val replaced: CloudBackupVersion?
        get() = if (changePassword) null else existing?.firstOrNull { it.isAutomatic }

    val hasOtherBackups: Boolean
        get() = !changePassword && existing?.isNotEmpty() == true

    val pinEnabled: Boolean
        get() = stage == AutoSetupStage.PIN

    val canSubmitPin: Boolean
        get() = pinEnabled && enteredCount in MIN_PIN_DIGITS..MAX_PIN_DIGITS

    private companion object {
        const val MIN_PIN_DIGITS = 6
        const val MAX_PIN_DIGITS = 16
    }
}

sealed interface AutoBackupSetupIntent : UiIntent {
    data class PasswordChanged(val text: String) : AutoBackupSetupIntent

    data class ConfirmChanged(val text: String) : AutoBackupSetupIntent

    /** The form is complete: ask for the PIN. */
    data object Continue : AutoBackupSetupIntent

    data class Digit(val codePoint: Int) : AutoBackupSetupIntent

    data object Erase : AutoBackupSetupIntent

    data object Submit : AutoBackupSetupIntent

    data object Back : AutoBackupSetupIntent

    data object Close : AutoBackupSetupIntent

    data object PrivacyInvalidated : AutoBackupSetupIntent
}

sealed interface AutoBackupSetupEffect : UiEffect {
    data object Close : AutoBackupSetupEffect
}

/**
 * Sets (or changes) the automatic backup password. The password is typed twice under the same policy as every backup, the
 * account's stored backups are read first so an existing automatic copy is named before it can be replaced, and the
 * current PIN authorizes the enrollment. Digits live in [PinEntryBuffer]; the password leaves state when the work starts.
 */
class AutoBackupSetupViewModel(
    private val automatic: AutomaticBackup,
    private val cloud: CloudBackupRepository,
    private val drafts: SettingsDraftRegistry,
    changePassword: Boolean,
) : MviViewModel<AutoBackupSetupUiState, AutoBackupSetupIntent, AutoBackupSetupEffect>(
    AutoBackupSetupUiState(changePassword = changePassword),
) {
    private val entry = PinEntryBuffer()
    private var work: Job? = null
    private val unregister: () -> Unit = drafts.register { onIntent(AutoBackupSetupIntent.PrivacyInvalidated) }

    init {
        viewModelScope.launch {
            val listed = (cloud.listVersions() as? Outcome.Success)?.data?.all.orEmpty()
            reduce { copy(existing = listed) }
        }
    }

    override fun onIntent(intent: AutoBackupSetupIntent) {
        when (intent) {
            is AutoBackupSetupIntent.PasswordChanged -> reduce { copy(password = intent.text) }
            is AutoBackupSetupIntent.ConfirmChanged -> reduce { copy(confirm = intent.text) }
            AutoBackupSetupIntent.Continue -> continueToPin()
            is AutoBackupSetupIntent.Digit -> digit(intent.codePoint)
            AutoBackupSetupIntent.Erase -> erase()
            AutoBackupSetupIntent.Submit -> submit()
            AutoBackupSetupIntent.Back -> back()
            AutoBackupSetupIntent.Close -> emitEffect(AutoBackupSetupEffect.Close)
            AutoBackupSetupIntent.PrivacyInvalidated -> invalidate()
        }
    }

    override fun onCleared() {
        unregister()
        work?.cancel()
        entry.wipe()
        super.onCleared()
    }

    private fun continueToPin() {
        val state = currentState
        if (state.stage != AutoSetupStage.FORM) return
        if (!state.canContinue) {
            reduce { copy(submitAttempted = true) }
            return
        }
        entry.clear()
        reduce { copy(stage = AutoSetupStage.PIN, enteredCount = 0, error = null) }
    }

    private fun digit(codePoint: Int) {
        if (!currentState.pinEnabled || !entry.append(codePoint)) return
        reduce { copy(enteredCount = entry.size, error = null) }
    }

    private fun erase() {
        if (!currentState.pinEnabled || !entry.erase()) return
        reduce { copy(enteredCount = entry.size) }
    }

    private fun submit() {
        val state = currentState
        if (!state.canSubmitPin) return
        val pin = entry.snapshot() ?: return
        entry.clear()
        val pinBytes = pin.use { it.copyOf() }
        pin.wipe()
        val password = BackupPasswordPolicy.utf8(state.password)
        val replace = state.replaced != null
        reduce { copy(stage = AutoSetupStage.WORKING, password = "", confirm = "", enteredCount = 0, error = null) }
        work = viewModelScope.launch {
            val outcome = if (state.changePassword) {
                automatic.changePassword(pinBytes, password)
            } else {
                automatic.enroll(pinBytes, password, replaceExisting = replace)
            }
            when (outcome) {
                is Outcome.Success -> reduce { copy(stage = AutoSetupStage.DONE) }

                // A wrong PIN or a refused password goes back to the step that can fix it; the password is typed again.
                is Outcome.Failure -> reduce {
                    copy(
                        stage = if (outcome.error == AutomaticBackupError.WRONG_PIN) {
                            AutoSetupStage.PIN
                        } else {
                            AutoSetupStage.FORM
                        },
                        error = outcome.error,
                    )
                }
            }
        }
    }

    private fun back() {
        when (currentState.stage) {
            AutoSetupStage.PIN -> {
                entry.clear()
                reduce { copy(stage = AutoSetupStage.FORM, enteredCount = 0, error = null) }
            }

            AutoSetupStage.FORM, AutoSetupStage.DONE -> emitEffect(AutoBackupSetupEffect.Close)

            AutoSetupStage.WORKING -> Unit
        }
    }

    /** A privacy event drops the PIN and the typed password. Work already running finishes on its own. */
    private fun invalidate() {
        entry.clear()
        if (currentState.stage == AutoSetupStage.WORKING || currentState.stage == AutoSetupStage.DONE) return
        reduce {
            copy(stage = AutoSetupStage.FORM, password = "", confirm = "", enteredCount = 0, submitAttempted = false)
        }
    }
}
