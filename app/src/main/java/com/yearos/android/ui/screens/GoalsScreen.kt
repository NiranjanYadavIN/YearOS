package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsDatePickerDialog
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsProgressBar
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import kotlin.math.roundToInt

@Composable
fun GoalsScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onOpenGoalDetails: (Long) -> Unit,
    onCreateGoal: (title: String, category: String, dueDateIso: String, whyNote: String) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val categories = listOf("All", "Health", "Career", "Finance", "Growth", "Relationships", "Archived")
    var selectedCategory by remember { mutableStateOf("All") }
    var showCreateDialog by remember { mutableStateOf(false) }

    val archivedGoals = remember(state.allGoals) {
        state.allGoals.filter { it.isArchived }
    }
    val filteredGoals = remember(state.goals, archivedGoals, selectedCategory) {
        when (selectedCategory) {
            "All" -> state.goals
            "Archived" -> archivedGoals
            else -> state.goals.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
    }

    val activeGoals = state.goals.filter { !it.isCompleted }
    val completedGoals = state.goals.filter { it.isCompleted }
    val momentumPct = remember(state.goals, state.milestones) {
        if (state.goals.isEmpty()) 0
        else {
            val avg = state.goals.map { AnalyticsEngine.calculateGoalProgress(it, state.milestones) }.average()
            (avg * 100).roundToInt()
        }
    }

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                    Text(
                        text = "${state.currentYear} · ${CalendarEngine.currentQuarterKey(state.todayIso)} Targets",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Goals",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    YearOsThemeToggleButton(isDark = ext.isDark, onToggle = onToggleTheme)
                    Button(
                        onClick = { showCreateDialog = true },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("goals_new_goal_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                        Text(text = "New goal", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            // Category Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                categories.forEach { cat ->
                    val countLabel = when (cat) {
                        "All" -> "All (${state.goals.size})"
                        "Archived" -> "Archived (${archivedGoals.size})"
                        else -> cat
                    }
                    YearOsPillChip(
                        label = countLabel,
                        selected = selectedCategory == cat,
                        onClick = { selectedCategory = cat },
                        modifier = Modifier.testTag("goals_filter_${cat.lowercase()}"),
                    )
                }
            }

            // Momentum Strip
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = YearOsSpacing.Md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                        Text(
                            text = "${CalendarEngine.currentQuarterKey(state.todayIso)} Momentum",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "${activeGoals.size} active · ${completedGoals.size} completed",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "$momentumPct%",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // Goals List or Empty State
            if (filteredGoals.isEmpty()) {
                if (selectedCategory == "Archived") {
                    YearOsEmptyState(
                        icon = Icons.Rounded.Flag,
                        title = "No archived goals",
                        message = "Archived goals can be restored anytime.",
                    )
                } else {
                    YearOsEmptyState(
                        icon = Icons.Rounded.Flag,
                        title = if (state.goals.isEmpty()) "No goals for ${state.currentYear} yet" else "No goals in $selectedCategory",
                        message = "Add a goal with milestones and daily habits.",
                        actionLabel = "Create your first goal",
                        onAction = { showCreateDialog = true },
                    )
                }
            } else {
                Column {
                    filteredGoals.forEachIndexed { idx, goal ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                        GoalRowItem(
                            goal = goal,
                            milestones = state.milestones.filter { it.goalId == goal.id },
                            linkedHabits = state.habits.filter { it.linkedGoalId == goal.id },
                            onClick = { onOpenGoalDetails(goal.id) },
                        )
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        NewGoalDialog(
            defaultYear = state.currentYear,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, category, dueIso, why ->
                onCreateGoal(title, category, dueIso, why)
                showCreateDialog = false
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalRowItem(
    goal: GoalEntity,
    milestones: List<MilestoneEntity>,
    linkedHabits: List<HabitEntity>,
    onClick: () -> Unit,
) {
    val progress = AnalyticsEngine.calculateGoalProgress(goal, milestones)
    val pct = (progress * 100).roundToInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = YearOsSpacing.Md)
            .testTag("goal_row_${goal.id}"),
        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
    ) {
        if (goal.isCompleted) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CheckCircle,
                        contentDescription = "Completed",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = goal.completedDateIso?.let { "Completed ${CalendarEngine.formatShortMonthDay(it)}" } ?: "Completed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (milestones.isNotEmpty()) {
                Text(
                    text = "All ${milestones.size} milestones finished.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 28.dp),
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    val archivedPrefix = if (goal.isArchived) "Archived · " else ""
                    Text(
                        text = "$archivedPrefix${goal.category} · Due ${CalendarEngine.formatShortMonthDayYear(goal.dueDateIso)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Text(
                    text = "$pct%",
                    style = MonoLargeTextStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            YearOsProgressBar(progress = progress)

            val doneMilestones = milestones.count { it.isCompleted }
            val nextM = milestones.firstOrNull { !it.isCompleted }
            val milestoneSummary = when {
                milestones.isEmpty() -> "Tap to add milestones & linked actions"
                nextM != null -> "$doneMilestones of ${milestones.size} milestones · Next: ${nextM.title}"
                else -> "${milestones.size} of ${milestones.size} milestones complete"
            }
            Text(
                text = milestoneSummary,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (linkedHabits.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    linkedHabits.forEach { habit ->
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(YearOsRadius.Md))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = YearOsSpacing.Sm, vertical = YearOsSpacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Link,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = habit.title,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewGoalDialog(
    defaultYear: Int,
    onDismiss: () -> Unit,
    onCreate: (title: String, category: String, dueDateIso: String, whyNote: String) -> Unit,
) {
    val categories = listOf("Health", "Career", "Finance", "Growth", "Relationships")
    var title by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("Health") }
    var dueDate by remember { mutableStateOf("$defaultYear-12-31") }
    var whyNote by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var showDatePicker by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Create new goal", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        errorMsg = null
                    },
                    label = { Text("Goal title") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_goal_title_input"),
                )
                Text(
                    text = "Category",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    categories.forEach { cat ->
                        YearOsPillChip(
                            label = cat,
                            selected = category == cat,
                            onClick = { category = cat },
                        )
                    }
                }
                OutlinedTextField(
                    value = dueDate,
                    onValueChange = {
                        dueDate = it
                        errorMsg = null
                    },
                    label = { Text("Target date (YYYY-MM-DD)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showDatePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("new_goal_date_picker"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Pick target date",
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("new_goal_date_input"),
                )
                OutlinedTextField(
                    value = whyNote,
                    onValueChange = { whyNote = it },
                    label = { Text("Why this matters (optional)") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                onClick = {
                    val normalizedDate = CalendarEngine.normalizeDateInput(dueDate)
                    when {
                        title.isBlank() -> errorMsg = "Enter a goal title."
                        normalizedDate == null -> errorMsg = "Enter a valid calendar date (YYYY-MM-DD)."
                        else -> onCreate(title, category, normalizedDate, whyNote)
                    }
                },
                shape = RoundedCornerShape(YearOsRadius.Full),
                modifier = Modifier.testTag("new_goal_save_button"),
            ) {
                Text("Create goal")
            }
        },
    )

    if (showDatePicker) {
        YearOsDatePickerDialog(
            initialDateIso = dueDate,
            onDateSelected = { pickedIso ->
                dueDate = pickedIso
                errorMsg = null
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }
}
