package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsDatePickerDialog
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsGoalSelectorField
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTimePickerDialog
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskEditorScreen(
    taskId: Long?,
    initialDateIso: String? = null,
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveTask: (DailyTaskEntity) -> Unit,
    onSaveTaskWithResult: ((DailyTaskEntity, (Boolean, String?) -> Unit) -> Unit)? = null,
    onDeleteTask: (Long) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val existing = remember(state.tasks, taskId) {
        if (taskId != null && taskId > 0L) state.tasks.firstOrNull { it.id == taskId } else null
    }
    val key = "${taskId ?: 0L}_${initialDateIso.orEmpty()}"

    var hydratedTaskId by rememberSaveable(key) { mutableStateOf<Long?>(null) }
    var hasUserEdited by rememberSaveable(key) { mutableStateOf(false) }
    var title by rememberSaveable(key) { mutableStateOf(existing?.title.orEmpty()) }
    var dateIso by rememberSaveable(key) { mutableStateOf(existing?.dateIso ?: initialDateIso ?: state.todayIso) }
    var startTime by rememberSaveable(key) { mutableStateOf(existing?.startTime.orEmpty()) }
    var durationText by rememberSaveable(key) { mutableStateOf((existing?.durationMinutes ?: 30).toString()) }
    var isTopPriority by rememberSaveable(key) { mutableStateOf(existing?.isTopPriority ?: false) }
    var recurrence by rememberSaveable(key) { mutableStateOf(existing?.recurrence ?: "None") }
    var linkedGoalId by rememberSaveable(key) { mutableStateOf(existing?.linkedGoalId) }
    var notes by rememberSaveable(key) { mutableStateOf(existing?.notes.orEmpty()) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }

    LaunchedEffect(existing?.id) {
        if (existing != null && hydratedTaskId != existing.id && !hasUserEdited) {
            title = existing.title
            dateIso = existing.dateIso
            startTime = existing.startTime
            durationText = existing.durationMinutes.toString()
            isTopPriority = existing.isTopPriority
            recurrence = existing.recurrence
            linkedGoalId = existing.linkedGoalId
            notes = existing.notes
            hydratedTaskId = existing.id
        }
    }

    val recurrences = listOf("None", "Daily", "Weekdays", "Weekly", "Monthly")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = if (existing == null) "New Task" else "Edit Task",
            subtitle = "Time block & priority",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = if (existing != null) {
                {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("task_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete task",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else null,
        )

        if ((taskId ?: 0L) > 0L && existing == null && !state.isLoading) {
            Box(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(YearOsSpacing.PageMargin),
                contentAlignment = Alignment.Center,
            ) {
                YearOsEmptyState(
                    icon = Icons.Rounded.Schedule,
                    title = "Task not found",
                    message = "This task may have been deleted or removed.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            return
        }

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
            YearOsCard {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        hasUserEdited = true
                        errorMessage = null
                    },
                    label = { Text("Task or focus block title") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_editor_title_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Top 3 Daily Priority",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Pins this item on your Today dashboard.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = isTopPriority,
                        onCheckedChange = {
                            isTopPriority = it
                            hasUserEdited = true
                        },
                        modifier = Modifier.testTag("task_editor_priority_switch"),
                    )
                }
            }

            YearOsCard {
                OutlinedTextField(
                    value = dateIso,
                    onValueChange = {
                        dateIso = it
                        hasUserEdited = true
                        errorMessage = null
                    },
                    label = { Text("Date (YYYY-MM-DD)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("task_editor_date_picker"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Pick task date",
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("task_editor_date_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    OutlinedTextField(
                        value = startTime,
                        onValueChange = {
                            startTime = it
                            hasUserEdited = true
                            errorMessage = null
                        },
                        label = { Text("Start (HH:mm)") },
                        trailingIcon = {
                            IconButton(
                                onClick = { showTimePicker = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("task_editor_time_picker"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Schedule,
                                    contentDescription = "Pick start time",
                                )
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("task_editor_time_input"),
                    )
                    OutlinedTextField(
                        value = durationText,
                        onValueChange = {
                            durationText = it.filter { c -> c.isDigit() }
                            hasUserEdited = true
                            errorMessage = null
                        },
                        label = { Text("Minutes") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = RoundedCornerShape(YearOsRadius.Md),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("task_editor_duration_input"),
                    )
                }
                val overlappingTask = remember(state.tasks, existing?.id, dateIso, startTime, durationText) {
                    val normDate = CalendarEngine.normalizeDateInput(dateIso)
                    val normStart = CalendarEngine.normalizeTimeInput(startTime)
                    val mins = durationText.toIntOrNull()
                    if (normDate == null || normStart == null || mins == null || mins <= 0) {
                        null
                    } else {
                        state.tasks.firstOrNull { other ->
                            other.id != (existing?.id ?: 0L) &&
                                other.startTime.isNotBlank() &&
                                CalendarEngine.isTaskScheduledForDate(other, normDate) &&
                                CalendarEngine.doTimeBlocksOverlap(normStart, mins, other.startTime, other.durationMinutes)
                        }
                    }
                }
                if (overlappingTask != null) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Text(
                        text = "Overlaps with \"${overlappingTask.title}\" (${overlappingTask.startTime} · ${overlappingTask.durationMinutes}m).",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.warning,
                        modifier = Modifier.testTag("task_overlap_warning"),
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                Text(
                    text = "Repeat",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    recurrences.forEach { rec ->
                        YearOsPillChip(
                            label = rec,
                            selected = recurrence == rec,
                            onClick = {
                                recurrence = rec
                                hasUserEdited = true
                            },
                            modifier = Modifier.testTag("task_recurrence_${rec.lowercase()}"),
                        )
                    }
                }
            }

            YearOsCard {
                if (state.allGoals.isNotEmpty()) {
                    YearOsGoalSelectorField(
                        goals = state.allGoals,
                        selectedGoalId = linkedGoalId,
                        onSelectGoal = {
                            linkedGoalId = it
                            hasUserEdited = true
                        },
                        label = "Link to goal (optional)",
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = {
                        notes = it
                        hasUserEdited = true
                    },
                    label = { Text("Notes (optional)") },
                    minLines = 2,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (errorMessage != null) {
                Text(
                    text = errorMessage!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            YearOsPrimaryButton(
                text = when {
                    isSaving -> "Saving..."
                    existing == null -> "Save to timeline"
                    else -> "Update task"
                },
                enabled = !isSaving,
                onClick = {
                    val normalizedDate = CalendarEngine.normalizeDateInput(dateIso)
                    val normalizedStart =
                        if (startTime.isBlank()) "" else CalendarEngine.normalizeTimeInput(startTime)
                    val mins = durationText.toIntOrNull()
                    when {
                        title.isBlank() -> errorMessage = "Enter a task title."
                        normalizedDate == null -> errorMessage = "Enter a valid date (YYYY-MM-DD)."
                        normalizedStart == null ->
                            errorMessage = "Enter start time as HH:mm or leave blank."
                        mins == null || mins !in 5..480 -> errorMessage = "Duration must be between 5 and 480 minutes."
                        else -> {
                            dateIso = normalizedDate
                            startTime = normalizedStart
                            val entity = DailyTaskEntity(
                                id = existing?.id ?: 0L,
                                title = title.trim(),
                                dateIso = normalizedDate,
                                startTime = normalizedStart,
                                durationMinutes = mins,
                                isTopPriority = isTopPriority,
                                isCompleted = existing?.isCompleted ?: false,
                                recurrence = recurrence,
                                linkedGoalId = linkedGoalId,
                                notes = notes.trim(),
                                createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                            )
                            val withResult = onSaveTaskWithResult
                            if (withResult != null) {
                                isSaving = true
                                withResult(entity) { ok, msg ->
                                    isSaving = false
                                    if (!ok) {
                                        errorMessage = msg ?: "Unable to save task."
                                    }
                                }
                            } else {
                                onSaveTask(entity)
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("task_editor_save_button"),
            )
        }
    }

    if (showDatePicker) {
        YearOsDatePickerDialog(
            initialDateIso = dateIso,
            onDateSelected = { pickedIso ->
                dateIso = pickedIso
                hasUserEdited = true
                errorMessage = null
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (showTimePicker) {
        YearOsTimePickerDialog(
            initialTime24 = startTime.ifBlank { "09:00" },
            onTimeSelected = { picked ->
                startTime = picked
                hasUserEdited = true
                errorMessage = null
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }

    if (showDeleteConfirm && existing != null) {
        YearOsConfirmationDialog(
            title = "Delete task?",
            message = "Remove \"${existing.title}\" from your planner?",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteTask(existing.id)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
