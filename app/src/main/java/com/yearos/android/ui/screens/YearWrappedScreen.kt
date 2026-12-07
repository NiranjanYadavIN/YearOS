package com.yearos.android.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsEmptyState
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@Composable
fun YearWrappedScreen(
    initialYear: Int,
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
) {
    val ext = LocalYearOsColors.current
    val context = LocalContext.current
    val availableYears = remember(
        state.allGoals,
        state.focusSessions,
        state.habitLogs,
        state.journalEntries,
        state.tasks,
        state.taskLogs,
        state.milestones,
        state.dayNotes,
    ) {
        CalendarEngine.availableYears(
            goalYears = state.allGoals.map { it.targetYear },
            focusDates = state.focusSessions.map { it.dateIso },
            habitDates = state.habitLogs.map { it.dateIso },
            journalDates = state.journalEntries.map { it.dateIso },
            taskDates = state.tasks.map { it.dateIso } + state.taskLogs.map { it.dateIso },
            milestoneDates = state.milestones.mapNotNull { it.completedDateIso ?: it.dueDateIso.takeIf { d -> d.isNotBlank() } },
            dayNoteDates = state.dayNotes.map { it.dateIso },
        )
    }
    var selectedYear by rememberSaveable { mutableIntStateOf(initialYear) }

    val wrapped = remember(
        selectedYear,
        state.allGoals,
        state.milestones,
        state.habitLogs,
        state.focusSessions,
        state.journalEntries,
    ) {
        AnalyticsEngine.calculateYearWrapped(
            year = selectedYear,
            goals = state.allGoals,
            milestones = state.milestones,
            habitLogs = state.habitLogs,
            focusSessions = state.focusSessions,
            journalEntries = state.journalEntries,
        )
    }

    val focusHours = wrapped.totalFocusMinutes / 60
    val focusRemainderMins = wrapped.totalFocusMinutes % 60
    val focusLabel = if (focusHours > 0) "${focusHours}h ${focusRemainderMins}m" else "${focusRemainderMins}m"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "$selectedYear Wrapped",
            subtitle = "Calculated from local history",
            onBack = onBack,
            isDark = ext.isDark,
            onToggleTheme = onToggleTheme,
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
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                availableYears.forEach { y ->
                    YearOsPillChip(
                        label = "$y",
                        selected = y == selectedYear,
                        onClick = { selectedYear = y },
                        modifier = Modifier.testTag("wrapped_year_$y"),
                    )
                }
            }

            // Editorial Poster Hero Card
            Surface(
                shape = RoundedCornerShape(YearOsRadius.Xxl),
                color = MaterialTheme.colorScheme.primaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(YearOsSpacing.Lg),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    Text(
                        text = "YOUR $selectedYear IN REVIEW",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "${wrapped.activeDays}",
                        style = MaterialTheme.typography.displayLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = if (wrapped.activeDays == 1) "Active day recorded" else "Active days recorded",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (wrapped.topMood != null) {
                        Text(
                            text = "Most frequent mood: ${wrapped.topMood}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // 2-Column Stat Grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                YearOsCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Deep Focus",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    Text(
                        text = focusLabel,
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                YearOsCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Habits Done",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    Text(
                        text = "${wrapped.totalHabitsCompleted}",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                YearOsCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Goals Completed",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    Text(
                        text = "${wrapped.completedGoalsCount}",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                YearOsCard(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Journal Entries",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    Text(
                        text = "${wrapped.journalEntriesCount}",
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }

            // Defining Milestones
            if (wrapped.definingMilestones.isEmpty()) {
                YearOsEmptyState(
                    icon = Icons.Rounded.AutoAwesome,
                    title = "No completed milestones in $selectedYear yet",
                    message = "Completed milestones and habits appear here.",
                )
            } else {
                YearOsCard {
                    Text(
                        text = "Defining Milestones",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    wrapped.definingMilestones.forEachIndexed { idx, milestone ->
                        if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = YearOsSpacing.Sm),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = milestone.title,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = milestone.completedDateIso?.let { CalendarEngine.formatShortMonthDay(it) } ?: "",
                                style = MonoLargeTextStyle,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            YearOsPrimaryButton(
                text = "Share $selectedYear summary",
                icon = Icons.Rounded.Share,
                onClick = {
                    val shareText = buildString {
                        appendLine("YearOS — My $selectedYear Wrapped")
                        appendLine("• Active days: ${wrapped.activeDays}")
                        appendLine("• Deep focus: $focusLabel")
                        appendLine("• Habits completed: ${wrapped.totalHabitsCompleted}")
                        appendLine("• Goals completed: ${wrapped.completedGoalsCount}")
                        appendLine("• Milestones finished: ${wrapped.completedMilestonesCount}")
                    }
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "My $selectedYear YearOS Summary")
                        putExtra(Intent.EXTRA_TEXT, shareText)
                    }
                    context.startActivity(Intent.createChooser(intent, "Share $selectedYear Summary"))
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wrapped_share_button"),
            )
            Text(
                text = "Shares summary counts only (never raw journal or time capsule text) via your chosen external app.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
