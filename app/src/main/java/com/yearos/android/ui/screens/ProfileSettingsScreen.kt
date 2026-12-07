package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.components.yearOsPressScale
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.ThemeMode
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ProfileSettingsScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onSelectThemeMode: (ThemeMode) -> Unit,
    onUpdateProfile: (String, List<String>) -> Unit,
    onUpdateProfileWithResult: ((String, List<String>, (Boolean, String?) -> Unit) -> Unit)? = null,
    onOpenJournal: () -> Unit,
    onOpenVisionBoard: () -> Unit,
    onOpenFutureSelf: () -> Unit,
    onOpenNinetyDayReset: () -> Unit,
    onOpenComebackMode: () -> Unit,
    onOpenYearWrapped: (Int) -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPrivacyData: () -> Unit,
    onReplayCoachMarks: (() -> Unit)? = null,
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

    var showEditProfile by rememberSaveable { mutableStateOf(false) }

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
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Text(
                    text = "PERSONAL SPACES",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                YearOsCard {
                    NavListRow(
                        title = "Personal Journal",
                        icon = Icons.AutoMirrored.Rounded.MenuBook,
                        onClick = onOpenJournal,
                        tag = "nav_personal_journal",
                    )
                    HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                    NavListRow(
                        title = "${state.currentYear} Vision Board",
                        icon = Icons.Rounded.Collections,
                        onClick = onOpenVisionBoard,
                        tag = "nav_vision_board",
                    )
                    HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                    NavListRow(
                        title = "Future Self Capsules",
                        icon = Icons.Rounded.HourglassBottom,
                        onClick = onOpenFutureSelf,
                        tag = "nav_future_self",
                    )
                    HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                    NavListRow(
                        title = "90-Day Reset",
                        icon = Icons.Rounded.RestartAlt,
                        onClick = onOpenNinetyDayReset,
                        tag = "nav_90_day_reset",
                    )
                    HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                    NavListRow(
                        title = "Comeback Mode",
                        icon = Icons.Rounded.SelfImprovement,
                        onClick = onOpenComebackMode,
                        tag = "nav_comeback_mode",
                    )
                    HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                    NavListRow(
                        title = "${state.currentYear} Year Wrapped",
                        icon = Icons.Rounded.AutoAwesome,
                        iconBg = MaterialTheme.colorScheme.primaryContainer,
                        iconTint = MaterialTheme.colorScheme.onPrimaryContainer,
                        onClick = { onOpenYearWrapped(state.currentYear) },
                        tag = "nav_year_wrapped",
                    )
                }
            }

            // Appearance Theme Selector (Light / Dark / System Default)
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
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
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Text(
                    text = "SETTINGS",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                YearOsCard {
                    NavListRow(
                        title = "Notifications & Reminders",
                        icon = Icons.Rounded.NotificationsActive,
                        onClick = onOpenNotifications,
                        tag = "nav_notifications",
                    )
                    HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                    NavListRow(
                        title = "Privacy, Backup & Export",
                        icon = Icons.Rounded.Shield,
                        onClick = onOpenPrivacyData,
                        tag = "nav_privacy_data",
                    )
                    if (onReplayCoachMarks != null) {
                        HorizontalDivider(color = ext.subtleCardBorder, modifier = Modifier.padding(start = 48.dp))
                        NavListRow(
                            title = "Replay Quick Tour",
                            icon = Icons.AutoMirrored.Rounded.HelpOutline,
                            onClick = onReplayCoachMarks,
                            tag = "nav_replay_tour",
                        )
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
        var draftName by rememberSaveable(showEditProfile) { mutableStateOf(state.preferences.userName) }
        var draftPrioritiesCsv by rememberSaveable(showEditProfile) {
            mutableStateOf(priorities.take(3).joinToString("|"))
        }
        val draftPriorities = remember(draftPrioritiesCsv) {
            draftPrioritiesCsv.split("|").map { it.trim() }.filter { it.isNotBlank() }
        }
        var isSaving by remember { mutableStateOf(false) }
        var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { if (!isSaving) showEditProfile = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Personalize YearOS", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
                ) {
                    OutlinedTextField(
                        value = draftName,
                        onValueChange = {
                            draftName = it
                            errorMsg = null
                        },
                        label = { Text("Display name (optional)") },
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
                                    if (isSaving) return@YearOsPillChip
                                    val updated = draftPriorities.toMutableList()
                                    if (isSelected) {
                                        updated.remove(priority)
                                        draftPrioritiesCsv = updated.joinToString("|")
                                    } else if (updated.size < 3) {
                                        updated.add(priority)
                                        draftPrioritiesCsv = updated.joinToString("|")
                                    }
                                },
                                modifier = Modifier.testTag("profile_priority_${priority.lowercase().replace(" ", "_")}"),
                            )
                        }
                    }
                    if (!errorMsg.isNullOrBlank()) {
                        Text(
                            text = errorMsg!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { showEditProfile = false },
                ) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    enabled = !isSaving,
                    onClick = {
                        val trimmed = draftName.trim()
                        val withResult = onUpdateProfileWithResult
                        if (withResult != null) {
                            isSaving = true
                            withResult(trimmed, draftPriorities) { ok, msg ->
                                isSaving = false
                                if (ok) {
                                    showEditProfile = false
                                } else {
                                    errorMsg = msg ?: "Unable to save profile."
                                }
                            }
                        } else {
                            onUpdateProfile(trimmed, draftPriorities)
                            showEditProfile = false
                        }
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier.testTag("profile_edit_save_button"),
                ) {
                    Text(if (isSaving) "Saving..." else "Save")
                }
            },
        )
    }
}

@Composable
private fun NavListRow(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String,
    iconBg: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    iconTint: Color = MaterialTheme.colorScheme.primary,
) {
    val haptics = rememberYearOsHaptics()
    val interactionSource = remember { MutableInteractionSource() }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .yearOsPressScale(interactionSource, pressedScale = 0.985f)
            .clip(RoundedCornerShape(YearOsRadius.Md))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.material3.ripple(),
                onClick = {
                    haptics.tick()
                    onClick()
                },
            )
            .padding(vertical = YearOsSpacing.Xs)
            .testTag(tag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(RoundedCornerShape(YearOsRadius.Default))
                    .background(iconBg),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(18.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}
