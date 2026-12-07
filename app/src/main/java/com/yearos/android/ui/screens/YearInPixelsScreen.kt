package com.yearos.android.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import java.util.Calendar
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.components.YearOsCard
import com.yearos.android.ui.components.YearOsPillChip
import com.yearos.android.ui.components.YearOsThemeToggleButton
import com.yearos.android.ui.components.YearOsTonalBanner
import com.yearos.android.ui.theme.LocalYearOsColors
import com.yearos.android.ui.theme.YearOsRadius
import com.yearos.android.ui.theme.YearOsSpacing
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.util.rememberYearOsHaptics

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YearInPixelsScreen(
    state: YearOsMainState,
    onToggleTheme: () -> Unit,
    onToggleRestDay: (String) -> Unit,
    onOpenYearWrapped: (Int) -> Unit,
) {
    val context = LocalContext.current
    val ext = LocalYearOsColors.current
    val haptics = rememberYearOsHaptics()
    val years = remember(
        state.currentYear,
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
            goalYears = state.allGoals.map { it.targetYear } + state.currentYear,
            focusDates = state.focusSessions.map { it.dateIso },
            habitDates = state.habitLogs.map { it.dateIso },
            journalDates = state.journalEntries.map { it.dateIso },
            taskDates = state.tasks.map { it.dateIso } + state.taskLogs.map { it.dateIso },
            milestoneDates = state.milestones.mapNotNull { it.completedDateIso ?: it.dueDateIso.takeIf { d -> d.isNotBlank() } },
            dayNoteDates = state.dayNotes.map { it.dateIso },
        )
    }

    var selectedYear by rememberSaveable(state.currentYear) { mutableIntStateOf(state.currentYear) }
    var isMonthZoom by rememberSaveable { mutableStateOf(false) }
    var zoomedMonth by rememberSaveable(state.todayIso) {
        val currentMonth = CalendarEngine.parseIso(state.todayIso)?.get(Calendar.MONTH)?.plus(1) ?: 1
        mutableIntStateOf(currentMonth)
    }
    val totalDaysInSelectedYear = CalendarEngine.daysInYear(selectedYear)

    val pixelDays = remember(
        selectedYear,
        state.todayIso,
        state.tasks,
        state.taskLogs,
        state.habits,
        state.habitLogs,
        state.focusSessions,
        state.milestones,
        state.journalEntries,
        state.dayNotes,
    ) {
        AnalyticsEngine.buildYearPixels(
            year = selectedYear,
            todayIso = state.todayIso,
            tasks = state.tasks,
            taskLogs = state.taskLogs,
            habits = state.habits,
            habitLogs = state.habitLogs,
            focusSessions = state.focusSessions,
            milestones = state.milestones,
            journalEntries = state.journalEntries,
            dayNotes = state.dayNotes,
        )
    }

    var selectedDayIso by rememberSaveable(selectedYear, state.todayIso) {
        mutableStateOf(
            if (selectedYear == state.currentYear) state.todayIso else "$selectedYear-01-01",
        )
    }

    val activeDaysCount = remember(pixelDays) { pixelDays.count { it.intensity > 0 } }
    val milestonesCount = remember(pixelDays) { pixelDays.count { it.isMilestone } }
    val remainingDays = CalendarEngine.daysRemainingInYear(selectedYear, state.todayIso)
    val selectedDay = pixelDays.firstOrNull { it.dateIso == selectedDayIso } ?: pixelDays.first()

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
            verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Md),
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
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
                    ) {
                        Text(
                            text = selectedYear.toString(),
                            style = MaterialTheme.typography.displayLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Row(
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .clip(RoundedCornerShape(YearOsRadius.Full))
                                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                                .padding(YearOsSpacing.Xs),
                            horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            years.forEach { y ->
                                val isCurr = y == selectedYear
                                Box(
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .clip(RoundedCornerShape(YearOsRadius.Full))
                                        .background(if (isCurr) MaterialTheme.colorScheme.surface else Color.Transparent)
                                        .clickable {
                                            if (selectedYear != y) haptics.tick()
                                            selectedYear = y
                                        }
                                        .padding(horizontal = YearOsSpacing.Sm, vertical = 10.dp)
                                        .testTag("year_selector_$y"),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = y.toString(),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isCurr) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                    val subtitle = if (selectedYear < state.currentYear) {
                        "$totalDaysInSelectedYear days · $activeDaysCount active · Complete"
                    } else {
                        "$totalDaysInSelectedYear days · $activeDaysCount active · $remainingDays remaining"
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                YearOsThemeToggleButton(isDark = ext.isDark, onToggle = onToggleTheme)
            }

            // Summary Metric Strip
            Column {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = YearOsSpacing.Sm),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = activeDaysCount.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Active days",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = milestonesCount.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = "Milestones",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = remainingDays.toString(),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Days left",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            // View Mode Switcher (Annual Overview vs Accessible >=48dp Month Zoom)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Sm),
            ) {
                YearOsPillChip(
                    label = "Year Overview",
                    selected = !isMonthZoom,
                    onClick = { isMonthZoom = false },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pixels_mode_overview"),
                )
                YearOsPillChip(
                    label = "Month Zoom",
                    selected = isMonthZoom,
                    onClick = {
                        val cal = CalendarEngine.parseIso(selectedDayIso)
                        if (cal != null) {
                            zoomedMonth = cal.get(Calendar.MONTH) + 1
                        }
                        isMonthZoom = true
                    },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("pixels_mode_month_zoom"),
                )
            }

            val byMonthAndDay = remember(pixelDays) {
                pixelDays.associateBy { day ->
                    val cal = CalendarEngine.parseIso(day.dateIso)
                    if (cal != null) {
                        (cal.get(Calendar.MONTH) + 1) to cal.get(Calendar.DAY_OF_MONTH)
                    } else {
                        1 to 1
                    }
                }
            }

            if (!isMonthZoom) {
                // 365/366 Interactive Pixel Matrix (12 columns)
                YearOsCard {
                    val monthInitials = listOf("J", "F", "M", "A", "M", "J", "J", "A", "S", "O", "N", "D")
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        monthInitials.forEachIndexed { idx, m ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 32.dp)
                                    .clip(RoundedCornerShape(YearOsRadius.Xs))
                                    .clickable {
                                        haptics.tick()
                                        zoomedMonth = idx + 1
                                        isMonthZoom = true
                                    }
                                    .semantics {
                                        contentDescription = "Zoom to month ${idx + 1}"
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = m,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        for (dayOfMonth in 1..31) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                for (month in 1..12) {
                                    val day = byMonthAndDay[month to dayOfMonth]
                                    if (day == null) {
                                        Spacer(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(16.dp),
                                        )
                                    } else {
                                        val isSelected = day.dateIso == selectedDayIso
                                        val cellColor = when {
                                            day.intensity == -1 -> Color.Transparent
                                            day.isMilestone -> MaterialTheme.colorScheme.primary
                                            day.intensity == 0 -> ext.pixelRest
                                            day.intensity == 1 -> ext.pixelLevel1
                                            day.intensity == 2 -> ext.pixelLevel2
                                            else -> ext.pixelLevel3
                                        }
                                        val borderColor = when {
                                            isSelected -> MaterialTheme.colorScheme.onSurface
                                            day.isMilestone -> MaterialTheme.colorScheme.primaryContainer
                                            day.intensity == -1 -> MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
                                            else -> Color.Transparent
                                        }
                                        val borderWidth = if (isSelected || day.isMilestone) 1.5.dp else 1.dp
                                        val statusWord = when {
                                            day.intensity == -1 -> "Upcoming"
                                            day.isMilestone -> "Milestone ${day.milestoneTitle}"
                                            day.isRestDay -> "Rest day"
                                            day.intensity == 3 -> "Deep focus"
                                            day.intensity >= 1 -> "Active"
                                            else -> "No activity"
                                        }
                                        val label = "${CalendarEngine.formatShortMonthDayYear(day.dateIso)}, day ${day.dayOfYear}, $statusWord, ${day.completedTasks} of ${day.totalTasks} priorities, ${day.completedHabits} of ${day.totalHabits} habits, ${day.focusMinutes}m focus"

                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(16.dp)
                                                .clip(RoundedCornerShape(YearOsRadius.Xs))
                                                .background(cellColor)
                                                .border(borderWidth, borderColor, RoundedCornerShape(YearOsRadius.Xs))
                                                .clickable {
                                                    haptics.tick()
                                                    selectedDayIso = day.dateIso
                                                    zoomedMonth = month
                                                }
                                                .semantics { contentDescription = label }
                                                .testTag("pixel_cell_${day.dayOfYear}"),
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Tap any month header for 48dp zoom",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Text(
                                text = "Rest",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            LegendDot(ext.pixelRest, MaterialTheme.colorScheme.outlineVariant)
                            LegendDot(ext.pixelLevel1, Color.Transparent)
                            LegendDot(ext.pixelLevel2, Color.Transparent)
                            LegendDot(ext.pixelLevel3, Color.Transparent)
                            Text(
                                text = "Deep",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                val monthNames = listOf(
                    "Jan", "Feb", "Mar", "Apr", "May", "Jun",
                    "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
                )
                YearOsCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                    ) {
                        monthNames.forEachIndexed { idx, name ->
                            val monthNum = idx + 1
                            YearOsPillChip(
                                label = name,
                                selected = zoomedMonth == monthNum,
                                onClick = { zoomedMonth = monthNum },
                                modifier = Modifier.testTag("pixels_month_chip_$monthNum"),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                    val monthDays = remember(byMonthAndDay, zoomedMonth) {
                        (1..31).mapNotNull { dom -> byMonthAndDay[zoomedMonth to dom] }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs)) {
                        monthDays.chunked(5).forEach { weekSlice ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                            ) {
                                weekSlice.forEach { day ->
                                    val dom = day.dateIso.takeLast(2).toIntOrNull() ?: day.dayOfYear
                                    val isSelected = day.dateIso == selectedDayIso
                                    val bg = when {
                                        isSelected -> MaterialTheme.colorScheme.primary
                                        day.intensity == -1 -> MaterialTheme.colorScheme.surfaceContainerLow
                                        day.isMilestone -> MaterialTheme.colorScheme.primaryContainer
                                        day.intensity == 0 -> ext.pixelRest
                                        day.intensity == 1 -> ext.pixelLevel1
                                        day.intensity == 2 -> ext.pixelLevel2
                                        else -> ext.pixelLevel3
                                    }
                                    val fg = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        day.isMilestone -> MaterialTheme.colorScheme.onPrimaryContainer
                                        day.intensity >= 2 -> MaterialTheme.colorScheme.onPrimary
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                    val statusWord = when {
                                        day.intensity == -1 -> "Upcoming"
                                        day.isMilestone -> "Milestone ${day.milestoneTitle}"
                                        day.isRestDay -> "Rest day"
                                        day.intensity == 3 -> "Deep focus"
                                        day.intensity >= 1 -> "Active"
                                        else -> "No activity"
                                    }
                                    val label = "${CalendarEngine.formatShortMonthDayYear(day.dateIso)}, day ${day.dayOfYear}, $statusWord, ${day.completedTasks} of ${day.totalTasks} priorities, ${day.completedHabits} of ${day.totalHabits} habits, ${day.focusMinutes}m focus"
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .clip(RoundedCornerShape(YearOsRadius.Md))
                                            .background(bg)
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                                shape = RoundedCornerShape(YearOsRadius.Md),
                                            )
                                            .clickable {
                                                haptics.tick()
                                                selectedDayIso = day.dateIso
                                            }
                                            .semantics { contentDescription = label }
                                            .testTag("pixel_zoom_cell_${day.dayOfYear}"),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dom.toString(),
                                            style = MaterialTheme.typography.labelLarge,
                                            color = fg,
                                        )
                                    }
                                }
                                repeat(5 - weekSlice.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }

            // Selected Day Detail Card
            YearOsTonalBanner {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${CalendarEngine.formatShortMonthDay(selectedDay.dateIso)} · Day ${selectedDay.dayOfYear}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val tag = when {
                            selectedDay.intensity == -1 -> "Upcoming day"
                            selectedDay.isMilestone -> "Milestone Day · ${selectedDay.milestoneTitle}"
                            selectedDay.isRestDay -> "Intentional rest & recovery day"
                            selectedDay.intensity == 3 -> "Deep focus day"
                            selectedDay.intensity >= 1 -> "Steady progress day"
                            else -> "No activity logged"
                        }
                        Text(
                            text = tag,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    Surface(
                        onClick = {
                            val shareText = buildString {
                                append("YearOS · ${CalendarEngine.formatShortMonthDayYear(selectedDay.dateIso)} (Day ${selectedDay.dayOfYear})\n")
                                append("${selectedDay.completedTasks}/${selectedDay.totalTasks} priorities · ")
                                append("${selectedDay.completedHabits}/${selectedDay.totalHabits} habits · ")
                                append("${selectedDay.focusMinutes}m deep focus")
                            }
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, shareText)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share day summary"))
                        },
                        shape = RoundedCornerShape(YearOsRadius.Full),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.testTag("pixel_share_day_button"),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = YearOsSpacing.Md, vertical = YearOsSpacing.Sm),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(YearOsSpacing.Xs),
                        ) {
                            Icon(imageVector = Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Text(text = "Share", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(YearOsSpacing.Sm))
                val focusStr = if (selectedDay.focusMinutes >= 60) {
                    "${selectedDay.focusMinutes / 60}h ${selectedDay.focusMinutes % 60}m"
                } else {
                    "${selectedDay.focusMinutes}m"
                }
                Text(
                    text = "${selectedDay.completedTasks} of ${selectedDay.totalTasks} priorities · ${selectedDay.completedHabits} of ${selectedDay.totalHabits} habits · $focusStr deep focus logged.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (selectedDay.intensity != -1) {
                    Spacer(modifier = Modifier.height(YearOsSpacing.Xs))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        TextButton(
                            onClick = {
                                haptics.toggle(!selectedDay.isRestDay)
                                onToggleRestDay(selectedDay.dateIso)
                            },
                            modifier = Modifier.testTag("pixel_toggle_rest_button"),
                        ) {
                            Icon(imageVector = Icons.Rounded.Hotel, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (selectedDay.isRestDay) "Unmark rest day" else "Mark as rest day")
                        }
                        TextButton(
                            onClick = {
                                haptics.tick()
                                onOpenYearWrapped(selectedYear)
                            },
                            modifier = Modifier.testTag("pixel_open_wrapped_button"),
                        ) {
                            Icon(imageVector = Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("$selectedYear Wrapped")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, border: Color) {
    Box(
        modifier = Modifier
            .size(12.dp)
            .clip(RoundedCornerShape(YearOsRadius.Xs))
            .background(color)
            .border(1.dp, border, RoundedCornerShape(YearOsRadius.Xs)),
    )
}
