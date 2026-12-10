@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.mk.daftar.feature.auth

import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.repository.AppLanguage
import com.mk.daftar.core.domain.repository.InactivityTimeout
import com.mk.daftar.core.domain.repository.OnboardingRepository
import com.mk.daftar.core.domain.repository.PreferencesRead
import com.mk.daftar.core.domain.repository.ThemeMode
import com.mk.daftar.core.domain.repository.UserPreferences
import com.mk.daftar.core.domain.repository.UserPreferencesRepository
import com.mk.daftar.core.domain.storage.StorageError
import com.mk.daftar.core.domain.usecase.ObservePreferencesUseCase
import com.mk.daftar.core.domain.usecase.SetLanguageUseCase
import com.mk.daftar.core.domain.usecase.SetThemeModeUseCase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private class FakeOnboarding(initial: Boolean?) : OnboardingRepository {
    val done = MutableStateFlow(initial)
    var marks = 0

    override fun observeDone(): Flow<Boolean?> = done

    override suspend fun markDone(): Outcome<Unit, StorageError> {
        marks++
        done.value = true
        return Outcome.Success(Unit)
    }
}

private class FakePrefs : UserPreferencesRepository {
    val state = MutableStateFlow<PreferencesRead>(PreferencesRead.Ready(UserPreferences(), false))

    private fun change(update: UserPreferences.() -> UserPreferences): Outcome<Unit, StorageError> {
        state.value = PreferencesRead.Ready((state.value as PreferencesRead.Ready).preferences.update(), false)
        return Outcome.Success(Unit)
    }

    override fun observe(): Flow<PreferencesRead> = state

    override suspend fun setThemeMode(mode: ThemeMode) = change { copy(themeMode = mode) }

    override suspend fun setLanguage(language: AppLanguage) = change { copy(language = language) }

    override suspend fun setInactivityTimeout(timeout: InactivityTimeout) = change { this }

    override suspend fun setBiometricEnabled(enabled: Boolean) = change { this }
}

class OnboardingViewModelTest {
    @BeforeTest
    fun setUp() = Dispatchers.setMain(StandardTestDispatcher())

    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun TestScope.viewModel(onboarding: FakeOnboarding, prefs: FakePrefs = FakePrefs()): OnboardingViewModel =
        OnboardingViewModel(
            onboarding,
            ObservePreferencesUseCase(prefs),
            SetLanguageUseCase(prefs),
            SetThemeModeUseCase(prefs),
        )
            .also { runCurrent() }

    @Test
    fun aFreshInstallShowsTheOnboarding() = runTest {
        assertEquals(OnboardingStatus.Pending, viewModel(FakeOnboarding(initial = false)).state.value.status)
    }

    @Test
    fun aCompletedOnboardingIsNeverShownAgain() = runTest {
        assertEquals(OnboardingStatus.Done, viewModel(FakeOnboarding(initial = true)).state.value.status)
    }

    @Test
    fun anUnreadableStoreNeverShowsItOnAGuess() = runTest {
        assertEquals(OnboardingStatus.Done, viewModel(FakeOnboarding(initial = null)).state.value.status)
    }

    @Test
    fun theFlagIsLoadingUntilItIsRead() = runTest {
        val model = OnboardingViewModel(
            FakeOnboarding(false),
            ObservePreferencesUseCase(FakePrefs()),
            SetLanguageUseCase(FakePrefs()),
            SetThemeModeUseCase(FakePrefs()),
        )
        assertEquals(OnboardingStatus.Loading, model.state.value.status)
    }

    @Test
    fun skippingOrFinishingStoresTheFlagOnce() = runTest {
        val repository = FakeOnboarding(initial = false)
        val model = viewModel(repository)
        model.onIntent(OnboardingIntent.Complete)
        model.onIntent(OnboardingIntent.Complete)
        runCurrent()
        assertEquals(OnboardingStatus.Done, model.state.value.status)
        assertEquals(1, repository.marks)
        // A new process reads the stored flag and does not show it again.
        assertEquals(OnboardingStatus.Done, viewModel(repository).state.value.status)
    }

    @Test
    fun anExistingVaultMarksTheOnboardingDone() = runTest {
        val repository = FakeOnboarding(initial = false)
        val model = viewModel(repository)
        model.onIntent(OnboardingIntent.VaultExists)
        runCurrent()
        assertEquals(OnboardingStatus.Done, model.state.value.status)
        assertEquals(true, repository.done.value)
    }

    @Test
    fun languageAndThemeApplyThroughThePreferences() = runTest {
        val prefs = FakePrefs()
        val model = viewModel(FakeOnboarding(initial = false), prefs)
        model.onIntent(OnboardingIntent.SelectLanguage(AppLanguage.EN))
        model.onIntent(OnboardingIntent.SelectTheme(ThemeMode.DARK))
        runCurrent()
        assertEquals(AppLanguage.EN, (prefs.state.value as PreferencesRead.Ready).preferences.language)
        assertEquals(ThemeMode.DARK, (prefs.state.value as PreferencesRead.Ready).preferences.themeMode)
        assertEquals(AppLanguage.EN, model.state.value.language)
        assertEquals(ThemeMode.DARK, model.state.value.theme)
    }
}
