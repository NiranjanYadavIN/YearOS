package com.yearos.android.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@Composable
fun HabitTrackerScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onToggleHabitForDate: (Long, String) -> Unit,
    onOpenHabitEditor: (Long?) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val todayIso = state.todayIso
    val last7Days = remember(todayIso) { CalendarEngine.last7DaysIso(todayIso) }
    val completedSet = remember(state.habitLogs) {
        state.habitLogs.filter { it.completed }.map { it.habitId to it.dateIso }.toSet()
    }
    val scheduledToday = remember(state.habits, todayIso) {
        state.habits.filter { CalendarEngine.isHabitScheduledForDate(it, todayIso) }
    }
    val doneTodayCount = scheduledToday.count { (it.id to todayIso) in completedSet }
    val buckets = listOf("Morning", "Daytime", "Evening")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Habits",
            subtitle = "$doneTodayCount of ${scheduledToday.size} completed today",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = {
                Surface(
                    onClick = { onOpenHabitEditor(null) },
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
            // 7-Day Consistency Strip calculated strictly from real habit logs
            YearOsCard {
                Text(
                    text = "7-Day Rhythm",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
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
                        val doneCount = state.habits.count {
                            CalendarEngine.isHabitScheduledForDate(it, dayIso) && (it.id to dayIso) in completedSet
                        }
                        val scheduledCount = state.habits.count { habit ->
                            val createdIso = if (habit.createdAtMillis > 0L) CalendarEngine.millisToIso(habit.createdAtMillis) else ""
                            val doneOnDay = (habit.id to dayIso) in completedSet
                            val existedOnDay = createdIso.isBlank() || createdIso <= dayIso || doneOnDay
                            val protectedRestSkip = habit.restDayProtection && isRestDay && !doneOnDay
                            existedOnDay && CalendarEngine.isHabitScheduledForDate(habit, dayIso) && !protectedRestSkip
                        }
                        val allDone = scheduledCount > 0 && doneCount >= scheduledCount
                        val partial = doneCount > 0 && doneCount < scheduledCount
                        val isToday = dayIso == todayIso

                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        ) {
                            Text(
                                text = CalendarEngine.weekdaySingleLetter(dayIso),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            allDone -> MaterialTheme.colorScheme.primaryContainer
                                            partial -> MaterialTheme.colorScheme.surfaceContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerLow
                                        },
                                    )
                                    .border(
                                        width = if (isToday) 1.5.dp else 1.dp,
                                        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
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

            if (state.habits.isEmpty()) {
                YearOsEmptyState(
                    icon = Icons.Rounded.Repeat,
                    title = "No habits yet",
                    message = "Build small daily habits.",
                    actionLabel = "Create first habit",
                    onAction = { onOpenHabitEditor(null) },
                )
            } else {
                buckets.forEach { period ->
                    val bucketHabits = state.habits.filter { it.timeOfDay == period }
                    if (bucketHabits.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                            Text(
                                text = period.uppercase(),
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
                                    bucketHabits.forEachIndexed { idx, habit ->
                                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                        val isDone = (habit.id to todayIso) in completedSet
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
                                            scheduledToday = CalendarEngine.isHabitScheduledForDate(habit, todayIso),
                                            onToggle = { onToggleHabitForDate(habit.id, todayIso) },
                                            onEdit = { onOpenHabitEditor(habit.id) },
                                        )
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
    scheduledToday: Boolean,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = YearOsSpacing.Sm)
            .testTag("habit_tracker_row_${habit.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
    ) {
        IconButton(
            onClick = onToggle,
            modifier = Modifier
                .size(48.dp)
                .testTag("habit_toggle_${habit.id}"),
        ) {
            Icon(
                imageVector = if (isDone) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                contentDescription = if (isDone) "Mark ${habit.title} incomplete" else "Mark ${habit.title} complete",
                tint = if (isDone) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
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
            val schedLabel = if (scheduledToday) habit.reminderTime else "Not scheduled today"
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
