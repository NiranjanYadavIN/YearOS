package com.yearos.android.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing

private data class CoachStepSpec(
    val title: String,
    val body: String,
    val tip: String,
)

private val TodayCoachSteps = listOf(
    CoachStepSpec(
        title = "Your Year Pulse",
        body = "See how much of the year remains and jump directly into your active milestones.",
        tip = "Step 1 of 4 · Tap the Year Pulse card anytime for a broader timeline.",
    ),
    CoachStepSpec(
        title = "Universal Quick Add",
        body = "Use the Quick add action on Today to log a task, habit, goal, or reflection from one calm sheet.",
        tip = "Step 2 of 4 · Keep your daily list light and focused.",
    ),
    CoachStepSpec(
        title = "Habit Rhythm & Focus",
        body = "Check off scheduled habits with one tap, or launch a Deep Focus timer linked to today's top priority.",
        tip = "Step 3 of 4 · Rest days protect your streaks automatically when enabled.",
    ),
    CoachStepSpec(
        title = "Private Journal & Backups",
        body = "Your entries stay offline on-device. Replay this guide or export a full backup anytime from Settings.",
        tip = "Step 4 of 4 · Everything is ready.",
    ),
)

@Composable
fun YearOsSpotlightCoachOverlay(
    onFinish: () -> Unit,
    onDismiss: () -> Unit,
) {
    var stepIndex by rememberSaveable { mutableIntStateOf(0) }
    val step = TodayCoachSteps[stepIndex.coerceIn(0, TodayCoachSteps.lastIndex)]
    val isLast = stepIndex >= TodayCoachSteps.lastIndex

    BackHandler {
        if (stepIndex > 0) {
            stepIndex--
        } else {
            onDismiss()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.56f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {},
            )
            .padding(YearOsSpacing.PageMargin)
            .testTag("coach_tour_overlay"),
        contentAlignment = if (stepIndex % 2 == 0) Alignment.Center else Alignment.BottomCenter,
    ) {
        YearOsCard(
            modifier = Modifier
                .widthIn(max = 520.dp)
                .padding(bottom = if (stepIndex % 2 == 0) 0.dp else 96.dp)
                .verticalScroll(rememberScrollState())
                .semantics(mergeDescendants = true) {},
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Quick tour · ${stepIndex + 1}/${TodayCoachSteps.size}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("coach_step_skip"),
                ) {
                    Text("Skip tour")
                }
            }

            Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
            Text(
                text = step.title,
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
            Text(
                text = step.body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
            Text(
                text = step.tip,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(YearOsSpacing.Md))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (stepIndex > 0) {
                    TextButton(
                        onClick = { stepIndex-- },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("coach_step_back"),
                    ) {
                        Text("Back")
                    }
                } else {
                    Spacer(modifier = Modifier.widthIn(min = 48.dp))
                }
                Button(
                    onClick = {
                        if (isLast) onFinish() else stepIndex++
                    },
                    shape = RoundedCornerShape(YearOsRadius.Full),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("coach_step_next"),
                ) {
                    Text(if (isLast) "Finish" else "Next")
                }
            }
        }
    }
}

