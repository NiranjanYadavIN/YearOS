package com.yearos.android.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoDisplayTimerStyle
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DeepFocusScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSelectPreset: (modeLabel: String, minutes: Int) -> Unit,
    onUpdateTaskTitle: (String) -> Unit,
    onToggleStartPause: () -> Unit,
    onResetTimer: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val haptics = rememberYearOsHaptics()
    val timer = state.focusTimer
    var taskDraft by rememberSaveable { mutableStateOf(timer.activeTaskTitle) }
    var pendingPreset by remember { mutableStateOf<Pair<String, Int>?>(null) }
    var hasPromptedNotificationPermission by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { /* Timer runs independently of permission grant */ }
    LaunchedEffect(timer.activeTaskTitle) {
        if (timer.activeTaskTitle.isNotBlank() && timer.activeTaskTitle != taskDraft) {
            taskDraft = timer.activeTaskTitle
        }
    }
    val todayQuickPickTasks = remember(state.tasks, state.taskLogs, state.todayIso) {
        val logMap = state.taskLogs.associate { (it.taskId to it.dateIso) to it.completed }
        state.tasks
            .filter { CalendarEngine.isTaskScheduledForDate(it, state.todayIso) }
            .filter { !AnalyticsEngine.isTaskCompletedOnDate(it, state.todayIso, logMap) }
            .sortedByDescending { it.isTopPriority }
            .take(5)
    }

    val mins = timer.remainingSeconds / 60
    val secs = timer.remainingSeconds % 60
    val timerFormatted = String.format(Locale.US, "%02d:%02d", mins, secs)
    val fraction = if (timer.totalSeconds > 0) {
        (timer.remainingSeconds.toFloat() / timer.totalSeconds.toFloat()).coerceIn(0f, 1f)
    } else {
        1f
    }

    val todaySessions = remember(state.focusSessions, state.todayIso) {
        state.focusSessions.filter { it.dateIso == state.todayIso }
    }
    val todayDeepFocusMinutes = remember(todaySessions) {
        todaySessions.filter(AnalyticsEngine::isDeepFocusSession).sumOf { it.durationMinutes }
    }
    val handlePresetClick: (String, Int) -> Unit = { label, presetMinutes ->
        when {
            timer.isRunning && label == timer.modeLabel -> Unit
            timer.isRunning -> pendingPreset = label to presetMinutes
            else -> onSelectPreset(label, presetMinutes)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Deep Focus",
            subtitle = if (state.preferences.silenceDuringFocus) "Reminders silenced while active" else "Timer persists locally",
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
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            // Mode Presets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                YearOsPillChip(
                    label = "25m Pomodoro",
                    selected = timer.modeLabel == "Pomodoro",
                    onClick = { handlePresetClick("Pomodoro", 25) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_preset_pomodoro"),
                )
                YearOsPillChip(
                    label = "50m Deep",
                    selected = timer.modeLabel == "Deep",
                    onClick = { handlePresetClick("Deep", 50) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_preset_deep"),
                )
                YearOsPillChip(
                    label = "5m Break",
                    selected = timer.modeLabel == "Break",
                    onClick = { handlePresetClick("Break", 5) },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("focus_preset_break"),
                )
            }

            // Circular Progress Timer Canvas (High-contrast primary ring in both Light & Dark)
            val trackColor = MaterialTheme.colorScheme.surfaceContainerLow
            val ringColor = MaterialTheme.colorScheme.primary
            val innerIndicatorColor = MaterialTheme.colorScheme.primary

            Box(
                modifier = Modifier
                    .size(240.dp)
                    .padding(YearOsSpacing.Sm),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 14.dp.toPx()
                    drawArc(
                        color = trackColor,
                        startAngle = -90f,
                        sweepAngle = 360f,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                    drawArc(
                        color = ringColor,
                        startAngle = -90f,
                        sweepAngle = 360f * fraction,
                        useCenter = false,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round),
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = timer.modeLabel.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = innerIndicatorColor,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Text(
                        text = timerFormatted,
                        style = MonoDisplayTimerStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.testTag("focus_timer_display"),
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Text(
                        text = if (timer.isRunning) "Focusing" else "Ready",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Task Label & Today's Quick Task Picker
            OutlinedTextField(
                value = taskDraft,
                onValueChange = {
                    taskDraft = it
                    onUpdateTaskTitle(it)
                },
                label = { Text("Focusing on") },
                placeholder = { Text("Current focus task") },
                singleLine = true,
                shape = RoundedCornerShape(YearOsRadius.Md),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("focus_task_input"),
            )

            if (todayQuickPickTasks.isNotEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    Text(
                        text = "Quick pick from today",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        todayQuickPickTasks.forEach { task ->
                            YearOsPillChip(
                                label = task.title,
                                selected = taskDraft.equals(task.title, ignoreCase = true),
                                onClick = {
                                    taskDraft = task.title
                                    onUpdateTaskTitle(task.title)
                                },
                                modifier = Modifier.testTag("focus_quick_pick_${task.id}"),
                            )
                        }
                    }
                }
            }

            // Controls
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
            ) {
                OutlinedButton(
                    onClick = {
                        haptics.tick()
                        onResetTimer()
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("focus_reset_button"),
                ) {
                    Icon(imageVector = Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text("Reset", style = MaterialTheme.typography.labelLarge)
                }
                Button(
                    onClick = {
                        if (timer.isRunning) haptics.tick() else haptics.confirm()
                        if (!timer.isRunning &&
                            !hasPromptedNotificationPermission &&
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            hasPromptedNotificationPermission = true
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        onToggleStartPause()
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.5f)
                        .heightIn(min = 52.dp)
                        .testTag("focus_start_pause_button"),
                ) {
                    Icon(
                        imageVector = if (timer.isRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                    Text(
                        text = if (timer.isRunning) "Pause" else "Start focus",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            Text(
                text = "Background completion uses WorkManager and may shift slightly under Android battery optimization.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth(),
            )

            // Today's Logged Sessions
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Today's sessions",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$todayDeepFocusMinutes min focus",
                        style = MonoLabelTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                if (todaySessions.isEmpty()) {
                    Text(
                        text = "Finished focus blocks appear here.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    todaySessions.forEachIndexed { idx, session ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = YearOsSpacing.Sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = session.taskTitle.ifBlank { "Deep Focus" },
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "${session.modeLabel} · ${CalendarEngine.formatTimeHourMinute(session.completedAtMillis)}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "${session.durationMinutes}m",
                                style = MonoLabelTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }
        }
    }

    val targetPreset = pendingPreset
    if (targetPreset != null) {
        YearOsConfirmationDialog(
            title = "Switch focus mode?",
            message = "Reset running ${timer.modeLabel} timer and switch to ${targetPreset.second}m ${targetPreset.first}?",
            confirmLabel = "Switch mode",
            onConfirm = {
                pendingPreset = null
                onSelectPreset(targetPreset.first, targetPreset.second)
            },
            onDismiss = { pendingPreset = null },
        )
    }
}
