@file:OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)

package com.mk.daftar.feature.settings

import com.mk.daftar.core.backup.BackupPasswordProblem
import com.mk.daftar.core.common.Outcome
import com.mk.daftar.core.domain.cloud.AutomaticBackup
import com.mk.daftar.core.domain.cloud.AutomaticBackupError
import com.mk.daftar.core.domain.cloud.AutomaticBackupStatus
import com.mk.daftar.core.domain.cloud.CloudAccount
import com.mk.daftar.core.domain.cloud.CloudAccountState
import com.mk.daftar.core.domain.cloud.CloudAvailability
import com.mk.daftar.core.domain.cloud.CloudBackupRepository
import com.mk.daftar.core.domain.cloud.CloudBackupVersion
import com.mk.daftar.core.domain.cloud.CloudDownload
import com.mk.daftar.core.domain.cloud.CloudError
import com.mk.daftar.core.domain.cloud.CloudListing
import com.mk.daftar.core.domain.cloud.CloudProvider
import com.mk.daftar.core.domain.cloud.CloudSignInHandoff
import com.mk.daftar.core.domain.cloud.CloudUploadPhase
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private class RecordingAutomaticBackup : AutomaticBackup {
    var outcome: Outcome<Unit, AutomaticBackupError> = Outcome.Success(Unit)
    val enrolls = mutableListOf<Triple<List<Byte>, String, Boolean>>()
    val changes = mutableListOf<String>()
    override val status: StateFlow<AutomaticBackupStatus> = MutableStateFlow(AutomaticBackupStatus())

    override fun start() = Unit

    override suspend fun enroll(
        pin: ByteArray,
        password: ByteArray,
        replaceExisting: Boolean,
    ): Outcome<Unit, AutomaticBackupError> {
        enrolls += Triple(pin.toList(), password.decodeToString(), replaceExisting)
        pin.fill(0)
        password.fill(0)
        return outcome
    }

    override suspend fun changePassword(pin: ByteArray, password: ByteArray): Outcome<Unit, AutomaticBackupError> {
        changes += password.decodeToString()
        pin.fill(0)
        password.fill(0)
        return outcome
    }

    override suspend fun takeOver() = Unit

    override fun offerRestoredPassword(password: ByteArray) = password.fill(0)

    override fun recoveryChanged() = Unit

    override suspend fun disable() = Unit
}

private class ListingRepository(private val listing: CloudListing) : CloudBackupRepository {
    override val availability = CloudAvailability.AVAILABLE
    override val provider = CloudProvider.APPLE
    override val signInHandoff = CloudSignInHandoff.IN_APP
    override val account: Flow<CloudAccount?> = emptyFlow()

    override suspend fun signIn(): Outcome<CloudAccount, CloudError> = Outcome.Failure(CloudError.FAILED)

    override suspend fun signOut() = Unit

    override suspend fun listVersions(): Outcome<CloudListing, CloudError> = Outcome.Success(listing)

    override suspend fun download(version: CloudBackupVersion): Outcome<CloudDownload, CloudError> =
        Outcome.Failure(CloudError.FAILED)

    override suspend fun deleteVersion(version: CloudBackupVersion): Outcome<Unit, CloudError> =
        Outcome.Failure(CloudError.FAILED)

    override suspend fun upload(
        password: ByteArray,
        onPhase: (CloudUploadPhase) -> Unit,
    ): Outcome<CloudBackupVersion, CloudError> = Outcome.Failure(CloudError.FAILED)

    override suspend fun deleteAccount(): Outcome<Unit, CloudError> = Outcome.Failure(CloudError.FAILED)
}

class AutoBackupSetupViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val account = CloudAccount("uid-1", CloudProvider.APPLE)
    private val validPassword = "a long enough password"

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun version(slot: Int) = CloudBackupVersion(slot, "id-$slot", 200, "a".repeat(64), 1_000L + slot)

    private fun listing(manual: List<CloudBackupVersion> = emptyList(), auto: CloudBackupVersion? = null) =
        CloudListing(account, CloudAccountState.ACTIVE, manual, auto)

    private fun rig(
        automatic: RecordingAutomaticBackup = RecordingAutomaticBackup(),
        existing: CloudListing = listing(),
        change: Boolean = false,
    ) = automatic to AutoBackupSetupViewModel(
        automatic = automatic,
        cloud = ListingRepository(existing),
        drafts = SettingsDraftRegistry(),
        changePassword = change,
    )

    private fun AutoBackupSetupViewModel.fill(password: String, confirm: String = password) {
        onIntent(AutoBackupSetupIntent.PasswordChanged(password))
        onIntent(AutoBackupSetupIntent.ConfirmChanged(confirm))
    }

    private fun AutoBackupSetupViewModel.typePin(digits: String) {
        digits.forEach { onIntent(AutoBackupSetupIntent.Digit(it.code)) }
    }

    @Test
    fun aPasswordUnderTwelveCharactersIsRejected() = runTest(dispatcher) {
        val (automatic, vm) = rig()
        advanceUntilIdle()
        vm.fill("short")
        assertEquals(BackupPasswordProblem.TOO_SHORT, vm.state.value.passwordProblem)
        assertFalse(vm.state.value.canContinue)
        vm.onIntent(AutoBackupSetupIntent.Continue)
        assertEquals(AutoSetupStage.FORM, vm.state.value.stage)
        assertTrue(vm.state.value.showPasswordError)
        assertTrue(automatic.enrolls.isEmpty())
    }

    @Test
    fun aMismatchedConfirmationIsRejected() = runTest(dispatcher) {
        val (_, vm) = rig()
        advanceUntilIdle()
        vm.fill(validPassword, confirm = "a different password")
        assertTrue(vm.state.value.confirmMismatch)
        assertFalse(vm.state.value.canContinue)
        vm.onIntent(AutoBackupSetupIntent.Continue)
        assertEquals(AutoSetupStage.FORM, vm.state.value.stage)
    }

    @Test
    fun aWrongPinReturnsToThePinStepAndEnrollsNothing() = runTest(dispatcher) {
        val automatic = RecordingAutomaticBackup().apply {
            outcome = Outcome.Failure(AutomaticBackupError.WRONG_PIN)
        }
        val (_, vm) = rig(automatic)
        advanceUntilIdle()
        vm.fill(validPassword)
        vm.onIntent(AutoBackupSetupIntent.Continue)
        vm.typePin("123456")
        vm.onIntent(AutoBackupSetupIntent.Submit)
        advanceUntilIdle()
        assertEquals(AutoSetupStage.PIN, vm.state.value.stage)
        assertEquals(AutomaticBackupError.WRONG_PIN, vm.state.value.error)
        assertEquals(0, vm.state.value.enteredCount)
        assertEquals("", vm.state.value.password)
    }

    @Test
    fun existingBackupsShowTheWarningAndAnAutomaticCopyIsReplacedOnlyKnowingly() = runTest(dispatcher) {
        val (none, plain) = rig()
        advanceUntilIdle()
        assertFalse(plain.state.value.hasOtherBackups)
        assertNull(plain.state.value.replaced)
        assertTrue(none.enrolls.isEmpty())

        val (automatic, vm) = rig(existing = listing(manual = listOf(version(0)), auto = version(3)))
        advanceUntilIdle()
        assertTrue(vm.state.value.hasOtherBackups)
        assertEquals(3, vm.state.value.replaced?.slot)

        vm.fill(validPassword)
        vm.onIntent(AutoBackupSetupIntent.Continue)
        vm.typePin("123456")
        vm.onIntent(AutoBackupSetupIntent.Submit)
        advanceUntilIdle()
        assertTrue(automatic.enrolls.single().third)
    }

    @Test
    fun successEnrollsTheEngineWithThePinAndPasswordAndClearsTheDraft() = runTest(dispatcher) {
        val (automatic, vm) = rig()
        advanceUntilIdle()
        vm.fill(validPassword)
        vm.onIntent(AutoBackupSetupIntent.Continue)
        assertEquals(AutoSetupStage.PIN, vm.state.value.stage)
        vm.typePin("123456")
        vm.onIntent(AutoBackupSetupIntent.Submit)
        advanceUntilIdle()

        val (pin, password, replace) = automatic.enrolls.single()
        assertContentEquals("123456".encodeToByteArray().toList(), pin)
        assertEquals(validPassword, password)
        assertFalse(replace)
        assertEquals(AutoSetupStage.DONE, vm.state.value.stage)
        assertEquals("", vm.state.value.password)
        assertEquals("", vm.state.value.confirm)
    }

    @Test
    fun changingThePasswordUsesTheChangePathAndNeverOffersAReplaceChoice() = runTest(dispatcher) {
        val (automatic, vm) = rig(existing = listing(auto = version(3)), change = true)
        advanceUntilIdle()
        assertNull(vm.state.value.replaced)
        vm.fill(validPassword)
        vm.onIntent(AutoBackupSetupIntent.Continue)
        vm.typePin("123456")
        vm.onIntent(AutoBackupSetupIntent.Submit)
        advanceUntilIdle()
        assertEquals(listOf(validPassword), automatic.changes)
        assertTrue(automatic.enrolls.isEmpty())
    }
}
