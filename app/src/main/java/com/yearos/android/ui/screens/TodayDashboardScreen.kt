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
import androidx.compose.foundation.layout.imePadding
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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsProgressBar
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import kotlin.math.roundToInt

@Composable
fun TodayDashboardScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onOpenYear: () -> Unit,
    onOpenDeepFocus: () -> Unit,
    onOpenDailyPlanner: () -> Unit,
    onOpenTaskEditor: (Long?) -> Unit,
    onOpenHabits: () -> Unit,
    onOpenHabitEditor: (Long?) -> Unit,
    onOpenGoalDetail: (Long) -> Unit,
    onOpenComebackMode: () -> Unit,
    onToggleTask: (DailyTaskEntity) -> Unit,
    onToggleHabit: (Long) -> Unit,
    onSaveReflection: (String) -> Unit,
    onOpenGoals: () -> Unit = {},
    onOpenJournal: () -> Unit = {},
) {
    val ext = LocalYearOsColors.current
    val todayIso = state.todayIso
    val year = state.currentYear
    val dayOfYear = CalendarEngine.dayOfYear(todayIso)
    val totalDays = CalendarEngine.daysInYear(year)
    val yearFraction = CalendarEngine.yearProgressFraction(year, todayIso)
    val yearPctFormatted = String.format("%.1f%%", yearFraction * 100f)
    val daysRemaining = CalendarEngine.daysRemainingInYear(year, todayIso)
    val greeting = CalendarEngine.greetingForHour()
    val displayName = state.preferences.userName.trim()
    val headerTitle = if (displayName.isNotEmpty()) "$greeting, $displayName" else greeting

    val daysAway = remember(todayIso, state.habitLogs, state.focusSessions, state.journalEntries, state.tasks, state.taskLogs) {
        AnalyticsEngine.daysSinceLastActivity(
            todayIso = todayIso,
            habitLogs = state.habitLogs,
            focusSessions = state.focusSessions,
            journalEntries = state.journalEntries,
            tasks = state.tasks,
            taskLogs = state.taskLogs,
        )
    }

    val taskLogsByPair = remember(state.taskLogs) {
        state.taskLogs.associate { (it.taskId to it.dateIso) to it.completed }
    }
    val scheduledTodayTasks = remember(state.tasks, todayIso) {
        state.tasks.filter { CalendarEngine.isTaskScheduledForDate(it, todayIso) }
    }
    val topPriorities = remember(scheduledTodayTasks) {
        val top = scheduledTodayTasks.filter { it.isTopPriority }
        (if (top.isNotEmpty()) top else scheduledTodayTasks).take(3)
    }

    val todayHabits = remember(state.habits, todayIso) {
        state.habits.filter { CalendarEngine.isHabitScheduledForDate(it, todayIso) }
    }
    val completedHabitIds = remember(state.habitLogs, todayIso) {
        state.habitLogs.filter { it.dateIso == todayIso && it.completed }.map { it.habitId }.toSet()
    }

    val focusMinutesToday = remember(state.focusSessions, todayIso) {
        state.focusSessions
            .filter { it.dateIso == todayIso && AnalyticsEngine.isDeepFocusSession(it) }
            .sumOf { it.durationMinutes }
    }
    val focusSessionsTodayCount = remember(state.focusSessions, todayIso) {
        state.focusSessions.count { it.dateIso == todayIso && AnalyticsEngine.isDeepFocusSession(it) }
    }

    val nextMilestone = remember(state.milestones, state.goals) {
        val activeGoalIds = state.goals.filter { !it.isArchived && !it.isCompleted }.map { it.id }.toSet()
        state.milestones
            .filter { !it.isCompleted && it.goalId in activeGoalIds }
            .sortedBy { it.dueDateIso }
            .firstOrNull()
    }

    val existingDayNote = remember(state.dayNotes, todayIso) {
        state.dayNotes.firstOrNull { it.dateIso == todayIso }
    }
    var hydratedReflectionDate by rememberSaveable(todayIso) { mutableStateOf<String?>(null) }
    var isReflectionDirty by rememberSaveable(todayIso) { mutableStateOf(false) }
    var reflectionDraft by rememberSaveable(todayIso) {
        mutableStateOf(existingDayNote?.dailyReflection.orEmpty())
    }
    LaunchedEffect(todayIso, existingDayNote?.dailyReflection) {
        if (hydratedReflectionDate != todayIso) {
            reflectionDraft = existingDayNote?.dailyReflection.orEmpty()
            hydratedReflectionDate = todayIso
            isReflectionDirty = false
        } else if (!isReflectionDirty) {
            reflectionDraft = existingDayNote?.dailyReflection.orEmpty()
        }
    }

    val nextFocusTask = topPriorities.firstOrNull {
        !AnalyticsEngine.isTaskCompletedOnDate(it, todayIso, taskLogsByPair)
    }?.title ?: state.focusTimer.activeTaskTitle.ifBlank { "Deep Focus Session" }
    val timerTotalMinutes = (state.focusTimer.totalSeconds / 60).coerceAtLeast(1)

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = YearOsSpacing.PageMargin)
                .padding(top = YearOsSpacing.Lg, bottom = YearOsSpacing.NavClearance),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Lg),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    Text(
                        text = "${CalendarEngine.formatEditorialDate(todayIso)} · Day $dayOfYear of $totalDays",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = headerTitle,
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                YearOsThemeToggleButton(
                    isDark = ext.isDark,
                    onToggle = onToggleTheme,
                )
            }

            if (existingDayNote?.isRestDay == true) {
                Surface(
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.testTag("today_rest_day_badge"),
                ) {
                    Text(
                        text = "Rest day active",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = YearOsSpacing.Md, vertical = 6.dp),
                    )
                }
            }

            // Gentle Comeback Mode suggestion if away >= 3 days
            if (daysAway >= 3) {
                YearOsTonalBanner(
                    modifier = Modifier
                        .clickable(onClick = onOpenComebackMode)
                        .testTag("comeback_suggestion_banner"),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                text = "Welcome back · $daysAway quiet days",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                            Text(
                                text = "Try a 2-min reset in Comeback Mode.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            imageVector = Icons.Rounded.SelfImprovement,
                            contentDescription = "Open Comeback Mode",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Year Progress Strip (Editorial Hairline)
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Text(
                        text = "$year Year Progress",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = yearPctFormatted,
                        style = MonoLargeTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                YearOsProgressBar(progress = yearFraction)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$daysRemaining days remaining in $year",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Open Year",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(YearOsRadius.Default))
                            .clickable(onClick = onOpenYear)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("today_open_year_link"),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Primary Focus Callout
            Surface(
                onClick = onOpenDeepFocus,
                shape = RoundedCornerShape(YearOsRadius.Xl),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("today_deep_focus_card"),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(YearOsSpacing.Md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        Text(
                            text = if (state.focusTimer.isRunning) "Running · Deep Focus" else "Up next · Deep Focus",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Text(
                            text = nextFocusTask,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "$timerTotalMinutes min ${state.focusTimer.modeLabel} · Tap to focus",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(
                                if (ext.isDark) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Start Deep Focus",
                            tint = if (ext.isDark) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }

            // Three Daily Priorities
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Today's three priorities",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        Text(
                            text = "Timeline",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(YearOsRadius.Default))
                                .clickable(onClick = onOpenDailyPlanner)
                                .padding(4.dp)
                                .testTag("today_timeline_link"),
                        )
                        IconButton(
                            onClick = { onOpenTaskEditor(null) },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("today_add_priority_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add priority",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }

                if (topPriorities.isEmpty()) {
                    YearOsCard(onClick = { onOpenTaskEditor(null) }) {
                        Text(
                            text = "No priorities set for today",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        Text(
                            text = "Tap to add top priorities.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(YearOsRadius.Xl),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(horizontal = YearOsSpacing.Md)) {
                            topPriorities.forEachIndexed { idx, task ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                }
                                val isDoneToday = AnalyticsEngine.isTaskCompletedOnDate(task, todayIso, taskLogsByPair)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(56.dp)
                                        .clickable { onToggleTask(task) }
                                        .testTag("today_priority_row_${task.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                                ) {
                                    Checkbox(
                                        checked = isDoneToday,
                                        onCheckedChange = { onToggleTask(task) },
                                    )
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            textDecoration = if (isDoneToday) TextDecoration.LineThrough else TextDecoration.None,
                                        ),
                                        color = if (isDoneToday) {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        } else {
                                            MaterialTheme.colorScheme.onSurface
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (task.startTime.isNotBlank()) {
                                        Text(
                                            text = task.startTime,
                                            style = MonoLabelTextStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    IconButton(
                                        onClick = { onOpenTaskEditor(task.id) },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("today_priority_edit_${task.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Edit,
                                            contentDescription = "Edit ${task.title}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Habit Completion Rhythm
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                val doneCount = todayHabits.count { it.id in completedHabitIds }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        Text(
                            text = "Habits",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (todayHabits.isNotEmpty()) {
                            Text(
                                text = "$doneCount of ${todayHabits.size} done",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text = "All habits",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(YearOsRadius.Default))
                            .clickable(onClick = onOpenHabits)
                            .padding(4.dp)
                            .testTag("today_all_habits_link"),
                    )
                }

                if (todayHabits.isEmpty()) {
                    YearOsCard(onClick = { onOpenHabitEditor(null) }) {
                        Text(
                            text = "No daily habits scheduled yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        Text(
                            text = "Tap to create a habit.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    val rows = todayHabits.take(6).chunked(2)
                    Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                        rows.forEach { pair ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                            ) {
                                pair.forEach { habit ->
                                    val done = habit.id in completedHabitIds
                                    HabitQuickPill(
                                        habit = habit,
                                        done = done,
                                        onClick = { onToggleHabit(habit.id) },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                if (pair.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                        if (todayHabits.size > 6) {
                            Surface(
                                onClick = onOpenHabits,
                                shape = RoundedCornerShape(YearOsRadius.Full),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("today_view_more_habits_pill"),
                            ) {
                                Text(
                                    text = "View all ${todayHabits.size} habits",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = YearOsSpacing.Md, vertical = 10.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Upcoming Milestone & Focus Stats Split
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                YearOsCard(
                    modifier = Modifier
                        .weight(1f)
                        .let { if (nextMilestone == null) it.testTag("today_empty_milestone_card") else it },
                    onClick = {
                        if (nextMilestone != null) onOpenGoalDetail(nextMilestone.goalId)
                        else onOpenGoals()
                    },
                ) {
                    Text(
                        text = "Next milestone",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                    if (nextMilestone != null) {
                        val daysLeft = CalendarEngine.daysBetween(todayIso, nextMilestone.dueDateIso)
                        val countdown = when {
                            daysLeft > 0 -> "In $daysLeft days · ${CalendarEngine.formatShortMonthDay(nextMilestone.dueDateIso)}"
                            daysLeft == 0 -> "Due today"
                            else -> "${-daysLeft}d past · ${CalendarEngine.formatShortMonthDay(nextMilestone.dueDateIso)}"
                        }
                        Text(
                            text = nextMilestone.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        Text(
                            text = countdown,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    } else {
                        Text(
                            text = "None scheduled",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        Text(
                            text = "Add a goal milestone",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                YearOsCard(
                    modifier = Modifier.weight(1f),
                    onClick = onOpenDeepFocus,
                ) {
                    Text(
                        text = "Focus today",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                    val hours = focusMinutesToday / 60
                    val mins = focusMinutesToday % 60
                    val formattedFocus = if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
                    Text(
                        text = formattedFocus,
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Text(
                        text = "$focusSessionsTodayCount session${if (focusSessionsTodayCount == 1) "" else "s"} logged",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // Quiet Daily Reflection
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Daily reflection",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Full journal",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clip(RoundedCornerShape(YearOsRadius.Default))
                            .clickable(onClick = onOpenJournal)
                            .padding(horizontal = 4.dp, vertical = 4.dp)
                            .testTag("today_open_journal_link"),
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Text(
                    text = "One win for today?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = reflectionDraft,
                    onValueChange = {
                        reflectionDraft = it
                        isReflectionDirty = true
                    },
                    placeholder = { Text("Write a single honest line...") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("today_reflection_input"),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = {
                            onSaveReflection(reflectionDraft)
                            isReflectionDirty = false
                        },
                        enabled = reflectionDraft.isNotBlank(),
                        modifier = Modifier.testTag("today_reflection_save_button"),
                    ) {
                        Text(
                            text = "Save reflection",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (reflectionDraft.isNotBlank()) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HabitQuickPill(
    habit: HabitEntity,
    done: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ext = LocalYearOsColors.current
    val bg = when {
        done && ext.isDark -> MaterialTheme.colorScheme.primaryContainer
        done -> MaterialTheme.colorScheme.surfaceContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val fg = when {
        done && ext.isDark -> MaterialTheme.colorScheme.onPrimaryContainer
        done -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val border = if (done) bg else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = modifier
            .height(52.dp)
            .clip(RoundedCornerShape(YearOsRadius.Lg))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(YearOsRadius.Lg))
            .clickable(onClick = onClick)
            .padding(horizontal = YearOsSpacing.Md)
            .testTag("today_habit_pill_${habit.id}"),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = habit.title,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (done) Icons.Rounded.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
            contentDescription = if (done) "${habit.title} completed" else "${habit.title} pending",
            tint = if (done) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(18.dp),
        )
    }
}
