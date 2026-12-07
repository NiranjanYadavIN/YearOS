package com.yearos.android.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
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
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsAnimatedCheckCircle
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsProgressBar
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.components.yearOsPressScale
import com.yearos.android.ui.theme.LocalReducedMotion
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLabelTextStyle
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics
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
    onOpenQuickAdd: (() -> Unit)? = null,
    onStartFocusWithTask: ((String) -> Unit)? = null,
) {
    val ext = LocalYearOsColors.current
    val haptics = rememberYearOsHaptics()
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
    val truePriorities = remember(scheduledTodayTasks) {
        scheduledTodayTasks.filter { it.isTopPriority }
    }
    val isPriorityFallback = truePriorities.isEmpty() && scheduledTodayTasks.isNotEmpty()
    val displayedTodayTasks = remember(truePriorities, scheduledTodayTasks) {
        (if (truePriorities.isNotEmpty()) truePriorities else scheduledTodayTasks).take(3)
    }
    val extraPrioritiesCount = (truePriorities.size - 3).coerceAtLeast(0)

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

    val nextFocusTask = displayedTodayTasks.firstOrNull {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    if (onOpenQuickAdd != null) {
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenQuickAdd()
                            },
                            shape = RoundedCornerShape(YearOsRadius.Full),
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("today_quick_add_button"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = YearOsSpacing.Sm, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Add,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "Quick add",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                )
                            }
                        }
                    }
                    YearOsThemeToggleButton(
                        isDark = ext.isDark,
                        onToggle = onToggleTheme,
                    )
                }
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
                                color = MaterialTheme.colorScheme.onSurface,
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

            // Year Progress Card (Clean Elevated Surface)
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "$year Progress",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "$daysRemaining days left",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        Text(
                            text = yearPctFormatted,
                            style = MonoLargeTextStyle,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenYear()
                            },
                            shape = RoundedCornerShape(YearOsRadius.Full),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.testTag("today_open_year_link"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Open Year",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                YearOsProgressBar(progress = yearFraction)
            }

            // Primary Focus Callout (Duolingo-inspired 3D tactile bed)
            val reducedMotion = LocalReducedMotion.current
            val focusInteraction = remember { MutableInteractionSource() }
            val focusPressed by focusInteraction.collectIsPressedAsState()
            val focusPressOffset by animateDpAsState(
                targetValue = if (focusPressed && !reducedMotion) 3.dp else 0.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessHigh,
                ),
                label = "focus_hero_press",
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .offset(y = 3.dp)
                        .clip(RoundedCornerShape(YearOsRadius.Xl))
                        .background(ext.accentButtonLip),
                )
                Surface(
                    onClick = {
                        haptics.confirm()
                        onOpenDeepFocus()
                    },
                    interactionSource = focusInteraction,
                    shape = RoundedCornerShape(YearOsRadius.Xl),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .offset { IntOffset(0, focusPressOffset.roundToPx()) }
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
                                text = if (state.focusTimer.isRunning) "RUNNING · DEEP FOCUS" else "UP NEXT · DEEP FOCUS",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f),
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
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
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
            }

            // Three Daily Priorities (clearly distinguishing Top Priorities vs Scheduled fallback)
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isPriorityFallback) "Scheduled today" else "Today's priorities",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("today_priorities_heading"),
                        )
                        if (isPriorityFallback) {
                            Text(
                                text = "Suggested from today's schedule · tap a task to star it",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        Surface(
                            onClick = {
                                haptics.tick()
                                onOpenDailyPlanner()
                            },
                            shape = RoundedCornerShape(YearOsRadius.Full),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            modifier = Modifier.testTag("today_timeline_link"),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Timeline",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onOpenTaskEditor(null)
                            },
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

                if (displayedTodayTasks.isEmpty()) {
                    YearOsCard(onClick = { onOpenTaskEditor(null) }) {
                        Text(
                            text = "No priorities set for today",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                        Text(
                            text = "Pick 1-3 things that will make today count.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    YearOsCard(modifier = Modifier.fillMaxWidth()) {
                        displayedTodayTasks.forEachIndexed { idx, task ->
                            if (idx > 0) {
                                HorizontalDivider(
                                    color = ext.subtleCardBorder,
                                    modifier = Modifier.padding(start = 52.dp),
                                )
                            }
                            val isDoneToday = AnalyticsEngine.isTaskCompletedOnDate(task, todayIso, taskLogsByPair)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 56.dp)
                                    .clip(RoundedCornerShape(YearOsRadius.Md))
                                    .clickable {
                                        if (isDoneToday) haptics.toggle(false) else haptics.confirm()
                                        onToggleTask(task)
                                    }
                                    .testTag("today_priority_row_${task.id}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                            ) {
                                YearOsAnimatedCheckCircle(
                                    checked = isDoneToday,
                                    onCheckedChange = { checked ->
                                        if (checked) haptics.confirm() else haptics.toggle(false)
                                        onToggleTask(task)
                                    },
                                    contentDescription = if (isDoneToday) "Mark ${task.title} incomplete" else "Mark ${task.title} complete",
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
                                    maxLines = 2,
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
                                if (onStartFocusWithTask != null && !isDoneToday) {
                                    IconButton(
                                        onClick = {
                                            haptics.confirm()
                                            onStartFocusWithTask(task.title)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("today_priority_focus_${task.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Focus on ${task.title}",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = {
                                        haptics.tick()
                                        onOpenTaskEditor(task.id)
                                    },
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
                        if (extraPrioritiesCount > 0) {
                            HorizontalDivider(color = ext.subtleCardBorder)
                            TextButton(
                                onClick = onOpenDailyPlanner,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("today_more_priorities_button"),
                            ) {
                                Text("+$extraPrioritiesCount more priorities in Timeline")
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
                                text = "$doneCount/${todayHabits.size}",
                                style = MonoLabelTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            haptics.tick()
                            onOpenHabits()
                        },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("today_all_habits_link"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "All habits",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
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
                                        onClick = {
                                            if (done) haptics.toggle(false) else haptics.confirm()
                                            onToggleHabit(habit.id)
                                        },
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
                                onClick = {
                                    haptics.tick()
                                    onOpenHabits()
                                },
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Next milestone",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Flag,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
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
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Focus today",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainerLow),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Timer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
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
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "Daily reflection",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "One win for today?",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        onClick = {
                            haptics.tick()
                            onOpenJournal()
                        },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.testTag("today_open_journal_link"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Full journal",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = reflectionDraft,
                    onValueChange = {
                        reflectionDraft = it
                        isReflectionDirty = true
                    },
                    placeholder = { Text("Write a single honest line...") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Lg),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        unfocusedBorderColor = Color.Transparent,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("today_reflection_input"),
                )
                val savedReflection = existingDayNote?.dailyReflection.orEmpty()
                val canSaveOrClear = (reflectionDraft.trim() != savedReflection.trim()) &&
                    (reflectionDraft.isNotBlank() || savedReflection.isNotBlank())
                val isClearingSaved = reflectionDraft.isBlank() && savedReflection.isNotBlank()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = YearOsSpacing.Xs),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = when {
                            isReflectionDirty && canSaveOrClear -> "Unsaved changes"
                            savedReflection.isNotBlank() -> "Saved locally"
                            else -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            haptics.confirm()
                            onSaveReflection(reflectionDraft)
                            isReflectionDirty = false
                        },
                        enabled = canSaveOrClear,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("today_reflection_save_button"),
                    ) {
                        Text(
                            text = if (isClearingSaved) "Clear reflection" else "Save reflection",
                            style = MaterialTheme.typography.labelMedium,
                            color = if (canSaveOrClear) {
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
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val targetBg = when {
        done && ext.isDark -> MaterialTheme.colorScheme.primaryContainer
        done -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surface
    }
    val targetFg = when {
        done && ext.isDark -> MaterialTheme.colorScheme.onPrimaryContainer
        done -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }
    val bg by animateColorAsState(
        targetValue = targetBg,
        animationSpec = tween(if (reducedMotion) 0 else 180),
        label = "habit_pill_bg",
    )
    val fg by animateColorAsState(
        targetValue = targetFg,
        animationSpec = tween(if (reducedMotion) 0 else 180),
        label = "habit_pill_fg",
    )
    val lipColor = if (done) {
        if (ext.isDark) ext.accentButtonLip else ext.surfaceButtonLip
    } else {
        ext.surfaceButtonLip
    }
    val pressOffset by animateDpAsState(
        targetValue = if (isPressed && !reducedMotion) 2.dp else 0.dp,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "habit_pill_press",
    )
    val shape = RoundedCornerShape(YearOsRadius.Lg)

    Box(
        modifier = modifier
            .padding(bottom = 2.dp)
            .yearOsPressScale(interactionSource, pressedScale = 0.97f),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = 2.dp)
                .clip(shape)
                .background(lipColor),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .offset { IntOffset(0, pressOffset.roundToPx()) }
                .shadow(
                    elevation = if (ext.isDark || done) 0.dp else 1.dp,
                    shape = shape,
                    ambientColor = Color.Black.copy(alpha = 0.05f),
                    spotColor = Color.Black.copy(alpha = 0.05f),
                )
                .clip(shape)
                .background(bg)
                .border(
                    width = 1.dp,
                    color = if (done) Color.Transparent else ext.subtleCardBorder,
                    shape = shape,
                )
                .clickable(
                    interactionSource = interactionSource,
                    indication = androidx.compose.material3.ripple(),
                    onClick = onClick,
                )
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
}
