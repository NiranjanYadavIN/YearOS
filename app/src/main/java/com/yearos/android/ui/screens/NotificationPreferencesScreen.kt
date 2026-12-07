package com.yearos.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTimePickerDialog
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics
import com.yearos.android.worker.YearOsNotificationHelper

@Composable
fun NotificationPreferencesScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveNotificationPrefs: (
        morningBriefEnabled: Boolean,
        morningBriefTime: String,
        habitRemindersEnabled: Boolean,
        eveningReflectionEnabled: Boolean,
        eveningReflectionTime: String,
        silenceDuringFocus: Boolean,
    ) -> Unit,
    onSendTestNotification: (() -> Unit)? = null,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val haptics = rememberYearOsHaptics()
    val prefs = state.preferences

    var hasUserEdited by rememberSaveable { mutableStateOf(false) }
    var morningEnabled by rememberSaveable { mutableStateOf(prefs.morningBriefEnabled) }
    var morningTime by rememberSaveable { mutableStateOf(prefs.morningBriefTime) }
    var habitEnabled by rememberSaveable { mutableStateOf(prefs.habitRemindersEnabled) }
    var eveningEnabled by rememberSaveable { mutableStateOf(prefs.eveningReflectionEnabled) }
    var eveningTime by rememberSaveable { mutableStateOf(prefs.eveningReflectionTime) }
    var silenceDuringFocus by rememberSaveable { mutableStateOf(prefs.silenceDuringFocus) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var pickingMorningTime by remember { mutableStateOf(false) }
    var pickingEveningTime by remember { mutableStateOf(false) }

    var hasNotificationPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED,
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasNotificationPermission = granted
    }

    LaunchedEffect(
        prefs.morningBriefEnabled,
        prefs.morningBriefTime,
        prefs.habitRemindersEnabled,
        prefs.eveningReflectionEnabled,
        prefs.eveningReflectionTime,
        prefs.silenceDuringFocus,
    ) {
        if (!hasUserEdited) {
            morningEnabled = prefs.morningBriefEnabled
            morningTime = prefs.morningBriefTime
            habitEnabled = prefs.habitRemindersEnabled
            eveningEnabled = prefs.eveningReflectionEnabled
            eveningTime = prefs.eveningReflectionTime
            silenceDuringFocus = prefs.silenceDuringFocus
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Notifications",
            subtitle = "Local on-device reminders",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
        )

        Column(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = YearOsSpacing.PageMargin)
                .padding(bottom = YearOsSpacing.Xl),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                YearOsTonalBanner {
                    Text(
                        text = "Allow local notifications",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Text(
                        text = "Scheduled locally on this device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    OutlinedButton(
                        onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("notif_grant_permission_button"),
                    ) {
                        Text("Enable notification permission")
                    }
                }
            }

            YearOsCard {
                NotificationToggleRow(
                    title = "Morning brief",
                    subtitle = "Daily summary of top priorities.",
                    checked = morningEnabled,
                    onCheckedChange = {
                        morningEnabled = it
                        hasUserEdited = true
                    },
                    tag = "notif_morning_switch",
                )
                if (morningEnabled) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    OutlinedTextField(
                        value = morningTime,
                        onValueChange = {
                            morningTime = it
                            hasUserEdited = true
                            errorMsg = null
                        },
                        label = { Text("Morning brief time (HH:mm)") },
                        trailingIcon = {
                            IconButton(
                                onClick = { pickingMorningTime = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("notif_morning_time_picker"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "Pick morning brief time",
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_morning_time_input"),
                    )
                }
            }

            YearOsCard {
                NotificationToggleRow(
                    title = "Habit reminders",
                    subtitle = "Check-ins at each habit's set time.",
                    checked = habitEnabled,
                    onCheckedChange = {
                        habitEnabled = it
                        hasUserEdited = true
                    },
                    tag = "notif_habit_switch",
                )
            }

            YearOsCard {
                NotificationToggleRow(
                    title = "Evening reflection",
                    subtitle = "Evening prompt to log one line.",
                    checked = eveningEnabled,
                    onCheckedChange = {
                        eveningEnabled = it
                        hasUserEdited = true
                    },
                    tag = "notif_evening_switch",
                )
                if (eveningEnabled) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    OutlinedTextField(
                        value = eveningTime,
                        onValueChange = {
                            eveningTime = it
                            hasUserEdited = true
                            errorMsg = null
                        },
                        label = { Text("Evening reflection time (HH:mm)") },
                        trailingIcon = {
                            IconButton(
                                onClick = { pickingEveningTime = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("notif_evening_time_picker"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "Pick evening reflection time",
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("notif_evening_time_input"),
                    )
                }
            }

            YearOsCard {
                NotificationToggleRow(
                    title = "Silence during Deep Focus",
                    subtitle = "Pause nudges while timer runs.",
                    checked = silenceDuringFocus,
                    onCheckedChange = {
                        silenceDuringFocus = it
                        hasUserEdited = true
                    },
                    tag = "notif_silence_focus_switch",
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }

            YearOsPrimaryButton(
                text = "Save reminder schedule",
                onClick = {
                    val normalizedMorning = CalendarEngine.normalizeTimeInput(morningTime)
                    val normalizedEvening = CalendarEngine.normalizeTimeInput(eveningTime)
                    when {
                        morningEnabled && normalizedMorning == null -> {
                            haptics.reject()
                            errorMsg = "Enter Morning time as HH:mm (for example 07:30)."
                        }
                        eveningEnabled && normalizedEvening == null -> {
                            haptics.reject()
                            errorMsg = "Enter Evening time as HH:mm (for example 21:00)."
                        }
                        else -> {
                            hasUserEdited = false
                            val safeMorning = normalizedMorning ?: prefs.morningBriefTime
                            val safeEvening = normalizedEvening ?: prefs.eveningReflectionTime
                            morningTime = safeMorning
                            eveningTime = safeEvening
                            onSaveNotificationPrefs(
                                morningEnabled,
                                safeMorning,
                                habitEnabled,
                                eveningEnabled,
                                safeEvening,
                                silenceDuringFocus,
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("notif_save_button"),
            )

            OutlinedButton(
                onClick = {
                    haptics.confirm()
                    if (onSendTestNotification != null) {
                        onSendTestNotification()
                    } else if (!YearOsNotificationHelper.sendTestNotification(context) &&
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                    ) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                shape = RoundedCornerShape(YearOsRadius.Full),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("notif_test_button"),
            ) {
                Text("Test notification sound & vibration", style = MaterialTheme.typography.labelLarge)
            }

            Text(
                text = "Reminders use Android WorkManager so battery stays protected; delivery timing may shift briefly under Doze mode.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    if (pickingMorningTime) {
        YearOsTimePickerDialog(
            initialTime24 = morningTime,
            onTimeSelected = { picked ->
                morningTime = picked
                hasUserEdited = true
                errorMsg = null
                pickingMorningTime = false
            },
            onDismiss = { pickingMorningTime = false },
        )
    }

    if (pickingEveningTime) {
        YearOsTimePickerDialog(
            initialTime24 = eveningTime,
            onTimeSelected = { picked ->
                eveningTime = picked
                hasUserEdited = true
                errorMsg = null
                pickingEveningTime = false
            },
            onDismiss = { pickingEveningTime = false },
        )
    }
}

@Composable
private fun NotificationToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String,
) {
    val haptics = rememberYearOsHaptics()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = { next ->
                haptics.toggle(next)
                onCheckedChange(next)
            },
            modifier = Modifier.testTag(tag),
        )
    }
}
