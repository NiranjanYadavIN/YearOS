package com.yearos.android.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.MonoLargeTextStyle
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState

@Composable
fun InsightsScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onOpenLifeBalance: () -> Unit,
    onOpenYearWrapped: (Int) -> Unit,
) {
    val ext = LocalYearOsColors.current
    var isMonthly by rememberSaveable { mutableStateOf(false) }

    val summary = remember(
        isMonthly,
        state.todayIso,
        state.habits,
        state.habitLogs,
        state.focusSessions,
        state.goals,
        state.milestones,
        state.journalEntries,
        state.dayNotes,
    ) {
        AnalyticsEngine.calculateInsights(
            isMonthly = isMonthly,
            todayIso = state.todayIso,
            habits = state.habits,
            habitLogs = state.habitLogs,
            focusSessions = state.focusSessions,
            goals = state.goals,
            milestones = state.milestones,
            journalEntries = state.journalEntries,
            dayNotes = state.dayNotes,
        )
    }

    val rangeLabel = remember(isMonthly, state.todayIso) {
        val startIso = if (isMonthly) {
            CalendarEngine.addDays(state.todayIso, -29)
        } else {
            CalendarEngine.currentWeekMonToSun(state.todayIso).first()
        }
        val endIso = if (isMonthly) {
            state.todayIso
        } else {
            CalendarEngine.currentWeekMonToSun(state.todayIso).last()
        }
        "${CalendarEngine.formatShortMonthDay(startIso)} – ${CalendarEngine.formatShortMonthDayYear(endIso)}"
    }

    val latestLifeBalance = state.lifeBalanceEntries.firstOrNull()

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
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    Text(
                        text = rangeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Insights",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(YearOsRadius.Full))
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(YearOsSpacing.Xs),
                    ) {
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(YearOsRadius.Full))
                                .background(if (!isMonthly) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable { isMonthly = false }
                                .padding(horizontal = YearOsSpacing.Sm, vertical = 10.dp)
                                .testTag("insights_week_toggle"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Week",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (!isMonthly) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(YearOsRadius.Full))
                                .background(if (isMonthly) MaterialTheme.colorScheme.surface else Color.Transparent)
                                .clickable { isMonthly = true }
                                .padding(horizontal = YearOsSpacing.Sm, vertical = 10.dp)
                                .testTag("insights_month_toggle"),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "Month",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMonthly) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    YearOsThemeToggleButton(isDark = ext.isDark, onToggle = onToggleTheme)
                }
            }

            // Focus Hours Bar Chart
            YearOsCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Deep focus trend",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Peak window: ${summary.peakFocusWindow}",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val hrs = summary.totalPeriodFocusMinutes / 60f
                    Text(
                        text = String.format("%.1fh", hrs),
                        style = MaterialTheme.typography.displayMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }

                Spacer(modifier = Modifier.height(YearOsSpacing.Md))

                val maxMins = (summary.barValues.maxOfOrNull { it.second } ?: 0).coerceAtLeast(30)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(120.dp),
                    horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    summary.barValues.forEachIndexed { idx, (label, mins) ->
                        val ratio = if (mins <= 0) 0.06f else (mins.toFloat() / maxMins.toFloat()).coerceIn(0.14f, 1f)
                        val isLast = idx == summary.barValues.lastIndex
                        val barColor = when {
                            mins == 0 -> MaterialTheme.colorScheme.surfaceContainerLow
                            isLast -> MaterialTheme.colorScheme.primary
                            ratio >= 0.7f -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                        }
                        val needsBorder = mins == 0 || (!isLast && ratio < 0.7f)
                        val barShape = RoundedCornerShape(YearOsRadius.Xs)
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxHeight()
                                .semantics {
                                    contentDescription = "$label focus: $mins minutes"
                                },
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .weight(1f),
                                contentAlignment = Alignment.BottomCenter,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .fillMaxHeight(ratio)
                                        .clip(barShape)
                                        .background(barColor)
                                        .let { mod ->
                                            if (needsBorder) {
                                                mod.border(1.dp, MaterialTheme.colorScheme.outline, barShape)
                                            } else {
                                                mod
                                            }
                                        },
                                )
                            }
                            Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isLast) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                modifier = Modifier.testTag("insights_bar_label_$idx"),
                            )
                        }
                    }
                }
            }

            // Plain-Spoken Personal Observation
            YearOsTonalBanner {
                Text(
                    text = "Pattern noticed",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                Text(
                    text = summary.observationText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            // Consistency & Links
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = YearOsSpacing.Md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Habit consistency", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "${summary.completedHabitsCount} of ${summary.scheduledHabitsCount} scheduled habits",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = "${summary.habitConsistencyPct}%",
                        style = MonoLargeTextStyle,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = YearOsSpacing.Md),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("${CalendarEngine.currentQuarterKey(state.todayIso)} goal pace", style = MaterialTheme.typography.titleMedium)
                        val overdueSuffix = if (summary.overdueGoalsCount > 0) {
                            " · ${summary.overdueGoalsCount} overdue"
                        } else {
                            ""
                        }
                        Text(
                            text = "${summary.onTrackGoalsCount} of ${summary.activeGoalsCount} active goals on track$overdueSuffix",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    val paceLabel = when {
                        summary.activeGoalsCount == 0 -> "No goals"
                        summary.overdueGoalsCount > 0 -> "${summary.overdueGoalsCount} overdue"
                        summary.onTrackGoalsCount == summary.activeGoalsCount -> "On pace"
                        summary.onTrackGoalsCount == 0 -> "Needs focus"
                        else -> "Mixed pace"
                    }
                    val paceColor = when {
                        summary.overdueGoalsCount > 0 -> MaterialTheme.colorScheme.error
                        summary.activeGoalsCount > 0 && summary.onTrackGoalsCount == summary.activeGoalsCount -> MaterialTheme.colorScheme.primary
                        summary.activeGoalsCount > 0 && summary.onTrackGoalsCount == 0 -> MaterialTheme.colorScheme.error
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        text = paceLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = paceColor,
                        modifier = Modifier.testTag("insights_goal_pace_label"),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onOpenLifeBalance)
                        .padding(vertical = YearOsSpacing.Md)
                        .testTag("insights_life_balance_link"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("Life Balance check-in", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = latestLifeBalance?.let {
                                "Last updated ${CalendarEngine.formatShortMonthDayYear(it.dateIso)}"
                            } ?: "Rate your 7 life domains",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open Life Balance",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onOpenYearWrapped(state.currentYear) }
                        .padding(vertical = YearOsSpacing.Md)
                        .testTag("insights_year_wrapped_link"),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column {
                        Text("${state.currentYear} Year Wrapped", style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = "Annual highlights from local data",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowForward,
                        contentDescription = "Open Year Wrapped",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}