enum class QuickAddKind(val label: String) {
    TASK("Task"),
    HABIT("Habit"),
    GOAL("Goal"),
    JOURNAL("Journal"),
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UniversalQuickAddSheet(
    biometricJournalLock: Boolean,
    journalUnlocked: Boolean,
    onDismiss: () -> Unit,
    onCreateTask: (title: String, dateIso: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onCreateHabit: (title: String, category: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onCreateGoal: (title: String, category: String, dueDateIso: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onCreateJournal: (title: String, body: String, onResult: (Boolean, String?) -> Unit) -> Unit,
    onOpenJournalScreen: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kindName by rememberSaveable { mutableStateOf(QuickAddKind.TASK.name) }
    val selectedKind = QuickAddKind.entries.firstOrNull { it.name == kindName } ?: QuickAddKind.TASK

    var primaryTitle by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf("Growth") }
    var journalBody by rememberSaveable { mutableStateOf("") }
    var dueDateIso by rememberSaveable { mutableStateOf(CalendarEngine.addMonths(CalendarEngine.todayIso(), 3)) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by rememberSaveable { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = { if (!isSaving) onDismiss() },
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = YearOsSpacing.PageMargin, vertical = YearOsSpacing.Sm)
                .testTag("quick_add_sheet"),
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
        ) {
            Text(
                text = "Quick add",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
            ) {
                QuickAddKind.entries.forEach { kind ->
                    YearOsPillChip(
                        label = kind.label,
                        selected = selectedKind == kind,
                        onClick = {
                            if (!isSaving) {
                                kindName = kind.name
                                errorMsg = null
                            }
                        },
                        modifier = Modifier.testTag("quick_add_tab_${kind.name.lowercase()}"),
                    )
                }
            }

            if (selectedKind == QuickAddKind.JOURNAL && biometricJournalLock && !journalUnlocked) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(YearOsRadius.Lg))
                        .background(MaterialTheme.colorScheme.surfaceContainerLow)
                        .padding(YearOsSpacing.Md),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "Private Journal is locked. Unlock inside Journal to keep private drafts protected.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                YearOsPrimaryButton(
                    text = "Open Journal to unlock",
                    onClick = {
                        onDismiss()
                        onOpenJournalScreen()
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_open_journal"),
                )
            } else {
                OutlinedTextField(
                    value = primaryTitle,
                    onValueChange = {
                        primaryTitle = it
                        errorMsg = null
                    },
                    singleLine = true,
                    label = {
                        Text(
                            when (selectedKind) {
                                QuickAddKind.TASK -> "Task title for today"
                                QuickAddKind.HABIT -> "Habit name"
                                QuickAddKind.GOAL -> "Goal title"
                                QuickAddKind.JOURNAL -> "Reflection title"
                            },
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("quick_add_title_input"),
                )

                when (selectedKind) {
                    QuickAddKind.TASK -> {
                        Text(
                            text = "Scheduled for today (${CalendarEngine.todayIso()}) as a daily priority.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    QuickAddKind.HABIT, QuickAddKind.GOAL -> {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        ) {
                            listOf("Health", "Growth", "Career", "Creativity", "Finance").forEach { cat ->
                                YearOsPillChip(
                                    label = cat,
                                    selected = category == cat,
                                    onClick = { category = cat },
                                )
                            }
                        }
                        if (selectedKind == QuickAddKind.GOAL) {
                            OutlinedTextField(
                                value = dueDateIso,
                                onValueChange = {
                                    dueDateIso = it
                                    errorMsg = null
                                },
                                singleLine = true,
                                label = { Text("Target date (YYYY-MM-DD)") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("quick_add_goal_due"),
                            )
                        }
                    }
                    QuickAddKind.JOURNAL -> {
                        OutlinedTextField(
                            value = journalBody,
                            onValueChange = {
                                journalBody = it
                                errorMsg = null
                            },
                            minLines = 3,
                            label = { Text("Note or reflection") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_add_journal_body"),
                        )
                    }
                }

                if (!errorMsg.isNullOrBlank()) {
                    Text(
                        text = errorMsg!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("quick_add_error"),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    TextButton(
                        onClick = { if (!isSaving) onDismiss() },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("quick_add_cancel"),
                    ) {
                        Text("Cancel")
                    }
                    YearOsPrimaryButton(
                        text = if (isSaving) "Saving..." else "Save ${selectedKind.label}",
                        enabled = !isSaving,
                        onClick = {
                            val trimmed = primaryTitle.trim()
                            if (trimmed.isBlank()) {
                                errorMsg = "Enter a ${selectedKind.label.lowercase()} title first."
                                return@YearOsPrimaryButton
                            }
                            when (selectedKind) {
                                QuickAddKind.TASK -> {
                                    isSaving = true
                                    onCreateTask(trimmed, CalendarEngine.todayIso()) { ok, msg ->
                                        isSaving = false
                                        if (ok) onDismiss() else errorMsg = msg ?: "Unable to save task."
                                    }
                                }
                                QuickAddKind.HABIT -> {
                                    isSaving = true
                                    onCreateHabit(trimmed, category) { ok, msg ->
                                        isSaving = false
                                        if (ok) onDismiss() else errorMsg = msg ?: "Unable to save habit."
                                    }
                                }
                                QuickAddKind.GOAL -> {
                                    val validDue = CalendarEngine.normalizeDateInput(dueDateIso)
                                    if (validDue == null) {
                                        errorMsg = "Enter a valid target date (YYYY-MM-DD)."
                                        return@YearOsPrimaryButton
                                    }
                                    isSaving = true
                                    onCreateGoal(trimmed, category, validDue) { ok, msg ->
                                        isSaving = false
                                        if (ok) onDismiss() else errorMsg = msg ?: "Unable to save goal."
                                    }
                                }
                                QuickAddKind.JOURNAL -> {
                                    if (journalBody.trim().isBlank()) {
                                        errorMsg = "Write a short reflection before saving."
                                        return@YearOsPrimaryButton
                                    }
                                    isSaving = true
                                    onCreateJournal(trimmed, journalBody.trim()) { ok, msg ->
                                        isSaving = false
                                        if (ok) onDismiss() else errorMsg = msg ?: "Unable to save entry."
                                    }
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("quick_add_save"),
                    )
                }
            }
            Spacer(modifier = Modifier.height(YearOsSpacing.Md))
        }
    }
}
