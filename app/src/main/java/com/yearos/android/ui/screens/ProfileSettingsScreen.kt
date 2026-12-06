package com.yearos.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.ThemeMode
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onUpdateProfile: (String, List<String>) -> Unit,
    onOpenJournal: () -> Unit,
    onOpenVisionBoard: () -> Unit,
    onOpenFutureSelf: () -> Unit,
    onOpenNinetyDayReset: () -> Unit,
    onOpenComebackMode: () -> Unit,
    onOpenYearWrapped: (Int) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPrivacyData: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val name = state.preferences.userName.ifBlank { "YearOS Explorer" }
    val initials = remember(name) {
        name.split(" ")
            .filter { it.isNotBlank() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "YO" }
    }
    val priorities = remember(state.preferences.selectedPrioritiesCsv) {
        state.preferences.selectedPrioritiesCsv.split(",").map { it.trim() }.filter { it.isNotBlank() }
    }

    var showEditProfile by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = YearOsSpacing.PageMargin)
                .padding(top = YearOsSpacing.Lg, bottom = YearOsSpacing.NavClearance),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            // Identity Header (Local Only — No Email, No Subscriptions)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable { showEditProfile = true }
                        .testTag("profile_edit_trigger"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = initials,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Column {
                        Text(
                            text = name,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (priorities.isEmpty()) "On-device · Tap to personalize" else priorities.joinToString(" · "),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                YearOsThemeToggleButton(isDark = ext.isDark, onToggle = onToggleTheme)
            }

            // Personal Spaces
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                Text(
                    text = "PERSONAL SPACES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(YearOsRadius.Xl),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = YearOsSpacing.Md)) {
                        NavListRow("Personal Journal", onOpenJournal, "nav_personal_journal")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavListRow("${state.currentYear} Vision Board", onOpenVisionBoard, "nav_vision_board")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavListRow("Future Self Capsules", onOpenFutureSelf, "nav_future_self")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavListRow("90-Day Reset", onOpenNinetyDayReset, "nav_90_day_reset")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavListRow("Comeback Mode", onOpenComebackMode, "nav_comeback_mode")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavListRow("${state.currentYear} Year Wrapped", { onOpenYearWrapped(state.currentYear) }, "nav_year_wrapped")
                    }
                }
            }

            // Appearance Theme Selector (Light / Dark / System Default)
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                Text(
                    text = "APPEARANCE",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    YearOsPillChip(
                        label = "Crystal Light",
                        selected = state.themeMode == ThemeMode.LIGHT,
                        onClick = { onSelectThemeMode(ThemeMode.LIGHT) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_chip_light"),
                    )
                    YearOsPillChip(
                        label = "Obsidian Dark",
                        selected = state.themeMode == ThemeMode.DARK,
                        onClick = { onSelectThemeMode(ThemeMode.DARK) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_chip_dark"),
                    )
                    YearOsPillChip(
                        label = "System",
                        selected = state.themeMode == ThemeMode.SYSTEM,
                        onClick = { onSelectThemeMode(ThemeMode.SYSTEM) },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("theme_chip_system"),
                    )
                }
            }

            // Settings
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                Text(
                    text = "SETTINGS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(YearOsRadius.Xl),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = YearOsSpacing.Md)) {
                        NavListRow("Notifications & Reminders", onOpenNotifications, "nav_notifications")
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        NavListRow("Privacy, Backup & Export", onOpenPrivacyData, "nav_privacy_data")
                    }
                }
            }
        }
    }

    if (showEditProfile) {
        val availablePriorities = listOf(
            "Health & Endurance",
            "Career Craft",
            "Finance",
            "Creative Writing",
            "Deep Relationships",
            "Personal Growth",
        )
        var draftName by remember(showEditProfile) { mutableStateOf(state.preferences.userName) }
        val draftPriorities = remember(showEditProfile) {
            mutableStateListOf<String>().apply { addAll(priorities.take(3)) }
        }
        AlertDialog(
            onDismissRequest = { showEditProfile = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Personalize YearOS", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md)) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = { draftName = it },
                        label = { Text("Display name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("profile_edit_name_input"),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = "Core priorities (max 3)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "${draftPriorities.size}/3",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        availablePriorities.forEach { priority ->
                            val isSelected = priority in draftPriorities
                            YearOsPillChip(
                                label = priority,
                                selected = isSelected,
                                onClick = {
                                    if (isSelected) {
                                        draftPriorities.remove(priority)
                                    } else if (draftPriorities.size < 3) {
                                        draftPriorities.add(priority)
                                    }
                                },
                                modifier = Modifier.testTag("profile_priority_${priority.lowercase().replace(" ", "_")}"),
                            )
                        }
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfile = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onUpdateProfile(draftName, draftPriorities.toList())
                        showEditProfile = false
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier.testTag("profile_edit_save_button"),
                ) {
                    Text("Save")
                }
            },
        )
    }
}

@Composable
private fun NavListRow(
    title: String,
    onClick: () -> Unit,
    tag: String,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(56.dp)
            .clickable(onClick = onClick)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
