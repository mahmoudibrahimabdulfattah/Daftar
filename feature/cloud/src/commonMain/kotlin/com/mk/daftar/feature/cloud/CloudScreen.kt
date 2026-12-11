package com.mk.daftar.feature.cloud

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mk.daftar.core.designsystem.component.DaftarConfirmationContent
import com.mk.daftar.core.designsystem.component.DaftarNotePanel
import com.mk.daftar.core.designsystem.component.DaftarNoteTone
import com.mk.daftar.core.designsystem.component.DaftarSettingGroup
import com.mk.daftar.core.designsystem.component.DaftarSettingRow
import com.mk.daftar.core.designsystem.component.DaftarSettingTrailing
import com.mk.daftar.core.designsystem.component.DaftarStatusTag
import com.mk.daftar.core.designsystem.component.DaftarTextButton
import com.mk.daftar.core.designsystem.component.DaftarTopBar
import com.mk.daftar.core.designsystem.component.OutlineButton
import com.mk.daftar.core.designsystem.component.PrimaryButton
import com.mk.daftar.core.designsystem.icon.DaftarIcons
import com.mk.daftar.core.designsystem.resources.Res as DesignRes
import com.mk.daftar.core.designsystem.resources.btn_back
import com.mk.daftar.core.designsystem.theme.DaftarSpacing
import com.mk.daftar.core.designsystem.theme.DaftarTheme
import com.mk.daftar.core.domain.cloud.AutomaticBackupActivity
import com.mk.daftar.core.domain.cloud.AutomaticBackupSetup
import com.mk.daftar.core.domain.cloud.AutomaticBackupStatus
import com.mk.daftar.core.domain.cloud.CloudAccountState
import com.mk.daftar.core.domain.cloud.CloudBackupVersion
import com.mk.daftar.core.domain.cloud.CloudDownload
import com.mk.daftar.core.domain.cloud.CloudError
import com.mk.daftar.core.domain.cloud.CloudProvider
import com.mk.daftar.core.domain.cloud.CloudSignInHandoff
import com.mk.daftar.core.ui.mvi.CollectEffects
import com.mk.daftar.core.ui.resources.Res as UiRes
import com.mk.daftar.core.ui.resources.freshness_date_year
import com.mk.daftar.core.ui.resources.freshness_months
import com.mk.daftar.core.ui.resources.freshness_stamp
import com.mk.daftar.core.ui.shell.ShellScreen
import com.mk.daftar.core.ui.shell.pageScroll
import com.mk.daftar.feature.cloud.resources.Res
import com.mk.daftar.feature.cloud.resources.cloud_ago_days
import com.mk.daftar.feature.cloud.resources.cloud_ago_today
import com.mk.daftar.feature.cloud.resources.cloud_ago_yesterday
import com.mk.daftar.feature.cloud.resources.cloud_auto_change_password
import com.mk.daftar.feature.cloud.resources.cloud_auto_failed
import com.mk.daftar.feature.cloud.resources.cloud_auto_last
import com.mk.daftar.feature.cloud.resources.cloud_auto_last_pending
import com.mk.daftar.feature.cloud.resources.cloud_auto_needs_setup
import com.mk.daftar.feature.cloud.resources.cloud_auto_offline
import com.mk.daftar.feature.cloud.resources.cloud_auto_on
import com.mk.daftar.feature.cloud.resources.cloud_auto_other_writer
import com.mk.daftar.feature.cloud.resources.cloud_auto_oversize
import com.mk.daftar.feature.cloud.resources.cloud_auto_preparing
import com.mk.daftar.feature.cloud.resources.cloud_auto_quota
import com.mk.daftar.feature.cloud.resources.cloud_auto_setup
import com.mk.daftar.feature.cloud.resources.cloud_auto_sign_in
import com.mk.daftar.feature.cloud.resources.cloud_auto_tag
import com.mk.daftar.feature.cloud.resources.cloud_auto_take_over
import com.mk.daftar.feature.cloud.resources.cloud_auto_title
import com.mk.daftar.feature.cloud.resources.cloud_auto_unlock
import com.mk.daftar.feature.cloud.resources.cloud_auto_uploading
import com.mk.daftar.feature.cloud.resources.cloud_back
import com.mk.daftar.feature.cloud.resources.cloud_cancel
import com.mk.daftar.feature.cloud.resources.cloud_changed
import com.mk.daftar.feature.cloud.resources.cloud_create
import com.mk.daftar.feature.cloud.resources.cloud_date_unknown
import com.mk.daftar.feature.cloud.resources.cloud_delete_account
import com.mk.daftar.feature.cloud.resources.cloud_delete_account_confirm
import com.mk.daftar.feature.cloud.resources.cloud_delete_auto_confirm
import com.mk.daftar.feature.cloud.resources.cloud_delete_short
import com.mk.daftar.feature.cloud.resources.cloud_delete_version
import com.mk.daftar.feature.cloud.resources.cloud_delete_version_confirm
import com.mk.daftar.feature.cloud.resources.cloud_deleted_partial
import com.mk.daftar.feature.cloud.resources.cloud_deleting
import com.mk.daftar.feature.cloud.resources.cloud_download
import com.mk.daftar.feature.cloud.resources.cloud_downloading
import com.mk.daftar.feature.cloud.resources.cloud_empty_title
import com.mk.daftar.feature.cloud.resources.cloud_failed
import com.mk.daftar.feature.cloud.resources.cloud_finish_deletion
import com.mk.daftar.feature.cloud.resources.cloud_intro
import com.mk.daftar.feature.cloud.resources.cloud_latest
import com.mk.daftar.feature.cloud.resources.cloud_loading
import com.mk.daftar.feature.cloud.resources.cloud_manual_title
import com.mk.daftar.feature.cloud.resources.cloud_offline
import com.mk.daftar.feature.cloud.resources.cloud_quota
import com.mk.daftar.feature.cloud.resources.cloud_reauth
import com.mk.daftar.feature.cloud.resources.cloud_recovery_note
import com.mk.daftar.feature.cloud.resources.cloud_refresh
import com.mk.daftar.feature.cloud.resources.cloud_retention
import com.mk.daftar.feature.cloud.resources.cloud_sign_in_apple
import com.mk.daftar.feature.cloud.resources.cloud_sign_in_auto
import com.mk.daftar.feature.cloud.resources.cloud_sign_in_google
import com.mk.daftar.feature.cloud.resources.cloud_sign_out
import com.mk.daftar.feature.cloud.resources.cloud_signed_out_note
import com.mk.daftar.feature.cloud.resources.cloud_signing_in
import com.mk.daftar.feature.cloud.resources.cloud_title
import com.mk.daftar.feature.cloud.resources.cloud_unavailable
import com.mk.daftar.feature.cloud.resources.cloud_unknown_outcome
import com.mk.daftar.feature.cloud.resources.cloud_unverified
import com.mk.daftar.feature.cloud.resources.cloud_version_size
import com.mk.daftar.feature.cloud.resources.desktop_cloud_account
import com.mk.daftar.feature.cloud.resources.desktop_cloud_browser_failed
import com.mk.daftar.feature.cloud.resources.desktop_cloud_browser_intro
import com.mk.daftar.feature.cloud.resources.desktop_cloud_declined
import com.mk.daftar.feature.cloud.resources.desktop_cloud_retry
import com.mk.daftar.feature.cloud.resources.desktop_cloud_timeout
import com.mk.daftar.feature.cloud.resources.desktop_cloud_wait_body
import com.mk.daftar.feature.cloud.resources.desktop_cloud_wait_title
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The cloud screen. [mode] decides what it offers: upload and deletion from Settings, download to restore from the
 * locked recovery surface. A verified download leaves through [onRestore]; an upload request leaves through [onOpenUpload].
 */
