package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.domain.GoalPaceStatus
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsDatePickerDialog
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsProgressBar
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import kotlin.math.roundToInt

private enum class GoalSortOption(val label: String) {
    DUE_DATE("Due date"),
    PROGRESS("Progress"),
    TITLE("Title"),
}

@Composable
fun GoalsScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onOpenGoalDetails: (Long) -> Unit,
    onCreateGoal: (title: String, category: String, dueDateIso: String, whyNote: String) -> Unit,
    onCreateGoalWithResult: (
        (title: String, category: String, dueDateIso: String, whyNote: String, onResult: (Boolean, String?) -> Unit) -> Unit
    )? = null,
) {
    val ext = LocalYearOsColors.current
    val categories = listOf("All", "Health", "Career", "Finance", "Growth", "Relationships", "Archived")
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var quarterOnly by rememberSaveable { mutableStateOf(false) }
    var overdueOnly by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var sortOptionName by rememberSaveable { mutableStateOf(GoalSortOption.DUE_DATE.name) }
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }
    val listState = rememberLazyListState()

    val sortOption = GoalSortOption.entries.firstOrNull { it.name == sortOptionName } ?: GoalSortOption.DUE_DATE
    val currentQuarterKey = remember(state.todayIso) { CalendarEngine.currentQuarterKey(state.todayIso) }

    // Pre-group relationships to eliminate O(N*M) scanning in scrolling list items (UX-37)
    val milestonesByGoal = remember(state.milestones) {
        state.milestones.groupBy { it.goalId }
    }
    val habitsByGoal = remember(state.allHabits) {
        state.allHabits.filter { it.linkedGoalId != null }.groupBy { it.linkedGoalId!! }
    }

    val archivedGoals = remember(state.allGoals) {
        state.allGoals.filter { it.isArchived }
    }
    val quarterGoals = remember(state.goals, currentQuarterKey) {
        state.goals.filter { CalendarEngine.currentQuarterKey(it.dueDateIso) == currentQuarterKey }
    }
    val overdueGoalsCount = remember(state.goals, milestonesByGoal, state.todayIso) {
        state.goals.count { goal ->
            !goal.isCompleted &&
                AnalyticsEngine.classifyGoalPace(
                    goal = goal,
                    milestones = milestonesByGoal[goal.id].orEmpty(),
                    todayIso = state.todayIso,
                ) == GoalPaceStatus.OVERDUE
        }
    }

    val filteredGoals = remember(
        state.goals,
        archivedGoals,
        selectedCategory,
        quarterOnly,
        overdueOnly,
        searchQuery,
        sortOption,
        currentQuarterKey,
        milestonesByGoal,
        state.todayIso,
    ) {
        val base = when (selectedCategory) {
            "All" -> state.goals
            "Archived" -> archivedGoals
            else -> state.goals.filter { it.category.equals(selectedCategory, ignoreCase = true) }
        }
        val qFiltered = if (quarterOnly && selectedCategory != "Archived") {
            base.filter { CalendarEngine.currentQuarterKey(it.dueDateIso) == currentQuarterKey }
        } else {
            base
        }
        val oFiltered = if (overdueOnly && selectedCategory != "Archived") {
            qFiltered.filter { goal ->
                !goal.isCompleted &&
                    AnalyticsEngine.classifyGoalPace(
                        goal = goal,
                        milestones = milestonesByGoal[goal.id].orEmpty(),
                        todayIso = state.todayIso,
                    ) == GoalPaceStatus.OVERDUE
            }
        } else {
            qFiltered
        }
        val query = searchQuery.trim()
        val searched = if (query.isBlank()) {
            oFiltered
        } else {
            oFiltered.filter { goal ->
                goal.title.contains(query, ignoreCase = true) ||
                    goal.category.contains(query, ignoreCase = true) ||
                    goal.whyNote.contains(query, ignoreCase = true)
            }
        }
        when (sortOption) {
            GoalSortOption.DUE_DATE -> searched.sortedWith(
                compareBy<GoalEntity> { it.isCompleted }.thenBy { it.dueDateIso },
            )
            GoalSortOption.PROGRESS -> searched.sortedWith(
                compareByDescending<GoalEntity> {
                    AnalyticsEngine.calculateGoalProgress(it, milestonesByGoal[it.id].orEmpty())
                }.thenBy { it.dueDateIso },
            )
            GoalSortOption.TITLE -> searched.sortedWith(
                compareBy<GoalEntity> { it.isCompleted }.thenBy { it.title.lowercase() },
            )
        }
    }

    // Strict quarter momentum uses only goals belonging to currentQuarterKey (UX-30)
    val quarterActiveCount = quarterGoals.count { !it.isCompleted }
    val quarterCompletedCount = quarterGoals.count { it.isCompleted }
    val quarterMomentumPct = remember(quarterGoals, milestonesByGoal) {
        if (quarterGoals.isEmpty()) 0
        else {
            val avg = quarterGoals.map { goal ->
                AnalyticsEngine.calculateGoalProgress(goal, milestonesByGoal[goal.id].orEmpty())
            }.average()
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
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = YearOsSpacing.PageMargin),
        ) {
            Spacer(modifier = Modifier.height(YearOsSpacing.Lg))
            // Pinned Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                    Text(
                        text = "${state.currentYear} · $currentQuarterKey Targets",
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
                            .heightIn(min = 48.dp)
                            .testTag("goals_new_goal_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                        Text(text = "New goal", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }

            Spacer(modifier = Modifier.height(YearOsSpacing.Md))

            // Pinned Category Filter Chips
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
                        onClick = {
                            selectedCategory = cat
                            if (cat == "Archived") {
                                quarterOnly = false
                                overdueOnly = false
                            }
                        },
                        modifier = Modifier.testTag("goals_filter_${cat.lowercase()}"),
                    )
                }
            }

            Spacer(modifier = Modifier.height(YearOsSpacing.Sm))

            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("goals_list"),
                contentPadding = PaddingValues(top = YearOsSpacing.Sm, bottom = YearOsSpacing.NavClearance),
                verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
            ) {
                // Quarterly Momentum Strip (honest quarter-scoped metric, UX-30)
                item(key = "momentum_strip") {
                    Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = YearOsSpacing.Sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                            ) {
                                Text(
                                    text = "$currentQuarterKey Momentum",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.testTag("goals_momentum_heading"),
                                )
                                Text(
                                    text = if (quarterGoals.isEmpty()) {
                                        "No goals due in $currentQuarterKey · ${state.goals.size} active total"
                                    } else {
                                        "$quarterActiveCount active · $quarterCompletedCount completed in $currentQuarterKey"
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.testTag("goals_momentum_subtitle"),
                                )
                                Text(
                                    text = "Progress = completed milestones / total milestones (or 100% if done).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                text = "$quarterMomentumPct%",
                                style = MaterialTheme.typography.displayMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.testTag("goals_momentum_pct"),
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }

                // Distinct Overdue Callout (NEW-04)
                if (overdueGoalsCount > 0 && selectedCategory != "Archived") {
                    item(key = "overdue_banner") {
                        YearOsTonalBanner(
                            modifier = Modifier
                                .clickable { overdueOnly = !overdueOnly }
                                .testTag("goals_overdue_banner"),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp),
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "$overdueGoalsCount overdue goal${if (overdueGoalsCount == 1) "" else "s"}",
                                        style = MaterialTheme.typography.titleSmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                    Text(
                                        text = if (overdueOnly) {
                                            "Showing overdue goals only. Tap to view all."
                                        } else {
                                            "Tap to filter overdue targets that passed their due date."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    )
                                }
                            }
                        }
                    }
                }

                // Search, Quarter Scope & Sort Bar (NEW-04 / UX-37)
                if (state.allGoals.isNotEmpty()) {
                    item(key = "search_and_sort") {
                        Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                label = { Text("Search goals") },
                                leadingIcon = {
                                    Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                                },
                                trailingIcon = {
                                    if (searchQuery.isNotEmpty()) {
                                        IconButton(
                                            onClick = { searchQuery = "" },
                                            modifier = Modifier
                                                .size(48.dp)
                                                .testTag("goals_search_clear"),
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Clear search",
                                            )
                                        }
                                    }
                                },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("goals_search_input"),
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                if (selectedCategory != "Archived") {
                                    YearOsPillChip(
                                        label = "$currentQuarterKey only",
                                        selected = quarterOnly,
                                        onClick = { quarterOnly = !quarterOnly },
                                        modifier = Modifier.testTag("goals_quarter_only_chip"),
                                    )
                                }
                                GoalSortOption.entries.forEach { option ->
                                    YearOsPillChip(
                                        label = "Sort: ${option.label}",
                                        selected = sortOption == option,
                                        onClick = { sortOptionName = option.name },
                                        modifier = Modifier.testTag("goals_sort_${option.name.lowercase()}"),
                                    )
                                }
                            }
                        }
                    }
                }

                // Goals List or Empty / No-Results State
                if (filteredGoals.isEmpty()) {
                    item(key = "empty_state") {
                        val hasFiltersApplied = searchQuery.isNotBlank() || quarterOnly || overdueOnly
                        when {
                            hasFiltersApplied -> YearOsEmptyState(
                                icon = Icons.Rounded.Search,
                                title = "No matching goals",
                                message = "Try clearing your search or quarter filters.",
                                actionLabel = "Reset filters",
                                onAction = {
                                    searchQuery = ""
                                    quarterOnly = false
                                    overdueOnly = false
                                    selectedCategory = "All"
                                },
                            )
                            selectedCategory == "Archived" -> YearOsEmptyState(
                                icon = Icons.Rounded.Flag,
                                title = "No archived goals",
                                message = "Archived goals can be restored anytime.",
                            )
                            else -> YearOsEmptyState(
                                icon = Icons.Rounded.Flag,
                                title = if (state.goals.isEmpty()) "No goals for ${state.currentYear} yet" else "No goals in $selectedCategory",
                                message = "Add a goal with milestones and daily habits.",
                                actionLabel = "Create your first goal",
                                onAction = { showCreateDialog = true },
                            )
                        }
                    }
                } else {
                    itemsIndexed(
                        items = filteredGoals,
                        key = { _, goal -> "goal_${goal.id}" },
                    ) { idx, goal ->
                        Column {
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            }
                            GoalRowItem(
                                goal = goal,
                                todayIso = state.todayIso,
                                milestones = milestonesByGoal[goal.id].orEmpty(),
                                linkedHabits = habitsByGoal[goal.id].orEmpty(),
                                onClick = { onOpenGoalDetails(goal.id) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        NewGoalDialog(
            defaultYear = state.currentYear,
            todayIso = state.todayIso,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, category, dueIso, why, onResult ->
                val withResult = onCreateGoalWithResult
                if (withResult != null) {
                    withResult(title, category, dueIso, why, onResult)
                } else {
                    onCreateGoal(title, category, dueIso, why)
                    onResult(true, null)
                }
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalRowItem(
    goal: GoalEntity,
    todayIso: String,
    milestones: List<MilestoneEntity>,
    linkedHabits: List<HabitEntity>,
    onClick: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val progress = AnalyticsEngine.calculateGoalProgress(goal, milestones)
    val pace = AnalyticsEngine.classifyGoalPace(goal, milestones, todayIso)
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
                        color = if (pace == GoalPaceStatus.OVERDUE) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                    )
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "$pct%",
                        style = MonoLargeTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!goal.isArchived && !goal.isCompleted) {
                        val (paceText, paceBg, paceFg) = when (pace) {
                            GoalPaceStatus.OVERDUE -> Triple(
                                "Overdue",
                                MaterialTheme.colorScheme.errorContainer,
                                MaterialTheme.colorScheme.onErrorContainer,
                            )
                            GoalPaceStatus.AT_RISK -> Triple(
                                "Needs focus",
                                MaterialTheme.colorScheme.surfaceContainer,
                                ext.warning,
                            )
                            else -> Triple(
                                "On pace",
                                MaterialTheme.colorScheme.surfaceContainerLow,
                                MaterialTheme.colorScheme.primary,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(YearOsRadius.Full),
                            color = paceBg,
                        ) {
                            Text(
                                text = paceText,
                                style = MaterialTheme.typography.labelSmall,
                                color = paceFg,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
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
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = if (habit.isActive) habit.title else "${habit.title} (Paused)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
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
    todayIso: String,
    onDismiss: () -> Unit,
    onCreate: (title: String, category: String, dueDateIso: String, whyNote: String, onResult: (Boolean, String?) -> Unit) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val categories = listOf("Health", "Career", "Finance", "Growth", "Relationships")
    val defaultDue = "$defaultYear-12-31"
    var title by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Health") }
    var dueDate by rememberSaveable { mutableStateOf(defaultDue) }
    var whyNote by rememberSaveable { mutableStateOf("") }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }
    var isSaving by remember { mutableStateOf(false) }
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var showDiscardConfirm by rememberSaveable { mutableStateOf(false) }

    val isDirty = title.isNotBlank() ||
        whyNote.isNotBlank() ||
        category != "Health" ||
        dueDate != defaultDue

    val attemptDismiss = {
        if (!isSaving) {
            if (isDirty) {
                showDiscardConfirm = true
            } else {
                onDismiss()
            }
        }
    }

    val normalizedPreview = CalendarEngine.normalizeDateInput(dueDate)
    val isPastDateWarning = normalizedPreview != null && normalizedPreview < todayIso

    AlertDialog(
        onDismissRequest = attemptDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Create new goal", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(
                modifier = Modifier
                    .imePadding()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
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
                if (isPastDateWarning) {
                    Text(
                        text = "Target date is in the past — this goal will be marked overdue.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.warning,
                        modifier = Modifier.testTag("new_goal_past_date_warning"),
                    )
                }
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
            TextButton(
                onClick = attemptDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("new_goal_cancel_button"),
            ) { Text("Cancel") }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val normalizedDate = CalendarEngine.normalizeDateInput(dueDate)
                    when {
                        title.isBlank() -> errorMsg = "Enter a goal title."
                        normalizedDate == null -> errorMsg = "Enter a valid calendar date (YYYY-MM-DD)."
                        else -> {
                            isSaving = true
                            onCreate(title.trim(), category, normalizedDate, whyNote.trim()) { ok, msg ->
                                isSaving = false
                                if (ok) {
                                    onDismiss()
                                } else {
                                    errorMsg = msg ?: "Unable to create goal."
                                }
                            }
                        }
                    }
                },
                shape = RoundedCornerShape(YearOsRadius.Full),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("new_goal_save_button"),
            ) {
                Text(if (isSaving) "Saving..." else "Create goal")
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

    if (showDiscardConfirm) {
        YearOsConfirmationDialog(
            title = "Discard goal draft?",
            message = "You have unsaved details in this new goal. Discard them?",
            confirmLabel = "Discard",
            isDestructive = true,
            onConfirm = {
                showDiscardConfirm = false
                onDismiss()
            },
            onDismiss = { showDiscardConfirm = false },
        )
    }
}
