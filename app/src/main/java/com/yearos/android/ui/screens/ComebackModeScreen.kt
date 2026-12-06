package com.yearos.android.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsContextualHeader
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@Composable
fun ComebackModeScreen(
    state: YearOsMainState,
    onBack: () -> Unit,
    onToggleTheme: () -> Unit,
    onStartGentleRestart: (selectedMicroSteps: List<String>, enableSoftRamp: Boolean) -> Unit,
) {
    val ext = LocalYearOsColors.current
    val daysAway = remember(
        state.todayIso,
        state.habitLogs,
        state.focusSessions,
        state.journalEntries,
        state.tasks,
        state.taskLogs,
    ) {
        AnalyticsEngine.daysSinceLastActivity(
            todayIso = state.todayIso,
            habitLogs = state.habitLogs,
            focusSessions = state.focusSessions,
            journalEntries = state.journalEntries,
            tasks = state.tasks,
            taskLogs = state.taskLogs,
        )
    }

    val defaultSteps = remember(state.habits) {
        val base = mutableListOf(
            "Drink a glass of water & take 3 calm breaths",
            "Write 1 priority that matters today",
            "Do a 2-minute stretch or step outside",
        )
        state.habits.firstOrNull()?.let { habit ->
            base.add("Just 2 minutes of ${habit.title}")
        }
        base.distinct()
    }

    var selectedSteps by remember(defaultSteps) { mutableStateOf(defaultSteps.take(2).toSet()) }
    var softRampEnabled by remember { mutableStateOf(true) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val softRampActiveUntil = state.preferences.comebackSoftRampUntilIso
    val isSoftRampActive = softRampActiveUntil.isNotBlank() && softRampActiveUntil >= state.todayIso

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        YearOsContextualHeader(
            title = "Comeback Mode",
            subtitle = "Zero-guilt restart",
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
            YearOsTonalBanner {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SelfImprovement,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = when {
                            daysAway >= 3 -> "Welcome back after $daysAway quiet days"
                            isSoftRampActive -> "3-day soft ramp active through ${CalendarEngine.formatShortMonthDay(softRampActiveUntil)}"
                            else -> "Return gently anytime"
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                Text(
                    text = "Pick tiny 2-minute steps to restart today.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm)) {
                Text(
                    text = "Choose 2-minute restart steps",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = RoundedCornerShape(YearOsRadius.Xl),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(horizontal = YearOsSpacing.Md)) {
                        defaultSteps.forEachIndexed { idx, step ->
                            if (idx > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            val checked = step in selectedSteps
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        errorMsg = null
                                        selectedSteps = if (checked) selectedSteps - step else selectedSteps + step
                                    }
                                    .padding(vertical = YearOsSpacing.Sm)
                                    .testTag("comeback_step_$idx"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                            ) {
                                Checkbox(
                                    checked = checked,
                                    onCheckedChange = {
                                        errorMsg = null
                                        selectedSteps = if (checked) selectedSteps - step else selectedSteps + step
                                    },
                                )
                                Text(
                                    text = step,
                                    style = MaterialTheme.typography.bodyLarge,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                            }
                        }
                    }
                }
            }

            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "3-day soft ramp",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Lighten daily targets for 3 days.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = softRampEnabled,
                        onCheckedChange = { softRampEnabled = it },
                        modifier = Modifier.testTag("comeback_soft_ramp_switch"),
                    )
                }
            }

            if (errorMsg != null) {
                Text(errorMsg!!, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
            }

            YearOsPrimaryButton(
                text = "Start gentle restart",
                onClick = {
                    if (selectedSteps.isEmpty()) {
                        errorMsg = "Choose at least one tiny step to add to Today."
                    } else {
                        onStartGentleRestart(selectedSteps.toList(), softRampEnabled)
                        onBack()
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("comeback_start_button"),
            )
        }
    }
}