@Composable
fun CloudScreen(
    mode: CloudMode,
    onRestore: (CloudDownload) -> Unit,
    onOpenUpload: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenAutoSetup: (changePassword: Boolean) -> Unit = {},
) {
    val viewModel: CloudViewModel = koinViewModel(parameters = { parametersOf(mode) })
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The page leaves composition while the upload form is on top, so this runs again when it returns.
    LaunchedEffect(viewModel) { viewModel.onIntent(CloudIntent.Returned) }
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            CloudEffect.OpenUpload -> onOpenUpload()
            is CloudEffect.OpenAutoSetup -> onOpenAutoSetup(effect.changePassword)
            is CloudEffect.RestoreReady -> onRestore(effect.download)
        }
    }
    CloudContent(state = state, onIntent = viewModel::onIntent, onBack = onBack, modifier = modifier)
}

/** The stateless cloud page. Screenshots and tests render it with fake state. */
@Composable
fun CloudContent(
    state: CloudUiState,
    onIntent: (CloudIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ShellScreen(modifier = modifier) {
        Column(modifier = Modifier.fillMaxSize()) {
            DaftarTopBar(
                title = stringResource(Res.string.cloud_title),
                onBack = if (state.busy == null) onBack else null,
                backLabel = stringResource(DesignRes.string.btn_back),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .imePadding()
                    .pageScroll(rememberScrollState())
                    .padding(horizontal = DaftarSpacing.md)
                    .padding(bottom = DaftarSpacing.xl),
            ) {
                Column(
                    modifier = Modifier.widthIn(max = CONTENT_MAX_WIDTH).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm),
                ) {
                    Spacer(Modifier.height(DaftarSpacing.sm))
                    AccountBlock(state)
                    state.problem?.let { ProblemPanel(it, onIntent) }
                    if (state.waitingForBrowser) {
                        BrowserWaiting(onIntent)
                    } else {
                        state.busy?.let { BusyLine(it) }
                        CloudBody(state = state, onIntent = onIntent)
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudBody(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    when (state.view) {
        CloudView.Unavailable -> DaftarNotePanel(tone = DaftarNoteTone.Context, icon = DaftarIcons.Info) {
            Text(
                text = stringResource(Res.string.cloud_unavailable),
                style = DaftarTheme.typography.supportingBody,
                color = DaftarTheme.colors.ink,
            )
        }

        CloudView.SignedOut -> SignedOutBody(state, onIntent)

        CloudView.Loading -> LoadingBody()

        CloudView.Empty -> EmptyBody(state, onIntent)

        CloudView.Versions -> VersionsBody(state, onIntent)

        CloudView.DeletionIncomplete -> DeletionIncompleteBody(state, onIntent)

        is CloudView.Problem -> ProblemView(state, onIntent)
    }
}

@Composable
private fun SignedOutBody(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        IntroText(stringResource(Res.string.cloud_intro))
        if (state.canRestore) {
            IntroText(stringResource(Res.string.cloud_recovery_note))
        }
        if (state.signInHandoff == CloudSignInHandoff.BROWSER) {
            IntroText(stringResource(Res.string.desktop_cloud_browser_intro))
        }
        PrimaryButton(
            onClick = { onIntent(CloudIntent.SignIn) },
            fullWidth = true,
            enabled = state.busy == null,
        ) {
            Text(
                stringResource(
                    if (state.provider == CloudProvider.APPLE) {
                        Res.string.cloud_sign_in_apple
                    } else if (state.auto.setup != AutomaticBackupSetup.UNSUPPORTED &&
                        state.mode == CloudMode.SETTINGS
                    ) {
                        Res.string.cloud_sign_in_auto
                    } else {
                        Res.string.cloud_sign_in_google
                    },
                ),
            )
        }
    }
}

@Composable
private fun EmptyBody(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        Text(
            text = stringResource(Res.string.cloud_empty_title),
            style = DaftarTheme.typography.sectionHeading,
            color = DaftarTheme.colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        if (state.confirmAccountDelete) AccountConfirmation(onIntent)
        if (state.canUpload) {
            AutoBackupSection(state, onIntent)
            RetentionNote()
            PrimaryButton(
                onClick = { onIntent(CloudIntent.OpenUpload) },
                fullWidth = true,
                enabled = state.busy == null,
            ) {
                Text(stringResource(Res.string.cloud_create))
            }
        }
        AccountFooter(state, onIntent)
    }
}

@Composable
private fun VersionsBody(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        state.pendingVersion?.let { version -> VersionConfirmation(version, onIntent) }
        if (state.confirmAccountDelete) AccountConfirmation(onIntent)
        if (state.canUpload) {
            AutoBackupSection(state, onIntent)
            RetentionNote()
        }
        if (state.canRestore) {
            IntroText(stringResource(Res.string.cloud_recovery_note))
        }
        if (state.canRestore) {
            recoveryVersionsOf(state.versions).forEach { row ->
                RecoveryVersionRow(row = row, enabled = state.busy == null, onIntent = onIntent)
            }
        } else {
            state.versions.sortedByDescending { it.createdAtMillis ?: Long.MIN_VALUE }.forEach { version ->
                VersionRow(version = version, state = state, onIntent = onIntent)
            }
        }
        if (state.canUpload) {
            PrimaryButton(
                onClick = { onIntent(CloudIntent.OpenUpload) },
                fullWidth = true,
                enabled = state.busy == null,
            ) {
                Text(stringResource(Res.string.cloud_create))
            }
        }
        AccountFooter(state, onIntent)
    }
}

@Composable
private fun VersionRow(version: CloudBackupVersion, state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    val kibibytes = ((version.size + KIBIBYTE - 1) / KIBIBYTE).toString()
    val title = versionTitle(version)
    DaftarSettingRow(
        title = title,
        subtitle = stringResource(Res.string.cloud_version_size, kibibytes),
        leadingIcon = DaftarIcons.CloudUp,
        trailing = DaftarSettingTrailing.Action(
            icon = DaftarIcons.Trash,
            contentDescription = stringResource(Res.string.cloud_delete_short) + ": " + title,
            onClick = { onIntent(CloudIntent.RequestDeleteVersion(version)) },
        ),
    )
}

/** A stored backup on the recovery list: its date and time, how long ago, and the whole row restores it. */
@Composable
private fun RecoveryVersionRow(row: RecoveryVersion, enabled: Boolean, onIntent: (CloudIntent) -> Unit) {
    val created = row.version.createdAtMillis
    val now = Clock.System.now().toEpochMilliseconds()
    val title = if (created != null) stampText(created) else stringResource(Res.string.cloud_date_unknown)
    val ago = if (created != null) agoText(daysAgo(created, now)) else null
    val subtitle = listOfNotNull(
        if (row.version.isAutomatic) stringResource(Res.string.cloud_auto_tag) else null,
        ago,
    ).joinToString(" · ").ifEmpty { null }
    val onClick = if (enabled) {
        { onIntent(CloudIntent.Download(row.version)) }
    } else {
        {}
    }
    val description = stringResource(Res.string.cloud_download) + ": " + title
    DaftarSettingRow(
        title = title,
        subtitle = subtitle,
        leadingIcon = DaftarIcons.CloudRestore,
        trailing = if (row.latest) {
            DaftarSettingTrailing.Tag(stringResource(Res.string.cloud_latest), onClick = onClick)
        } else {
            DaftarSettingTrailing.Chevron(onClick)
        },
        modifier = Modifier.semantics { contentDescription = description },
    )
}

@Composable
private fun versionTitle(version: CloudBackupVersion): String = if (version.isAutomatic) {
    stringResource(Res.string.cloud_auto_title)
} else {
    stringResource(Res.string.cloud_manual_title, version.slot + 1)
}

/**
 * The automatic backup block: what it is doing now, when it last uploaded, how to set it up or change its password,
 * and how it is stopped. Nothing here carries a balance or a record.
 */
@Composable
private fun AutoBackupSection(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    if (!state.autoOffered) return
    val auto = state.auto
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        when (auto.setup) {
            AutomaticBackupSetup.NEEDS_SETUP -> {
                DaftarNotePanel(tone = DaftarNoteTone.Context, icon = DaftarIcons.CloudUp) {
                    Text(
                        text = stringResource(Res.string.cloud_auto_needs_setup),
                        style = DaftarTheme.typography.supportingBody,
                        color = DaftarTheme.colors.ink,
                    )
                }
                PrimaryButton(
                    onClick = { onIntent(CloudIntent.OpenAutoSetup(changePassword = false)) },
                    fullWidth = true,
                    enabled = state.busy == null,
                ) {
                    Text(stringResource(Res.string.cloud_auto_setup))
                }
            }

            AutomaticBackupSetup.ENROLLED -> {
                val idle = state.busy == null
                val takeOver = auto.activity == AutomaticBackupActivity.OTHER_WRITER
                DaftarSettingGroup {
                    DaftarSettingRow(
                        title = stringResource(Res.string.cloud_auto_title),
                        subtitle = autoStatusLine(auto),
                        leadingIcon = DaftarIcons.CloudUp,
                        trailing = DaftarSettingTrailing.Tag(stringResource(Res.string.cloud_auto_on)),
                    )
                    if (takeOver) {
                        DaftarSettingRow(
                            title = stringResource(Res.string.cloud_auto_take_over),
                            leadingIcon = DaftarIcons.Phone,
                            trailing = DaftarSettingTrailing.Chevron(
                                if (idle) ({ onIntent(CloudIntent.TakeOver) }) else ({}),
                            ),
                        )
                    }
                    DaftarSettingRow(
                        title = stringResource(Res.string.cloud_auto_change_password),
                        leadingIcon = DaftarIcons.Key,
                        trailing = DaftarSettingTrailing.Chevron(
                            if (idle) ({ onIntent(CloudIntent.OpenAutoSetup(changePassword = true)) }) else ({}),
                        ),
                        showDivider = false,
                    )
                }
            }

            AutomaticBackupSetup.SIGNED_OUT, AutomaticBackupSetup.UNSUPPORTED -> Unit
        }
    }
}

/** The one-line status: what the uploader waits for, then the last upload and pending changes. Null when idle and clean. */
@Composable
private fun autoStatusLine(auto: AutomaticBackupStatus): String? {
    val last = auto.lastUploadedAtMillis?.let { stampText(it) }
    val activity = when (auto.activity) {
        AutomaticBackupActivity.PREPARING -> stringResource(Res.string.cloud_auto_preparing)
        AutomaticBackupActivity.UPLOADING -> stringResource(Res.string.cloud_auto_uploading)
        AutomaticBackupActivity.WAITING_FOR_CONNECTION -> stringResource(Res.string.cloud_auto_offline)
        AutomaticBackupActivity.UNLOCK_REQUIRED -> stringResource(Res.string.cloud_auto_unlock)
        AutomaticBackupActivity.QUOTA_DELAY -> stringResource(Res.string.cloud_auto_quota)
        AutomaticBackupActivity.OTHER_WRITER -> stringResource(Res.string.cloud_auto_other_writer)
        AutomaticBackupActivity.OVERSIZE -> stringResource(Res.string.cloud_auto_oversize)
        AutomaticBackupActivity.SIGN_IN_REQUIRED -> stringResource(Res.string.cloud_auto_sign_in)
        AutomaticBackupActivity.FAILED -> stringResource(Res.string.cloud_auto_failed)
        AutomaticBackupActivity.IDLE -> null
    }
    val lastLine = when {
        last == null -> null
        auto.changesPending -> stringResource(Res.string.cloud_auto_last_pending, last)
        else -> stringResource(Res.string.cloud_auto_last, last)
    }
    return listOfNotNull(activity, lastLine).takeIf { it.isNotEmpty() }?.joinToString("\n")
}

@Composable
private fun agoText(days: Int): String = when (days) {
    0 -> stringResource(Res.string.cloud_ago_today)
    1 -> stringResource(Res.string.cloud_ago_yesterday)
    else -> pluralStringResource(Res.plurals.cloud_ago_days, days, days)
}

/** The Cairo date and time of a backup, written like the price timestamps: `9 Dec 2026, 14:05`. */
@Composable
private fun stampText(createdAtMillis: Long): String {
    val local = Instant.fromEpochMilliseconds(createdAtMillis).toLocalDateTime(CAIRO)
    val month = stringArrayResource(UiRes.array.freshness_months)[local.month.ordinal]
    val time = "\u2066${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}\u2069"
    val date = stringResource(UiRes.string.freshness_date_year, local.day, month, local.year)
    return stringResource(UiRes.string.freshness_stamp, date, time)
}

@Composable
private fun VersionConfirmation(version: CloudBackupVersion, onIntent: (CloudIntent) -> Unit) {
    CloudConfirmDialog(
        title = versionTitle(version),
        message = stringResource(
            if (version.isAutomatic) Res.string.cloud_delete_auto_confirm else Res.string.cloud_delete_version_confirm,
        ),
        destructiveLabel = stringResource(Res.string.cloud_delete_version),
        onDestructive = { onIntent(CloudIntent.ConfirmDeleteVersion) },
        onIntent = onIntent,
    )
}

@Composable
private fun AccountConfirmation(onIntent: (CloudIntent) -> Unit) {
    CloudConfirmDialog(
        title = stringResource(Res.string.cloud_delete_account),
        message = stringResource(Res.string.cloud_delete_account_confirm),
        destructiveLabel = stringResource(Res.string.cloud_delete_account),
        onDestructive = { onIntent(CloudIntent.ConfirmDeleteAccount) },
        onIntent = onIntent,
    )
}

/** A delete confirmation as a dialog over the page, so the page keeps its place; outside taps and Back cancel. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CloudConfirmDialog(
    title: String,
    message: String,
    destructiveLabel: String,
    onDestructive: () -> Unit,
    onIntent: (CloudIntent) -> Unit,
) {
    val dismiss = { onIntent(CloudIntent.DismissConfirmation) }
    BasicAlertDialog(onDismissRequest = dismiss) {
        Surface(shape = DaftarTheme.shapes.surface, color = DaftarTheme.colors.surface) {
            DaftarConfirmationContent(
                title = title,
                message = message,
                primaryLabel = stringResource(Res.string.cloud_cancel),
                onPrimaryClick = dismiss,
                modifier = Modifier.padding(DaftarSpacing.md),
                destructiveLabel = destructiveLabel,
                onDestructiveClick = onDestructive,
            )
        }
    }
}

@Composable
private fun DeletionIncompleteBody(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        DaftarNotePanel(tone = DaftarNoteTone.Warning) {
            Text(
                text = stringResource(Res.string.cloud_deleted_partial),
                style = DaftarTheme.typography.supportingBody,
                color = DaftarTheme.colors.ink,
            )
        }
        PrimaryButton(
            onClick = { onIntent(CloudIntent.FinishDeletion) },
            fullWidth = true,
            enabled = state.busy == null,
        ) {
            Text(stringResource(Res.string.cloud_finish_deletion))
        }
        AccountFooter(state, onIntent)
    }
}

@Composable
private fun ProblemView(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    OutlineButton(
        onClick = { onIntent(CloudIntent.Refresh) },
        fullWidth = true,
        enabled = state.busy == null,
    ) {
        Text(stringResource(Res.string.cloud_refresh))
    }
}

@Composable
private fun AccountFooter(state: CloudUiState, onIntent: (CloudIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        if (state.view == CloudView.SignedOut || state.view == CloudView.Loading ||
            state.view == CloudView.Unavailable
        ) {
            return
        }
        Spacer(Modifier.height(DaftarSpacing.sm))
        val idle = state.busy == null
        DaftarSettingGroup {
            val canDelete = state.canUpload && state.accountState == CloudAccountState.ACTIVE
            DaftarSettingRow(
                title = stringResource(Res.string.cloud_sign_out),
                leadingIcon = DaftarIcons.DoorLock,
                trailing = DaftarSettingTrailing.Chevron(if (idle) ({ onIntent(CloudIntent.SignOut) }) else ({})),
                showDivider = canDelete,
            )
            if (canDelete) {
                DaftarSettingRow(
                    title = stringResource(Res.string.cloud_delete_account),
                    leadingIcon = DaftarIcons.Trash,
                    trailing = DaftarSettingTrailing.Chevron(
                        if (idle) ({ onIntent(CloudIntent.RequestDeleteAccount) }) else ({}),
                    ),
                    showDivider = false,
                )
            }
        }
        DaftarNotePanel(icon = DaftarIcons.Info) { Text(stringResource(Res.string.cloud_signed_out_note)) }
    }
}

@Composable
private fun LoadingBody() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 40.dp, bottom = 25.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CircularProgressIndicator(color = DaftarTheme.colors.primary)
        Spacer(Modifier.height(DaftarSpacing.md))
        Text(
            text = stringResource(Res.string.cloud_loading),
            style = DaftarTheme.typography.supportingBody,
            color = DaftarTheme.colors.muted,
        )
    }
}

@Composable
private fun BusyLine(busy: CloudBusy) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(color = DaftarTheme.colors.primary)
        Spacer(Modifier.height(DaftarSpacing.sm))
        Text(
            text = stringResource(
                when (busy) {
                    CloudBusy.SIGNING_IN -> Res.string.cloud_signing_in
                    CloudBusy.DOWNLOADING -> Res.string.cloud_downloading
                    CloudBusy.DELETING_VERSION, CloudBusy.DELETING_ACCOUNT -> Res.string.cloud_deleting
                },
            ),
            style = DaftarTheme.typography.supportingBody,
            color = DaftarTheme.colors.muted,
        )
    }
}

/** The signed-in account, shown where the platform reports its email (desktop). Phones never set it. */
@Composable
private fun AccountBlock(state: CloudUiState) {
    val email = state.accountEmail ?: return
    if (state.view == CloudView.SignedOut || state.view == CloudView.Unavailable) return
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.xxs)) {
        Text(
            text = stringResource(Res.string.desktop_cloud_account),
            style = DaftarTheme.typography.supportingBody,
            color = DaftarTheme.colors.muted,
        )
        Text(
            text = "\u2066$email\u2069",
            style = DaftarTheme.typography.settingTitle,
            color = DaftarTheme.colors.ink,
        )
    }
}

/** The browser has the sign-in: an indeterminate indicator, what to do there, and a way to stop waiting. */
@Composable
private fun BrowserWaiting(onIntent: (CloudIntent) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(DaftarSpacing.sm)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = DaftarTheme.colors.primary)
        }
        Text(
            text = stringResource(Res.string.desktop_cloud_wait_title),
            style = DaftarTheme.typography.sectionHeading,
            color = DaftarTheme.colors.ink,
            modifier = Modifier.semantics { heading() },
        )
        IntroText(stringResource(Res.string.desktop_cloud_wait_body))
        OutlineButton(onClick = { onIntent(CloudIntent.CancelSignIn) }, fullWidth = true) {
            Text(stringResource(Res.string.cloud_cancel))
        }
    }
}

