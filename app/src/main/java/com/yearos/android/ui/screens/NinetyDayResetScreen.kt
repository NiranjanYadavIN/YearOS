package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@Composable
fun NinetyDayResetScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onSaveReset: (quarterKey: String, winsNote: String, letGoNote: String, pillars: List<String>) -> Unit,
    onSaveResetWithResult: ((quarterKey: String, winsNote: String, letGoNote: String, pillars: List<String>, onResult: (Boolean, String?) -> Unit) -> Unit)? = null,
    onDraftChanged: (quarterKey: String, wins: String, letGo: String, p1: String, p2: String, p3: String) -> Unit = { _, _, _, _, _, _ -> },
) {
    val ext = LocalYearOsColors.current
    val quarterKey = remember(state.todayIso) { CalendarEngine.currentQuarterKey(state.todayIso) }
    val existingReset = remember(state.quarterlyResets, quarterKey) {
        state.quarterlyResets.firstOrNull { it.quarterKey == quarterKey }
    }
    val persistedDraft = state.resetDrafts[quarterKey]

    val windowStartIso = remember(state.todayIso) { CalendarEngine.addDays(state.todayIso, -89) }
    val completedMilestonesCount = remember(state.milestones, windowStartIso, state.todayIso) {
        state.milestones.count {
            it.isCompleted &&
                !it.completedDateIso.isNullOrBlank() &&
                it.completedDateIso in windowStartIso..state.todayIso
        }
    }
    val completedGoalsCount = remember(state.allGoals, windowStartIso, state.todayIso) {
        state.allGoals.count {
            it.isCompleted &&
                !it.completedDateIso.isNullOrBlank() &&
                it.completedDateIso in windowStartIso..state.todayIso
        }
    }
    val activeGoals = remember(state.goals) { state.goals.filter { !it.isCompleted }.take(3) }

    var hydratedQuarter by rememberSaveable(quarterKey) { mutableStateOf<String?>(null) }
    var hasUserEdited by rememberSaveable(quarterKey) { mutableStateOf(persistedDraft != null) }
    var winsNote by rememberSaveable(quarterKey) {
        mutableStateOf(persistedDraft?.winsNote ?: existingReset?.winsNote.orEmpty())
    }
    var letGoNote by rememberSaveable(quarterKey) {
        mutableStateOf(persistedDraft?.letGoNote ?: existingReset?.letGoNote.orEmpty())
    }
    var pillar1 by rememberSaveable(quarterKey) {
        mutableStateOf(persistedDraft?.pillars?.getOrNull(0) ?: activeGoals.getOrNull(0)?.title.orEmpty())
    }
    var pillar2 by rememberSaveable(quarterKey) {
        mutableStateOf(persistedDraft?.pillars?.getOrNull(1) ?: activeGoals.getOrNull(1)?.title.orEmpty())
    }
    var pillar3 by rememberSaveable(quarterKey) {
        mutableStateOf(persistedDraft?.pillars?.getOrNull(2) ?: activeGoals.getOrNull(2)?.title.orEmpty())
    }
    var isSaving by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(quarterKey, existingReset?.id, persistedDraft) {
        if (hydratedQuarter != quarterKey) {
            when {
                persistedDraft != null -> {
                    winsNote = persistedDraft.winsNote
                    letGoNote = persistedDraft.letGoNote
                    pillar1 = persistedDraft.pillars.getOrNull(0).orEmpty()
                    pillar2 = persistedDraft.pillars.getOrNull(1).orEmpty()
                    pillar3 = persistedDraft.pillars.getOrNull(2).orEmpty()
                    hasUserEdited = true
                }
                existingReset != null -> {
                    winsNote = existingReset.winsNote
                    letGoNote = existingReset.letGoNote
                    val savedPillars = existingReset.pillarTitlesCsv.split("|").filter { it.isNotBlank() }
                    if (savedPillars.isNotEmpty()) {
                        pillar1 = savedPillars.getOrNull(0).orEmpty()
                        pillar2 = savedPillars.getOrNull(1).orEmpty()
                        pillar3 = savedPillars.getOrNull(2).orEmpty()
                    }
                    hasUserEdited = false
                }
            }
            hydratedQuarter = quarterKey
        } else if (!hasUserEdited && persistedDraft == null && existingReset != null) {
            winsNote = existingReset.winsNote
            letGoNote = existingReset.letGoNote
            val savedPillars = existingReset.pillarTitlesCsv.split("|").filter { it.isNotBlank() }
            if (savedPillars.isNotEmpty()) {
                pillar1 = savedPillars.getOrNull(0).orEmpty()
                pillar2 = savedPillars.getOrNull(1).orEmpty()
                pillar3 = savedPillars.getOrNull(2).orEmpty()
            }
        }
    }

    val emitDraft = {
        hasUserEdited = true
        onDraftChanged(quarterKey, winsNote, letGoNote, pillar1, pillar2, pillar3)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "90-Day Reset",
            subtitle = "$quarterKey calibration",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
        )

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
            YearOsTonalBanner {
                Text(
                    text = "$quarterKey QUARTERLY CHECKPOINT",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                Text(
                    text = "Review wins, clear noise, pick 3 pillars.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Step 1: Review Wins (from real Room stats)
            YearOsCard {
                Text(
                    text = "Step 1 · Review wins",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Goals completed", style = MaterialTheme.typography.bodyMedium)
                    Text("$completedGoalsCount", style = MonoLargeTextStyle, color = MaterialTheme.colorScheme.primary)
                }
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = YearOsSpacing.Sm),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("Milestones finished", style = MaterialTheme.typography.bodyMedium)
                    Text("$completedMilestonesCount", style = MonoLargeTextStyle, color = MaterialTheme.colorScheme.primary)
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Md))
                OutlinedTextField(
                    value = winsNote,
                    onValueChange = {
                        winsNote = it
                        emitDraft()
                    },
                    label = { Text("Wins from the past 90 days") },
                    minLines = 2,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_wins_input"),
                )
            }

            // Step 2: What to let go of
            YearOsCard {
                Text(
                    text = "Step 2 · What to let go of",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = letGoNote,
                    onValueChange = {
                        letGoNote = it
                        emitDraft()
                    },
                    label = { Text("What to drop") },
                    minLines = 2,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_let_go_input"),
                )
            }

            // Step 3: Next Quarter Pillars
            YearOsCard {
                Text(
                    text = "Step 3 · $quarterKey three focus pillars",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = pillar1,
                    onValueChange = {
                        pillar1 = it
                        errorMsg = null
                        emitDraft()
                    },
                    label = { Text("Pillar 1") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_pillar_1_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = pillar2,
                    onValueChange = {
                        pillar2 = it
                        emitDraft()
                    },
                    label = { Text("Pillar 2 (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_pillar_2_input"),
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                OutlinedTextField(
                    value = pillar3,
                    onValueChange = {
                        pillar3 = it
                        emitDraft()
                    },
                    label = { Text("Pillar 3 (optional)") },
                    singleLine = true,
                    shape = RoundedCornerShape(YearOsRadius.Md),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reset_pillar_3_input"),
                )
            }

            if (errorMsg != null) {
                Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }

            YearOsPrimaryButton(
                text = if (isSaving) "Saving..." else "Lock $quarterKey plan",
                enabled = !isSaving,
                onClick = {
                    val pillars = listOf(pillar1, pillar2, pillar3).map { it.trim() }.filter { it.isNotBlank() }
                    if (pillars.isEmpty()) {
                        errorMsg = "Define at least one pillar for $quarterKey."
                    } else {
                        val withResult = onSaveResetWithResult
                        if (withResult != null) {
                            isSaving = true
                            withResult(quarterKey, winsNote.trim(), letGoNote.trim(), pillars) { ok, msg ->
                                isSaving = false
                                if (ok) {
                                    hasUserEdited = false
                                } else {
                                    errorMsg = msg ?: "Unable to lock reset plan."
                                }
                            }
                        } else {
                            onSaveReset(quarterKey, winsNote.trim(), letGoNote.trim(), pillars)
                            hasUserEdited = false
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("reset_lock_plan_button"),
            )
        }
    }
}
