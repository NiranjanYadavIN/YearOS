package com.yearos.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.EventNote
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsAnimatedCheckCircle
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics
import kotlinx.coroutines.delay

@Composable
fun DailyPlannerScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onOpenTaskEditor: (Long?, String?) -> Unit,
    onToggleTask: (DailyTaskEntity, String) -> Unit,
    onSaveQuickNote: (String, String) -> Unit,
    onSaveQuickNoteWithResult: ((String, String, (Boolean, String?) -> Unit) -> Unit)? = null,
    onQuickNoteDraftChanged: (String, String) -> Unit = { _, _ -> },
    onToggleRestDay: (String) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val haptics = rememberYearOsHaptics()
    var selectedDateIso by rememberSaveable { mutableStateOf(state.todayIso) }

    val taskLogsByPair = remember(state.taskLogs) {
        state.taskLogs.associate { (it.taskId to it.dateIso) to it.completed }
    }
    val dayTasks = remember(state.tasks, selectedDateIso) {
        state.tasks
            .filter { CalendarEngine.isTaskScheduledForDate(it, selectedDateIso) }
            .sortedWith(compareBy<DailyTaskEntity> { it.startTime.ifBlank { "99:99" } }.thenByDescending { it.isTopPriority })
    }
    val topPriorities = remember(dayTasks) { dayTasks.filter { it.isTopPriority }.take(3) }
    val dayNote = remember(state.dayNotes, selectedDateIso) {
        state.dayNotes.firstOrNull { it.dateIso == selectedDateIso }
    }

    var hydratedNoteDate by rememberSaveable(selectedDateIso) { mutableStateOf<String?>(null) }
    var isQuickNoteDirty by rememberSaveable(selectedDateIso) { mutableStateOf(false) }
    var quickNoteDraft by rememberSaveable(selectedDateIso) {
        mutableStateOf(
            state.plannerQuickNoteDrafts[selectedDateIso] ?: dayNote?.quickNote.orEmpty(),
        )
    }
    var isSavingNote by remember { mutableStateOf(false) }
    var noteError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(dayNote?.quickNote, state.plannerQuickNoteDrafts[selectedDateIso], selectedDateIso) {
        val persistedDraft = state.plannerQuickNoteDrafts[selectedDateIso]
        if (hydratedNoteDate != selectedDateIso) {
            quickNoteDraft = persistedDraft ?: dayNote?.quickNote.orEmpty()
            hydratedNoteDate = selectedDateIso
            isQuickNoteDirty = persistedDraft != null
        } else if (!isQuickNoteDirty) {
            quickNoteDraft = persistedDraft ?: dayNote?.quickNote.orEmpty()
        }
    }

    var currentMinutesOfDay by remember { mutableIntStateOf(CalendarEngine.currentMinutesOfDay()) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                currentMinutesOfDay = CalendarEngine.currentMinutesOfDay()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            currentMinutesOfDay = CalendarEngine.currentMinutesOfDay()
            delay(60_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Daily Planner",
            subtitle = CalendarEngine.formatEditorialDate(selectedDateIso),
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = {
                Surface(
                    onClick = { onOpenTaskEditor(null, selectedDateIso) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("planner_add_task_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New task",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            },
        )

        Row(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxWidth()
                .padding(horizontal = YearOsSpacing.PageMargin, vertical = YearOsSpacing.Xs),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        haptics.tick()
                        selectedDateIso = CalendarEngine.addDays(selectedDateIso, -1)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("planner_prev_day"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Previous day",
                    )
                }
                TextButton(
                    onClick = {
                        haptics.tick()
                        selectedDateIso = state.todayIso
                    },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("planner_today_chip"),
                ) {
                    Text(
                        text = if (selectedDateIso == state.todayIso) "Today" else CalendarEngine.formatShortMonthDay(selectedDateIso),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                IconButton(
                    onClick = {
                        haptics.tick()
                        selectedDateIso = CalendarEngine.addDays(selectedDateIso, 1)
                    },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("planner_next_day"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        contentDescription = "Next day",
                    )
                }
            }

            TextButton(
                onClick = {
                    haptics.toggle(dayNote?.isRestDay != true)
                    onToggleRestDay(selectedDateIso)
                },
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("planner_rest_day_toggle"),
            ) {
                Text(
                    text = if (dayNote?.isRestDay == true) "Rest day active" else "Mark rest day",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (dayNote?.isRestDay == true) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .widthIn(max = 600.dp)
                .fillMaxSize()
                .imePadding()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("daily_planner_list"),
            contentPadding = PaddingValues(
                start = YearOsSpacing.PageMargin,
                end = YearOsSpacing.PageMargin,
                top = YearOsSpacing.Xs,
                bottom = YearOsSpacing.Xl,
            ),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {

            if (topPriorities.isNotEmpty()) {
                item(key = "top_priorities") {
                    YearOsTonalBanner {
                        Text(
                            text = "TOP PRIORITIES",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                        topPriorities.forEach { task ->
                            val isDoneOnDate = AnalyticsEngine.isTaskCompletedOnDate(task, selectedDateIso, taskLogsByPair)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        if (isDoneOnDate) haptics.toggle(false) else haptics.confirm()
                                        onToggleTask(task, selectedDateIso)
                                    }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                            ) {
                                YearOsAnimatedCheckCircle(
                                    checked = isDoneOnDate,
                                    onCheckedChange = { checked ->
                                        if (checked) haptics.confirm() else haptics.toggle(false)
                                        onToggleTask(task, selectedDateIso)
                                    },
                                    contentDescription = if (isDoneOnDate) "Mark ${task.title} incomplete" else "Mark ${task.title} complete",
                                )
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        textDecoration = if (isDoneOnDate) TextDecoration.LineThrough else TextDecoration.None,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            item(key = "schedule_header") {
                Text(
                    text = "Time blocks & tasks",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            if (dayTasks.isEmpty()) {
                item(key = "schedule_empty") {
                    YearOsEmptyState(
                        icon = Icons.AutoMirrored.Rounded.EventNote,
                        title = "Open schedule",
                        message = "No time blocks or tasks for ${CalendarEngine.formatShortMonthDay(selectedDateIso)}.",
                        actionLabel = "Add time block",
                        onAction = { onOpenTaskEditor(null, selectedDateIso) },
                    )
                }
            } else {
                items(dayTasks, key = { it.id }) { task ->
                    val yesterdayIso = remember(state.todayIso) { CalendarEngine.addDays(state.todayIso, -1) }
                    val isActiveBlock = selectedDateIso == state.todayIso &&
                        task.startTime.isNotBlank() &&
                        (
                            CalendarEngine.isTaskBlockActiveNow(
                                startTime = task.startTime,
                                durationMinutes = task.durationMinutes,
                                nowMinutes = currentMinutesOfDay,
                            ) || (
                                CalendarEngine.isTaskScheduledForDate(task, yesterdayIso) &&
                                    CalendarEngine.isTaskBlockActiveNow(
                                        startTime = task.startTime,
                                        durationMinutes = task.durationMinutes,
                                        nowMinutes = currentMinutesOfDay,
                                        isPreviousDayTask = true,
                                    )
                                )
                            )
                    val containerColor = if (isActiveBlock) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    }
                    val contentColor = if (isActiveBlock) {
                        MaterialTheme.colorScheme.onPrimaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }

                    Surface(
                        shape = RoundedCornerShape(YearOsRadius.Xl),
                        color = containerColor,
                        shadowElevation = if (ext.isDark || isActiveBlock) 0.dp else 2.dp,
                        border = if (isActiveBlock) null else BorderStroke(1.dp, ext.subtleCardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                haptics.tick()
                                onOpenTaskEditor(task.id, null)
                            }
                            .testTag("planner_task_card_${task.id}"),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(YearOsSpacing.Md),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                        ) {
                            val isDoneOnDate = AnalyticsEngine.isTaskCompletedOnDate(task, selectedDateIso, taskLogsByPair)
                            YearOsAnimatedCheckCircle(
                                checked = isDoneOnDate,
                                onCheckedChange = { checked ->
                                    if (checked) haptics.confirm() else haptics.toggle(false)
                                    onToggleTask(task, selectedDateIso)
                                },
                                contentDescription = if (isDoneOnDate) "Mark ${task.title} incomplete" else "Mark ${task.title} complete",
                                modifier = Modifier.testTag("planner_task_checkbox_${task.id}"),
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = task.title,
                                    style = MaterialTheme.typography.titleMedium.copy(
                                        textDecoration = if (isDoneOnDate) TextDecoration.LineThrough else TextDecoration.None,
                                    ),
                                    color = contentColor,
                                )
                                val timeLabel = if (task.startTime.isNotBlank()) {
                                    "${task.startTime} · ${task.durationMinutes}m"
                                } else {
                                    "Anytime · ${task.durationMinutes}m"
                                }
                                val recur = if (task.recurrence != "None") " · ${task.recurrence}" else ""
                                Text(
                                    text = "$timeLabel$recur",
                                    style = MonoLabelTextStyle,
                                    color = if (isActiveBlock) contentColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (task.isTopPriority) {
                                Text(
                                    text = "Priority",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isActiveBlock) contentColor else MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "quick_notes") {
                YearOsCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Quick scratchpad",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        TextButton(
                            enabled = !isSavingNote,
                            onClick = {
                                haptics.confirm()
                                val withResult = onSaveQuickNoteWithResult
                                if (withResult != null) {
                                    isSavingNote = true
                                    withResult(selectedDateIso, quickNoteDraft) { ok, msg ->
                                        isSavingNote = false
                                        if (ok) {
                                            isQuickNoteDirty = false
                                            noteError = null
                                        } else {
                                            noteError = msg ?: "Unable to save note."
                                        }
                                    }
                                } else {
                                    onSaveQuickNote(selectedDateIso, quickNoteDraft)
                                    isQuickNoteDirty = false
                                    noteError = null
                                }
                            },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("planner_save_note_button"),
                        ) {
                            Text(if (isSavingNote) "Saving..." else "Save note")
                        }
                    }
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    OutlinedTextField(
                        value = quickNoteDraft,
                        onValueChange = {
                            quickNoteDraft = it
                            isQuickNoteDirty = true
                            noteError = null
                            onQuickNoteDraftChanged(selectedDateIso, it)
                        },
                        placeholder = { Text("Notes for ${CalendarEngine.formatShortMonthDay(selectedDateIso)}...") },
                        minLines = 3,
                        shape = RoundedCornerShape(YearOsRadius.Lg),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                            unfocusedBorderColor = Color.Transparent,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("planner_quick_note_input"),
                    )
                    if (!noteError.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        Text(
                            text = noteError!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }
}
