package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.HabitEntity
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
fun HabitEditorScreen(
    habitId: Long?,
    initialGoalId: Long? = null,
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveHabit: (HabitEntity) -> Unit,
    onSaveHabitWithResult: ((HabitEntity, (Boolean, String?) -> Unit) -> Unit)? = null,
    onDeleteHabit: (Long) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val existing = remember(state.allHabits, habitId) {
        if (habitId != null && habitId > 0L) state.allHabits.firstOrNull { it.id == habitId } else null
    }

    val key = "${habitId ?: 0L}_${initialGoalId ?: 0L}"
    var hydratedHabitId by rememberSaveable(key) { mutableStateOf<Long?>(null) }
    var hasUserEdited by rememberSaveable(key) { mutableStateOf(false) }
    var title by rememberSaveable(key) { mutableStateOf(existing?.title.orEmpty()) }
    var timeOfDay by rememberSaveable(key) { mutableStateOf(existing?.timeOfDay ?: "Morning") }
    var reminderTime by rememberSaveable(key) { mutableStateOf(existing?.reminderTime ?: "08:00") }
    var daysMaskDraft by rememberSaveable(key) { mutableStateOf(existing?.daysMask ?: "1,2,3,4,5,6,7") }
    val selectedDays = remember(daysMaskDraft) {
        daysMaskDraft.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }
    var linkedGoalId by rememberSaveable(key) { mutableStateOf(existing?.linkedGoalId ?: initialGoalId) }
    var startDateIso by rememberSaveable(key) {
        mutableStateOf(
            existing?.startDateIso?.takeIf { it.isNotBlank() }
                ?: existing?.createdAtMillis?.takeIf { it > 0L }?.let { CalendarEngine.millisToIso(it) }
                ?: state.todayIso,
        )
    }
    var restDayProtection by rememberSaveable(key) { mutableStateOf(existing?.restDayProtection ?: true) }
    var isActive by rememberSaveable(key) { mutableStateOf(existing?.isActive ?: true) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showTimePicker by remember { mutableStateOf(false) }
    var showStartDatePicker by remember { mutableStateOf(false) }

    LaunchedEffect(existing?.id) {
        if (existing != null && hydratedHabitId != existing.id && !hasUserEdited) {
            title = existing.title
            timeOfDay = existing.timeOfDay
            reminderTime = existing.reminderTime
            daysMaskDraft = existing.daysMask
            linkedGoalId = existing.linkedGoalId
            startDateIso = existing.startDateIso.takeIf { it.isNotBlank() }
                ?: existing.createdAtMillis.takeIf { it > 0L }?.let { CalendarEngine.millisToIso(it) }
                ?: state.todayIso
            restDayProtection = existing.restDayProtection
            isActive = existing.isActive
            hydratedHabitId = existing.id
        }
    }

    val dayLabels = listOf(1 to "M", 2 to "T", 3 to "W", 4 to "T", 5 to "F", 6 to "S", 7 to "S")
    val periods = listOf("Morning", "Daytime", "Evening")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = if (existing == null) "New Habit" else "Edit Habit",
            subtitle = "${selectedDays.size} days / week",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = if (existing != null) {
                {
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("habit_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete habit",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else null,
        )

        if ((habitId ?: 0L) > 0L && existing == null && !state.isLoading) {
            Box(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(YearOsSpacing.PageMargin),
                contentAlignment = Alignment.Center,
            ) {
                YearOsEmptyState(
                    icon = Icons.Rounded.Schedule,
                    title = "Habit not found",
                    message = "This habit may have been deleted or removed.",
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
                    label = { Text("Habit name") },
                    placeholder = { Text("e.g., 20 min mobility") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habit_editor_name_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                Text(
                    text = "Time of day",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    periods.forEach { period ->
                        YearOsPillChip(
                            label = period,
                            selected = timeOfDay == period,
                            onClick = {
                                timeOfDay = period
                                hasUserEdited = true
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("habit_period_${period.lowercase()}"),
                        )
                    }
                }
            }

            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Weekly schedule",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${selectedDays.size} days / week",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    dayLabels.forEach { (dayNum, letter) ->
                        val active = dayNum in selectedDays
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(YearOsRadius.Full))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                )
                                .clickable {
                                    val nextDays = if (active && selectedDays.size > 1) {
                                        selectedDays - dayNum
                                    } else {
                                        selectedDays + dayNum
                                    }
                                    daysMaskDraft = nextDays.sorted().joinToString(",")
                                    hasUserEdited = true
                                }
                                .testTag("habit_day_$dayNum"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = letter,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                OutlinedTextField(
                    value = reminderTime,
                    onValueChange = {
                        reminderTime = it
                        hasUserEdited = true
                        errorMessage = null
                    },
                    label = { Text("Reminder time (HH:mm)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showTimePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("habit_reminder_time_picker"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = "Pick reminder time",
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habit_reminder_time_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                OutlinedTextField(
                    value = startDateIso,
                    onValueChange = {
                        startDateIso = it
                        hasUserEdited = true
                        errorMessage = null
                    },
                    label = { Text("Start date (YYYY-MM-DD)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showStartDatePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("habit_start_date_picker"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Pick start date",
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("habit_start_date_input"),
                )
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
                        label = "Link to annual goal (optional)",
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Rest-day protection",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Keep your streak intact on marked rest days.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = restDayProtection,
                        onCheckedChange = {
                            restDayProtection = it
                            hasUserEdited = true
                        },
                        modifier = Modifier.testTag("habit_rest_protection_switch"),
                    )
                }
                if (existing != null) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Habit active",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Paused habits won't count against streaks or reminders.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Switch(
                            checked = isActive,
                            onCheckedChange = {
                                isActive = it
                                hasUserEdited = true
                            },
                            modifier = Modifier.testTag("habit_active_switch"),
                        )
                    }
                }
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
                    existing == null -> "Save habit"
                    else -> "Update habit"
                },
                enabled = !isSaving,
                onClick = {
                    val normalizedTime = CalendarEngine.normalizeTimeInput(reminderTime)
                    val normalizedStart = CalendarEngine.normalizeDateInput(startDateIso)
                    when {
                        title.isBlank() -> errorMessage = "Enter a habit name."
                        normalizedTime == null -> errorMessage = "Enter time as HH:mm (for example 07:30)."
                        normalizedStart == null -> errorMessage = "Enter start date as YYYY-MM-DD."
                        selectedDays.isEmpty() -> errorMessage = "Select at least one day of the week."
                        else -> {
                            reminderTime = normalizedTime
                            startDateIso = normalizedStart
                            val entity = HabitEntity(
                                id = existing?.id ?: 0L,
                                title = title.trim(),
                                timeOfDay = timeOfDay,
                                reminderTime = normalizedTime,
                                daysMask = selectedDays.sorted().joinToString(","),
                                linkedGoalId = linkedGoalId,
                                restDayProtection = restDayProtection,
                                isActive = isActive,
                                createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                                startDateIso = normalizedStart,
                            )
                            val withResult = onSaveHabitWithResult
                            if (withResult != null) {
                                isSaving = true
                                withResult(entity) { ok, msg ->
                                    isSaving = false
                                    if (!ok) {
                                        errorMessage = msg ?: "Unable to save habit."
                                    }
                                }
                            } else {
                                onSaveHabit(entity)
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("habit_editor_save_button"),
            )
        }
    }

    if (showTimePicker) {
        YearOsTimePickerDialog(
            initialTime24 = reminderTime,
            onTimeSelected = { picked ->
                reminderTime = picked
                hasUserEdited = true
                errorMessage = null
                showTimePicker = false
            },
            onDismiss = { showTimePicker = false },
        )
    }

    if (showStartDatePicker) {
        YearOsDatePickerDialog(
            initialDateIso = startDateIso,
            onDateSelected = { pickedIso ->
                startDateIso = pickedIso
                hasUserEdited = true
                errorMessage = null
                showStartDatePicker = false
            },
            onDismiss = { showStartDatePicker = false },
        )
    }

    if (showDeleteConfirm && existing != null) {
        YearOsConfirmationDialog(
            title = "Delete habit?",
            message = "This removes \"${existing.title}\" and its check-in history from this device.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteHabit(existing.id)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
