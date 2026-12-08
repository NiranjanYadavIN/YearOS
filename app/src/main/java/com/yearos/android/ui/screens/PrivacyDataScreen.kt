package com.yearos.android.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.BiometricHelper

private enum class PendingExportType {
    JSON_BACKUP,
    MARKDOWN_ARCHIVE,
}

@Composable
fun PrivacyDataScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onExportJson: (Uri) -> Unit,
    onExportMarkdown: (Uri) -> Unit,
    onInspectBackup: (Uri) -> Unit,
    onConfirmRestoreBackup: (Uri) -> Unit,
    onConfirmRestoreBackupWithToken: ((String) -> Unit)? = null,
    onDismissBackupPreview: () -> Unit,
    onDeleteAllData: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val activity = context as? FragmentActivity
    val biometricSupported = remember(context) { BiometricHelper.isAuthenticationAvailable(context) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var pendingExportType by remember { mutableStateOf<PendingExportType?>(null) }
    var lockAuthError by remember { mutableStateOf<String?>(null) }

    val jsonBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) onExportJson(uri)
    }

    val markdownExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) onExportMarkdown(uri)
    }

    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) onInspectBackup(uri)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Privacy & Data",
            subtitle = "100% local · Zero cloud tracking",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = YearOsSpacing.PageMargin)
                .padding(bottom = YearOsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            YearOsTonalBanner {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VerifiedUser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(26.dp),
                    )
                    Text(
                        text = "Your data stays on your device",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                Text(
                    text = "100% offline. No accounts, cloud sync, or tracking. App data is stored in private Android app storage.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }

            // Biometric / Device Credential Lock
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = YearOsSpacing.Sm),
                    ) {
                        Text(
                            text = "Biometric & device journal lock",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = if (biometricSupported) {
                                "Locks Journal viewing and hides screen previews (FLAG_SECURE). Disabling requires authentication. Local storage uses Android app sandboxing."
                            } else {
                                "Set a device PIN, pattern, or biometric in Android Settings to lock your Journal."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.preferences.biometricJournalLock,
                        enabled = biometricSupported || state.preferences.biometricJournalLock,
                        onCheckedChange = { enable ->
                            if (enable) {
                                if (biometricSupported) {
                                    lockAuthError = null
                                    onToggleBiometricLock(true)
                                } else {
                                    lockAuthError = "Set a screen lock in Android Settings first."
                                }
                            } else {
                                if (activity != null && BiometricHelper.isAuthenticationAvailable(context)) {
                                    BiometricHelper.authenticate(
                                        activity = activity,
                                        title = "Disable Journal Lock",
                                        subtitle = "Authenticate to turn off journal lock protection",
                                        onSuccess = {
                                            lockAuthError = null
                                            onToggleBiometricLock(false)
                                        },
                                        onCancelled = { lockAuthError = null },
                                        onError = { err -> lockAuthError = err },
                                    )
                                } else {
                                    lockAuthError = "Authenticate with a screen lock or biometric in Android Settings before disabling journal lock."
                                }
                            }
                        },
                        modifier = Modifier.testTag("privacy_biometric_switch"),
                    )
                }
                if (lockAuthError != null) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    Text(
                        text = lockAuthError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("privacy_biometric_error"),
                    )
                }
                if (!biometricSupported) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    OutlinedButton(
                        onClick = {
                            runCatching {
                                context.startActivity(
                                    Intent(Settings.ACTION_SECURITY_SETTINGS).apply {
                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                    },
                                )
                            }.onFailure {
                                runCatching {
                                    context.startActivity(
                                        Intent(Settings.ACTION_SETTINGS).apply {
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        },
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("privacy_open_security_settings_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                        Text("Open Android Security Settings", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Local Backup & Export
            YearOsCard {
                Text(
                    text = "Local backup & export",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                Text(
                    text = "Last backup: ${CalendarEngine.formatMillisDateTime(state.preferences.lastBackupAtMillis)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                Text(
                    text = "Backups and Markdown exports are unencrypted files containing your goals, journal, and capsules. Store them safely.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                YearOsPrimaryButton(
                    text = "Create local JSON backup",
                    icon = Icons.Rounded.Backup,
                    onClick = { pendingExportType = PendingExportType.JSON_BACKUP },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("privacy_backup_json_button"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    enabled = !state.isRestoringBackup,
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("privacy_restore_json_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text(
                        text = if (state.isRestoringBackup) "Restoring backup..." else "Restore from local JSON backup",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedButton(
                    onClick = { pendingExportType = PendingExportType.MARKDOWN_ARCHIVE },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("privacy_export_markdown_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text("Export readable Markdown archive", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Danger Zone
            YearOsCard(
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.45f),
            ) {
                Text(
                    text = "Erase local storage",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                Text(
                    text = "Permanently removes all goals, habits, tasks, capsules, and journal entries on this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                OutlinedButton(
                    onClick = { showDeleteConfirm = true },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("privacy_delete_all_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text("Delete all local data", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }

    pendingExportType?.let { exportType ->
        val isJson = exportType == PendingExportType.JSON_BACKUP
        YearOsConfirmationDialog(
            title = if (isJson) "Export unencrypted backup?" else "Export unencrypted archive?",
            message = "This file is saved unencrypted and can be read by anyone with access to the destination folder, including private journal entries and future capsules.",
            confirmLabel = if (isJson) "Choose save location" else "Export Markdown",
            onConfirm = {
                pendingExportType = null
                if (isJson) {
                    jsonBackupLauncher.launch("yearos_backup_${state.todayIso}.json")
                } else {
                    markdownExportLauncher.launch("yearos_archive_${state.todayIso}.md")
                }
            },
            onDismiss = { pendingExportType = null },
        )
    }

    state.pendingBackupPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = { if (!state.isRestoringBackup) onDismissBackupPreview() },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Review backup before restoring",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .testTag("privacy_restore_preview_dialog"),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    Text(
                        text = "Restoring replaces all current YearOS data on this device. This cannot be undone.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = "Format v${preview.formatVersion} · Exported ${CalendarEngine.formatMillisDateTime(preview.exportedAtMillis)}",
                        style = MonoLabelTextStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = buildString {
                            appendLine("• Goals: ${preview.goalsCount}")
                            appendLine("• Milestones: ${preview.milestonesCount}")
                            appendLine("• Habits: ${preview.habitsCount}")
                            appendLine("• Tasks: ${preview.tasksCount}")
                            appendLine("• Focus sessions: ${preview.focusSessionsCount}")
                            appendLine("• Journal entries: ${preview.journalEntriesCount}")
                            appendLine("• Vision items: ${preview.visionItemsCount}")
                            append("• Time capsules: ${preview.capsulesCount}")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (preview.omittedOrphansCount > 0 || preview.missingImagesCount > 0) {
                        Text(
                            text = buildString {
                                if (preview.omittedOrphansCount > 0) {
                                    append("${preview.omittedOrphansCount} orphaned record(s) with missing parent IDs will be skipped. ")
                                }
                                if (preview.missingImagesCount > 0) {
                                    append("${preview.missingImagesCount} vision photo(s) have no embedded image and will prompt to re-select.")
                                }
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.warning,
                        )
                    }
                    OutlinedButton(
                        enabled = !state.isRestoringBackup,
                        onClick = { jsonBackupLauncher.launch("yearos_pre_restore_${state.todayIso}.json") },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("privacy_save_current_before_restore_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                        Text("Save current backup first", style = MaterialTheme.typography.labelLarge)
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !state.isRestoringBackup,
                    onClick = onDismissBackupPreview,
                ) {
                    Text("Cancel")
                }
            },
            confirmButton = {
                OutlinedButton(
                    enabled = !state.isRestoringBackup,
                    onClick = {
                        onConfirmRestoreBackupWithToken?.invoke(preview.previewToken)
                            ?: onConfirmRestoreBackup(preview.sourceUri)
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("privacy_confirm_restore_button"),
                ) {
                    Text(if (state.isRestoringBackup) "Restoring..." else "Replace & restore")
                }
            },
        )
    }

    if (showDeleteConfirm) {
        YearOsConfirmationDialog(
            title = "Erase all local data?",
            message = "Permanently erases all local YearOS data. This cannot be undone without a JSON backup.",
            confirmLabel = "Erase everything",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteAllData()
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
