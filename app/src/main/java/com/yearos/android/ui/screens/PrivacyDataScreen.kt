package com.yearos.android.ui.screens

import android.net.Uri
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
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.BiometricHelper

@Composable
fun PrivacyDataScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleBiometricLock: (Boolean) -> Unit,
    onExportJson: (Uri) -> Unit,
    onExportMarkdown: (Uri) -> Unit,
    onRestoreBackup: (Uri) -> Unit,
    onDeleteAllData: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val biometricSupported = remember(context) { BiometricHelper.isAuthenticationAvailable(context) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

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
        if (uri != null) onRestoreBackup(uri)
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
                    text = "100% offline. No accounts, cloud sync, or tracking.",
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
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Biometric & device journal lock",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (biometricSupported) {
                                "Require fingerprint, face, or screen lock for Journal."
                            } else {
                                "Set a device PIN or lock in Android Settings."
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = state.preferences.biometricJournalLock,
                        enabled = biometricSupported || state.preferences.biometricJournalLock,
                        onCheckedChange = onToggleBiometricLock,
                        modifier = Modifier.testTag("privacy_biometric_switch"),
                    )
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
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                YearOsPrimaryButton(
                    text = "Create local JSON backup",
                    icon = Icons.Rounded.Backup,
                    onClick = { jsonBackupLauncher.launch("yearos_backup_${state.todayIso}.json") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("privacy_backup_json_button"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedButton(
                    onClick = { restoreLauncher.launch(arrayOf("application/json", "text/plain")) },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("privacy_restore_json_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text("Restore from local JSON backup", style = MaterialTheme.typography.labelLarge)
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedButton(
                    onClick = { markdownExportLauncher.launch("yearos_archive_${state.todayIso}.md") },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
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
                        .height(48.dp)
                        .testTag("privacy_delete_all_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.DeleteForever, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text("Delete all local data", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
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