@Composable
private fun ProblemPanel(error: CloudError, onIntent: (CloudIntent) -> Unit) {
    when (error) {
        // Browser hand-off outcomes are notes above the signed-out content, which keeps its own sign-in action.
        CloudError.TIMED_OUT, CloudError.DECLINED -> {
            DaftarNotePanel(tone = DaftarNoteTone.Context) {
                Text(
                    text = stringResource(
                        if (error == CloudError.TIMED_OUT) {
                            Res.string.desktop_cloud_timeout
                        } else {
                            Res.string.desktop_cloud_declined
                        },
                    ),
                    style = DaftarTheme.typography.supportingBody,
                    color = DaftarTheme.colors.ink,
                )
            }
            return
        }

        CloudError.BROWSER_UNAVAILABLE -> {
            DaftarNotePanel(tone = DaftarNoteTone.Error, icon = DaftarIcons.Alert) {
                Text(
                    text = stringResource(Res.string.desktop_cloud_browser_failed),
                    style = DaftarTheme.typography.supportingBody,
                    color = DaftarTheme.colors.ink,
                )
            }
            PrimaryButton(onClick = { onIntent(CloudIntent.SignIn) }, fullWidth = true) {
                Text(stringResource(Res.string.desktop_cloud_retry))
            }
            OutlineButton(onClick = { onIntent(CloudIntent.DismissProblem) }, fullWidth = true) {
                Text(stringResource(Res.string.cloud_cancel))
            }
            return
        }

        else -> Unit
    }
    val message = problemMessage(error) ?: return
    DaftarNotePanel(tone = DaftarNoteTone.Error, icon = DaftarIcons.Alert) {
        Text(
            text = stringResource(message),
            style = DaftarTheme.typography.supportingBody,
            color = DaftarTheme.colors.ink,
        )
    }
    OutlineButton(onClick = { onIntent(CloudIntent.DismissProblem) }, fullWidth = true) {
        Text(stringResource(Res.string.cloud_back))
    }
}

