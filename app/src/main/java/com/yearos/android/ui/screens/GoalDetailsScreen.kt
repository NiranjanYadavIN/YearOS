package com.yearos.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.unit.dp
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsConfirmationDialog
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsDatePickerDialog
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsProgressBar
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GoalDetailsScreen(
    goalId: Long,
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveGoal: (id: Long, title: String, category: String, dueDateIso: String, whyNote: String) -> Unit,
    onSaveGoalWithResult: (
        (id: Long, title: String, category: String, dueDateIso: String, whyNote: String, onResult: (Boolean, String?) -> Unit) -> Unit
    )? = null,
    onToggleGoalComplete: (GoalEntity) -> Unit,
    onArchiveGoal: (GoalEntity) -> Unit,
    onUnarchiveGoal: (GoalEntity) -> Unit = {},
    onDeleteGoal: (GoalEntity) -> Unit = {},
    onAddMilestone: (goalId: Long, title: String, dueDateIso: String) -> Unit,
    onToggleMilestone: (MilestoneEntity) -> Unit,
    onDeleteMilestone: (MilestoneEntity) -> Unit,
    onOpenHabitEditor: (Long?) -> Unit,
    onOpenHabitEditorForGoal: ((Long?, Long?) -> Unit)? = null,
) {
    val ext = LocalYearOsColors.current
    val haptics = rememberYearOsHaptics()
    val goal = remember(state.allGoals, goalId) { state.allGoals.firstOrNull { it.id == goalId } }
    val milestones = remember(state.milestones, goalId) {
        state.milestones.filter { it.goalId == goalId }.sortedBy { it.sortOrder }
    }
    val linkedHabits = remember(state.allHabits, goalId) {
        state.allHabits.filter { it.linkedGoalId == goalId }
    }

    var hydratedGoalId by rememberSaveable(goalId) { mutableStateOf<Long?>(null) }
    var whyDraft by rememberSaveable(goalId) { mutableStateOf(goal?.whyNote.orEmpty()) }
    var titleDraft by rememberSaveable(goalId) { mutableStateOf(goal?.title.orEmpty()) }
    var categoryDraft by rememberSaveable(goalId) { mutableStateOf(goal?.category ?: "Growth") }
    var dueDraft by rememberSaveable(goalId) { mutableStateOf(goal?.dueDateIso ?: "${state.currentYear}-12-31") }
    var isTitleDirty by rememberSaveable(goalId) { mutableStateOf(false) }
    var isCategoryDirty by rememberSaveable(goalId) { mutableStateOf(false) }
    var isDueDirty by rememberSaveable(goalId) { mutableStateOf(false) }
    var isWhyDirty by rememberSaveable(goalId) { mutableStateOf(false) }

    var showAddMilestoneDialog by rememberSaveable { mutableStateOf(false) }
    var showGoalDatePicker by remember { mutableStateOf(false) }
    var showArchiveConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var isSavingGoal by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(goal?.id, goal?.whyNote, goal?.title, goal?.category, goal?.dueDateIso) {
        if (goal != null) {
            if (hydratedGoalId != goal.id) {
                titleDraft = goal.title
                categoryDraft = goal.category
                dueDraft = goal.dueDateIso
                whyDraft = goal.whyNote
                isTitleDirty = false
                isCategoryDirty = false
                isDueDirty = false
                isWhyDirty = false
                hydratedGoalId = goal.id
            } else {
                if (!isTitleDirty) titleDraft = goal.title
                if (!isCategoryDirty) categoryDraft = goal.category
                if (!isDueDirty) dueDraft = goal.dueDateIso
                if (!isWhyDirty) whyDraft = goal.whyNote
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Goal Details",
            subtitle = if (goal?.isArchived == true) "${goal.category} · Archived" else goal?.category,
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
            trailingAction = if (goal != null) {
                {
                    if (goal.isArchived) {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                onUnarchiveGoal(goal)
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("goal_unarchive_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Unarchive,
                                contentDescription = "Restore archived goal",
                                tint = MaterialTheme.colorScheme.primary,
                            )
                        }
                    } else {
                        IconButton(
                            onClick = {
                                haptics.tick()
                                showArchiveConfirm = true
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("goal_archive_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Archive,
                                contentDescription = "Archive goal",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            haptics.tick()
                            showDeleteConfirm = true
                        },
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("goal_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete goal",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            } else null,
        )

        if (goal == null) {
            Box(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxSize()
                    .padding(YearOsSpacing.PageMargin),
                contentAlignment = Alignment.Center,
            ) {
                YearOsEmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = "Goal not found",
                    message = "This goal may have been archived or removed.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            return@Column
        }

        val progress = AnalyticsEngine.calculateGoalProgress(goal, milestones)
        val pct = (progress * 100).roundToInt()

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
            // Hero Goal Summary
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$categoryDraft · Due ${CalendarEngine.formatShortMonthDayYear(dueDraft)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "$pct%",
                        style = MonoLargeTextStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = titleDraft,
                    onValueChange = {
                        titleDraft = it
                        isTitleDirty = true
                        validationError = null
                    },
                    label = { Text("Goal title") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_detail_title_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                val goalCategories = listOf("Health", "Career", "Finance", "Growth", "Relationships")
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    goalCategories.forEach { cat ->
                        YearOsPillChip(
                            label = cat,
                            selected = categoryDraft.equals(cat, ignoreCase = true),
                            onClick = {
                                categoryDraft = cat
                                isCategoryDirty = true
                            },
                            modifier = Modifier.testTag("goal_detail_category_${cat.lowercase()}"),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = dueDraft,
                    onValueChange = {
                        dueDraft = it
                        isDueDirty = true
                        validationError = null
                    },
                    label = { Text("Target date (YYYY-MM-DD)") },
                    trailingIcon = {
                        IconButton(
                            onClick = { showGoalDatePicker = true },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("goal_detail_due_picker"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = "Pick target date",
                            )
                        }
                    },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_detail_due_input"),
                )
                val normalizedDuePreview = CalendarEngine.normalizeDateInput(dueDraft)
                if (normalizedDuePreview != null && normalizedDuePreview < state.todayIso && !goal.isCompleted) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Text(
                        text = "Target date is in the past — this goal is overdue.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.warning,
                        modifier = Modifier.testTag("goal_detail_overdue_warning"),
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                YearOsProgressBar(progress = progress)
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "${milestones.count { it.isCompleted }} of ${milestones.size} milestones",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(
                        onClick = {
                            if (!goal.isCompleted) haptics.celebrate() else haptics.toggle(false)
                            onToggleGoalComplete(goal)
                        },
                        modifier = Modifier.testTag("goal_toggle_complete_button"),
                    ) {
                        Text(if (goal.isCompleted) "Reopen goal" else "Mark completed")
                    }
                }
            }

            // Milestones Section
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Milestones",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedButton(
                        onClick = { showAddMilestoneDialog = true },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        modifier = Modifier.testTag("goal_add_milestone_button"),
                    ) {
                        Icon(imageVector = Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(YearOsSpacing.Xs))
                        Text("Add milestone")
                    }
                }

                if (milestones.isEmpty()) {
                    YearOsCard {
                        Text(
                            text = "Add milestones to track progress.",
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
                            milestones.forEachIndexed { idx, milestone ->
                                if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (milestone.isCompleted) haptics.toggle(false) else haptics.confirm()
                                            onToggleMilestone(milestone)
                                        }
                                        .padding(vertical = YearOsSpacing.Sm)
                                        .testTag("milestone_row_${milestone.id}"),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                                ) {
                                    Checkbox(
                                        checked = milestone.isCompleted,
                                        onCheckedChange = { checked ->
                                            if (checked) haptics.confirm() else haptics.toggle(false)
                                            onToggleMilestone(milestone)
                                        },
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = milestone.title,
                                            style = MaterialTheme.typography.bodyLarge.copy(
                                                textDecoration = if (milestone.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                            ),
                                            color = if (milestone.isCompleted) {
                                                MaterialTheme.colorScheme.onSurfaceVariant
                                            } else {
                                                MaterialTheme.colorScheme.onSurface
                                            },
                                        )
                                        if (milestone.dueDateIso.isNotBlank()) {
                                            Text(
                                                text = "Target ${CalendarEngine.formatShortMonthDay(milestone.dueDateIso)}",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = {
                                            haptics.reject()
                                            onDeleteMilestone(milestone)
                                        },
                                        modifier = Modifier
                                            .size(48.dp)
                                            .testTag("milestone_delete_${milestone.id}"),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete milestone ${milestone.title}",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Linked Daily Habits (Goal-to-Action)
            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Linked Daily Habits",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    TextButton(
                        onClick = {
                            val openForGoal = onOpenHabitEditorForGoal
                            if (openForGoal != null) {
                                openForGoal(null, goal.id)
                            } else {
                                onOpenHabitEditor(null)
                            }
                        },
                        modifier = Modifier.testTag("goal_add_linked_habit_button"),
                    ) {
                        Text("+ New habit")
                    }
                }
                if (linkedHabits.isEmpty()) {
                    YearOsCard {
                        Text(
                            text = "No linked habits yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                        verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        linkedHabits.forEach { habit ->
                            Surface(
                                onClick = {
                                    val openForGoal = onOpenHabitEditorForGoal
                                    if (openForGoal != null) {
                                        openForGoal(habit.id, goal.id)
                                    } else {
                                        onOpenHabitEditor(habit.id)
                                    }
                                },
                                shape = RoundedCornerShape(YearOsRadius.Full),
                                color = MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.testTag("goal_linked_habit_${habit.id}"),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = YearOsSpacing.Md, vertical = YearOsSpacing.Sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Link,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    val pausedLabel = if (!habit.isActive) " (Paused)" else ""
                                    Text(
                                        text = "${habit.title} · ${habit.timeOfDay}$pausedLabel",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Why This Matters
            YearOsCard {
                Text(
                    text = "Why this matters",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = whyDraft,
                    onValueChange = {
                        whyDraft = it
                        isWhyDirty = true
                    },
                    placeholder = { Text("Remind your future self why this goal deserves focus...") },
                    minLines = 3,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("goal_why_input"),
                )
            }

            if (validationError != null) {
                Text(
                    text = validationError!!,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            YearOsPrimaryButton(
                text = if (isSavingGoal) "Saving..." else "Save changes",
                enabled = !isSavingGoal,
                onClick = {
                    val normalizedDue = CalendarEngine.normalizeDateInput(dueDraft)
                    when {
                        titleDraft.isBlank() -> validationError = "Goal title cannot be empty."
                        normalizedDue == null -> validationError = "Enter a valid target date (YYYY-MM-DD)."
                        else -> {
                            dueDraft = normalizedDue
                            val withResult = onSaveGoalWithResult
                            if (withResult != null) {
                                isSavingGoal = true
                                withResult(
                                    goal.id,
                                    titleDraft.trim(),
                                    categoryDraft,
                                    normalizedDue,
                                    whyDraft.trim(),
                                ) { ok, msg ->
                                    isSavingGoal = false
                                    if (ok) {
                                        isTitleDirty = false
                                        isCategoryDirty = false
                                        isDueDirty = false
                                        isWhyDirty = false
                                    } else {
                                        validationError = msg ?: "Unable to save goal."
                                    }
                                }
                            } else {
                                isTitleDirty = false
                                isCategoryDirty = false
                                isDueDirty = false
                                isWhyDirty = false
                                onSaveGoal(goal.id, titleDraft.trim(), categoryDraft, normalizedDue, whyDraft.trim())
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("goal_save_changes_button"),
            )
        }
    }

    if (showGoalDatePicker && goal != null) {
        YearOsDatePickerDialog(
            initialDateIso = dueDraft,
            onDateSelected = { pickedIso ->
                dueDraft = pickedIso
                isDueDirty = true
                validationError = null
                showGoalDatePicker = false
            },
            onDismiss = { showGoalDatePicker = false },
        )
    }

    if (showAddMilestoneDialog && goal != null) {
        var mTitle by rememberSaveable { mutableStateOf("") }
        var mDate by rememberSaveable { mutableStateOf(goal.dueDateIso) }
        var mErr by remember { mutableStateOf<String?>(null) }
        var showMilestoneDatePicker by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddMilestoneDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text("Add milestone", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                    OutlinedTextField(
                        value = mTitle,
                        onValueChange = {
                            mTitle = it
                            mErr = null
                        },
                        label = { Text("Milestone title") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("milestone_title_input"),
                    )
                    OutlinedTextField(
                        value = mDate,
                        onValueChange = {
                            mDate = it
                            mErr = null
                        },
                        label = { Text("Target date (YYYY-MM-DD)") },
                        trailingIcon = {
                            IconButton(
                                onClick = { showMilestoneDatePicker = true },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("milestone_date_picker"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = "Pick milestone target date",
                                )
                            }
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    if (mErr != null) {
                        Text(mErr!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddMilestoneDialog = false }) { Text("Cancel") }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val normalizedMilestoneDate =
                            if (mDate.isBlank()) "" else CalendarEngine.normalizeDateInput(mDate)
                        when {
                            mTitle.isBlank() -> mErr = "Enter a milestone title."
                            normalizedMilestoneDate == null ->
                                mErr = "Use YYYY-MM-DD format."
                            else -> {
                                onAddMilestone(goal.id, mTitle, normalizedMilestoneDate)
                                showAddMilestoneDialog = false
                            }
                        }
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    modifier = Modifier.testTag("milestone_confirm_add_button"),
                ) {
                    Text("Add")
                }
            },
        )

        if (showMilestoneDatePicker) {
            YearOsDatePickerDialog(
                initialDateIso = mDate.ifBlank { goal.dueDateIso },
                onDateSelected = { pickedIso ->
                    mDate = pickedIso
                    mErr = null
                    showMilestoneDatePicker = false
                },
                onDismiss = { showMilestoneDatePicker = false },
            )
        }
    }

    if (showArchiveConfirm && goal != null) {
        YearOsConfirmationDialog(
            title = "Archive goal?",
            message = "This hides \"${goal.title}\" from your active goals while keeping historical milestones intact.",
            confirmLabel = "Archive",
            isDestructive = true,
            onConfirm = {
                showArchiveConfirm = false
                onArchiveGoal(goal)
            },
            onDismiss = { showArchiveConfirm = false },
        )
    }

    if (showDeleteConfirm && goal != null) {
        YearOsConfirmationDialog(
            title = "Delete goal?",
            message = "Permanently delete \"${goal.title}\" and its milestones? Linked habits and tasks will stay active.",
            confirmLabel = "Delete",
            isDestructive = true,
            onConfirm = {
                showDeleteConfirm = false
                onDeleteGoal(goal)
            },
            onDismiss = { showDeleteConfirm = false },
        )
    }
}
