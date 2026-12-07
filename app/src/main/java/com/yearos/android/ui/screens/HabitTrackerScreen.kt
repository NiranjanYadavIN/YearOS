package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsAnimatedCheckCircle
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics

@Composable
fun HabitTrackerScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleHabitForDate: (Long, String) -> Unit,
    onOpenHabitEditor: (Long?) -> Unit,
    onSetHabitActive: (Long, Boolean) -> Unit = { _, _ -> },
) {
    val ext = LocalYearOsColors.current
    val haptics = rememberYearOsHaptics()
    val todayIso = state.todayIso
    var selectedDateIso by rememberSaveable { mutableStateOf(todayIso) }
    var showPaused by rememberSaveable { mutableStateOf(false) }

    val last7Days = remember(todayIso) { CalendarEngine.last7DaysIso(todayIso) }
    if (selectedDateIso !in last7Days) {
        selectedDateIso = todayIso
    }

    val completedSet = remember(state.habitLogs) {
        state.habitLogs.filter { it.completed }.map { it.habitId to it.dateIso }.toSet()
    }
    val earliestCompletedByHabit = remember(state.habitLogs) {
        state.habitLogs.filter { it.completed }.groupBy { it.habitId }
            .mapValues { (_, list) -> list.minOf { it.dateIso } }
    }
    val activeHabits = state.habits
    val pausedHabits = remember(state.allHabits) {
        state.allHabits.filter { !it.isActive }
    }
    val scheduledForSelected = remember(activeHabits, selectedDateIso) {
        activeHabits.filter { CalendarEngine.isHabitScheduledForDate(it, selectedDateIso) }
    }
    val doneSelectedCount = scheduledForSelected.count { (it.id to selectedDateIso) in completedSet }
    val buckets = listOf("Morning", "Daytime", "Evening")
    val dateLabel = if (selectedDateIso == todayIso) "today" else CalendarEngine.formatShortMonthDay(selectedDateIso)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Habits",
            subtitle = "$doneSelectedCount of ${scheduledForSelected.size} completed $dateLabel",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = {
                Surface(
                    onClick = {
                        haptics.tick()
                        onOpenHabitEditor(null)
                    },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("habits_add_button"),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = "New habit",
                            tint = MaterialTheme.colorScheme.onPrimary,
                        )
                    }
                }
            },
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
            // Interactive 7-Day Rhythm Strip (tap any day to back-fill or inspect)
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "7-Day Rhythm",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = if (selectedDateIso == todayIso) "Editing today" else "Editing ${CalendarEngine.formatShortMonthDay(selectedDateIso)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    val restDates = remember(state.dayNotes) {
                        state.dayNotes.filter { it.isRestDay }.map { it.dateIso }.toSet()
                    }
                    last7Days.forEach { dayIso ->
                        val isRestDay = dayIso in restDates
                        val doneCount = activeHabits.count {
                            CalendarEngine.isHabitScheduledForDate(it, dayIso) && (it.id to dayIso) in completedSet
                        }
                        val scheduledCount = activeHabits.count { habit ->
                            val startIso = AnalyticsEngine.effectiveHabitStartIso(habit, earliestCompletedByHabit[habit.id])
                            val doneOnDay = (habit.id to dayIso) in completedSet
                            val existedOnDay = startIso.isBlank() || startIso <= dayIso || doneOnDay
                            val protectedRestSkip = habit.restDayProtection && isRestDay && !doneOnDay
                            existedOnDay && CalendarEngine.isHabitScheduledForDate(habit, dayIso) && !protectedRestSkip
                        }
                        val allDone = scheduledCount > 0 && doneCount >= scheduledCount
                        val partial = doneCount > 0 && doneCount < scheduledCount
                        val isSelected = dayIso == selectedDateIso

                        Column(
                            modifier = Modifier
                                .clip(RoundedCornerShape(YearOsRadius.Md))
                                .clickable {
                                    haptics.tick()
                                    selectedDateIso = dayIso
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp)
                                .semantics {
                                    contentDescription = "${CalendarEngine.formatShortMonthDay(dayIso)}: $doneCount of $scheduledCount habits done"
                                }
                                .testTag("habits_day_chip_$dayIso"),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        ) {
                            Text(
                                text = CalendarEngine.weekdaySingleLetter(dayIso),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            allDone -> MaterialTheme.colorScheme.primaryContainer
                                            partial -> MaterialTheme.colorScheme.surfaceContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                    )
                                    .border(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = CircleShape,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "$doneCount",
                                    style = MonoLabelTextStyle,
                                    color = if (allDone) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }
                    }
                }
            }

            if (activeHabits.isEmpty() && pausedHabits.isEmpty()) {
                YearOsEmptyState(
                    icon = Icons.Rounded.Repeat,
                    title = "No habits yet",
                    message = "Build small daily habits.",
                    actionLabel = "Create first habit",
                    onAction = { onOpenHabitEditor(null) },
                )
            } else {
                if (activeHabits.isEmpty()) {
                    YearOsEmptyState(
                        icon = Icons.Rounded.Repeat,
                        title = "All habits paused",
                        message = "Resume a paused habit below or create a new one.",
                        actionLabel = "Create new habit",
                        onAction = { onOpenHabitEditor(null) },
                    )
                } else {
                    buckets.forEach { period ->
                        val bucketHabits = activeHabits.filter { it.timeOfDay == period }
                        if (bucketHabits.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                                Text(
                                    text = period.uppercase(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                YearOsCard {
                                    bucketHabits.forEachIndexed { idx, habit ->
                                        if (idx > 0) {
                                            HorizontalDivider(
                                                color = ext.subtleCardBorder,
                                                modifier = Modifier.padding(start = 52.dp),
                                            )
                                        }
                                        val isDone = (habit.id to selectedDateIso) in completedSet
                                        val streak = AnalyticsEngine.calculateHabitStreakDays(
                                            habit = habit,
                                            logs = state.habitLogs,
                                            dayNotes = state.dayNotes,
                                            referenceTodayIso = todayIso,
                                        )
                                        HabitTrackerRow(
                                            habit = habit,
                                            isDone = isDone,
                                            streakDays = streak,
                                            scheduledOnDate = CalendarEngine.isHabitScheduledForDate(habit, selectedDateIso),
                                            onToggle = {
                                                if (isDone) haptics.toggle(false) else haptics.confirm()
                                                onToggleHabitForDate(habit.id, selectedDateIso)
                                            },
                                            onPause = {
                                                haptics.tick()
                                                onSetHabitActive(habit.id, false)
                                            },
                                            onEdit = {
                                                haptics.tick()
                                                onOpenHabitEditor(habit.id)
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (pausedHabits.isNotEmpty()) {
                    YearOsCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable { showPaused = !showPaused }
                                .testTag("habits_paused_header"),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Paused habits (${pausedHabits.size})",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Icon(
                                imageVector = if (showPaused) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                                contentDescription = if (showPaused) "Collapse paused habits" else "Expand paused habits",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (showPaused) {
                            Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                            pausedHabits.forEachIndexed { idx, habit ->
                                if (idx > 0) {
                                    HorizontalDivider(color = ext.subtleCardBorder)
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = YearOsSpacing.Xs)
                                        .testTag("habit_paused_row_${habit.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clickable { onOpenHabitEditor(habit.id) },
                                    ) {
                                        Text(
                                            text = habit.title,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "${habit.timeOfDay} · ${habit.reminderTime}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            haptics.confirm()
                                            onSetHabitActive(habit.id, true)
                                        },
                                        shape = RoundedCornerShape(YearOsRadius.Full),
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .testTag("habit_resume_${habit.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Text("Resume")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitTrackerRow(
    habit: HabitEntity,
    isDone: Boolean,
    streakDays: Int,
    scheduledOnDate: Boolean,
    onToggle: () -> Unit,
    onPause: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = YearOsSpacing.Xs)
            .testTag("habit_tracker_row_${habit.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
    ) {
        YearOsAnimatedCheckCircle(
            checked = isDone,
            onCheckedChange = { onToggle() },
            contentDescription = if (isDone) "Mark ${habit.title} incomplete" else "Mark ${habit.title} complete",
            modifier = Modifier.testTag("habit_toggle_${habit.id}"),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onEdit),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = habit.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            val restLabel = if (habit.restDayProtection) " · Rest-protected" else ""
            val schedLabel = if (scheduledOnDate) habit.reminderTime else "Not scheduled on day"
            Text(
                text = "$schedLabel$restLabel",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (streakDays > 0) {
            Text(
                text = "${streakDays}d streak",
                style = MonoLabelTextStyle,
                color = MaterialTheme.colorScheme.primary,
            )
        }
        IconButton(
            onClick = onPause,
            modifier = Modifier
                .size(48.dp)
                .testTag("habit_pause_${habit.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.PauseCircleOutline,
                contentDescription = "Pause ${habit.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(
            onClick = onEdit,
            modifier = Modifier
                .size(48.dp)
                .testTag("habit_edit_${habit.id}"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Edit ${habit.title}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