/** The message for a failure, or null when the failure is not shown (a cancelled sign-in). */
private fun problemMessage(error: CloudError): org.jetbrains.compose.resources.StringResource? = when (error) {
    CloudError.CANCELLED -> null
    CloudError.OFFLINE -> Res.string.cloud_offline
    CloudError.QUOTA_EXCEEDED -> Res.string.cloud_quota
    CloudError.CHANGED -> Res.string.cloud_changed
    CloudError.UNKNOWN_OUTCOME -> Res.string.cloud_unknown_outcome
    CloudError.UNVERIFIED -> Res.string.cloud_unverified
    CloudError.REAUTH_REQUIRED -> Res.string.cloud_reauth
    CloudError.UNAVAILABLE -> Res.string.cloud_unavailable
    CloudError.OTHER_WRITER -> Res.string.cloud_auto_other_writer
    CloudError.NOT_SIGNED_IN, CloudError.OVERSIZE, CloudError.DELETING, CloudError.FAILED -> Res.string.cloud_failed
    CloudError.TIMED_OUT -> Res.string.desktop_cloud_timeout
    CloudError.BROWSER_UNAVAILABLE -> Res.string.desktop_cloud_browser_failed
    CloudError.DECLINED -> Res.string.desktop_cloud_declined
}

@Composable
private fun RetentionNote() {
    DaftarNotePanel(icon = DaftarIcons.Info) { Text(stringResource(Res.string.cloud_retention)) }
}

@Composable
private fun IntroText(text: String) {
    Text(text = text, style = DaftarTheme.typography.supportingBody, color = DaftarTheme.colors.muted)
}

private const val KIBIBYTE = 1024
private val CONTENT_MAX_WIDTH = 560.dp
