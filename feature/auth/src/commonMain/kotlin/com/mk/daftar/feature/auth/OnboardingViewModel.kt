package com.mk.daftar.feature.auth

import androidx.lifecycle.viewModelScope
import com.mk.daftar.core.domain.repository.AppLanguage
import com.mk.daftar.core.domain.repository.OnboardingRepository
import com.mk.daftar.core.domain.repository.PreferencesRead
import com.mk.daftar.core.domain.repository.ThemeMode
import com.mk.daftar.core.domain.usecase.ObservePreferencesUseCase
import com.mk.daftar.core.domain.usecase.SetLanguageUseCase
import com.mk.daftar.core.domain.usecase.SetThemeModeUseCase
import com.mk.daftar.core.ui.mvi.MviViewModel
import com.mk.daftar.core.ui.mvi.UiIntent
import com.mk.daftar.core.ui.mvi.UiState
import kotlinx.coroutines.launch

/** Whether the first-launch onboarding stands in front of the empty-device choice. */
enum class OnboardingStatus {
    /** The flag has not been read yet. Nothing is shown, so a stored "done" never flashes the onboarding. */
    Loading,
    Pending,

    /** Completed or skipped, or the store cannot be read: onboarding is never shown on a guess. */
    Done,
}

/** [language] and [theme] are what the preferences store holds, so a choice is shown only once it is committed. */
data class OnboardingUiState(
    val status: OnboardingStatus = OnboardingStatus.Loading,
    val language: AppLanguage = AppLanguage.AR,
    val theme: ThemeMode = ThemeMode.SYSTEM,
) : UiState

sealed interface OnboardingIntent : UiIntent {
    data class SelectLanguage(val language: AppLanguage) : OnboardingIntent

    data class SelectTheme(val mode: ThemeMode) : OnboardingIntent

    /** Finished or skipped: never shown again. */
    data object Complete : OnboardingIntent

    /** A vault exists on this device, so this install is not new, whatever the flag says (an install from before it). */
    data object VaultExists : OnboardingIntent
}

/**
 * First-launch onboarding. It reads only non-sensitive preferences and the done flag, so it works before any vault or
 * PIN exists and never touches vault data. Language and theme are the same preferences Settings changes.
 */
class OnboardingViewModel(
    private val onboarding: OnboardingRepository,
    observePreferences: ObservePreferencesUseCase,
    private val setLanguage: SetLanguageUseCase,
    private val setThemeMode: SetThemeModeUseCase,
) : MviViewModel<OnboardingUiState, OnboardingIntent, Nothing>(OnboardingUiState()) {

    init {
        viewModelScope.launch {
            onboarding.observeDone().collect { done ->
                reduce {
                    // Done is final for this process: a late read never brings the onboarding back.
                    if (status == OnboardingStatus.Done) {
                        this
                    } else {
                        copy(status = if (done == false) OnboardingStatus.Pending else OnboardingStatus.Done)
                    }
                }
            }
        }
        viewModelScope.launch {
            observePreferences().collect { read ->
                if (read is PreferencesRead.Ready) {
                    reduce { copy(language = read.preferences.language, theme = read.preferences.themeMode) }
                }
            }
        }
    }

    override fun onIntent(intent: OnboardingIntent) {
        when (intent) {
            is OnboardingIntent.SelectLanguage -> viewModelScope.launch { setLanguage(intent.language) }
            is OnboardingIntent.SelectTheme -> viewModelScope.launch { setThemeMode(intent.mode) }
            OnboardingIntent.Complete, OnboardingIntent.VaultExists -> markDone()
        }
    }

    private fun markDone() {
        if (currentState.status == OnboardingStatus.Done) return
        reduce { copy(status = OnboardingStatus.Done) }
        // A failed write only means the next launch shows the onboarding once more; nothing else depends on it.
        viewModelScope.launch { onboarding.markDone() }
    }
}
