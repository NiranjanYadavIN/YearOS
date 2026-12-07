package com.yearos.android

import androidx.compose.ui.graphics.Color
import com.yearos.android.data.local.FocusSessionEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.HabitLogEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.domain.GoalPaceStatus
import com.yearos.android.ui.theme.DarkBackground
import com.yearos.android.ui.theme.DarkSurface
import com.yearos.android.ui.theme.DarkSurfaceContainer
import com.yearos.android.ui.theme.DarkSurfaceContainerHigh
import com.yearos.android.ui.theme.LightPrimary
import com.yearos.android.ui.theme.LightSurfaceContainerLow
import com.yearos.android.ui.theme.YearOsDarkColorScheme
import com.yearos.android.ui.theme.YearOsLightColorScheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

class YearOsDomainContrastTest {

    @Test
    fun insightsMonthlyBucketsCoverAllDaysAndEqualTotalAcrossSpansAndYearBoundary() {
        val anchorDates = listOf(
            "2027-02-28", // 28-day Feb
            "2028-02-29", // leap Feb
            "2027-04-30", // 30-day Apr
            "2027-01-05", // Dec -> Jan year boundary
        )
        anchorDates.forEach { todayIso ->
            val earliest = CalendarEngine.addDays(todayIso, -29)
            val middle = CalendarEngine.addDays(todayIso, -15)
            val sessions = listOf(
                FocusSessionEntity(taskTitle = "Earliest", dateIso = earliest, durationMinutes = 25, modeLabel = "Pomodoro"),
                FocusSessionEntity(taskTitle = "Middle", dateIso = middle, durationMinutes = 45, modeLabel = "Deep"),
                FocusSessionEntity(taskTitle = "Latest", dateIso = todayIso, durationMinutes = 30, modeLabel = "Deep"),
                FocusSessionEntity(taskTitle = "Break", dateIso = todayIso, durationMinutes = 10, modeLabel = "Break"),
            )
            val summary = AnalyticsEngine.calculateInsights(
                isMonthly = true,
                todayIso = todayIso,
                habits = emptyList(),
                habitLogs = emptyList(),
                focusSessions = sessions,
                goals = emptyList(),
                milestones = emptyList(),
                journalEntries = emptyList(),
            )
            assertEquals("Expected 4 non-empty monthly buckets for $todayIso", 4, summary.barValues.size)
            assertEquals("Period focus must equal sum of bars for $todayIso", 100, summary.totalPeriodFocusMinutes)
            assertEquals(
                "Bar sum must equal period total for $todayIso",
                summary.totalPeriodFocusMinutes,
                summary.barValues.sumOf { it.second },
            )
        }
    }

    @Test
    fun goalPaceClassifiesCompletedArchivedOverdueAtRiskAndFreshOnTrack() {
        val today = "2027-06-15"
        val createdJan1 = GregorianCalendar(2027, Calendar.JANUARY, 1).timeInMillis

        val completedGoal = GoalEntity(
            id = 1L,
            title = "Done",
            category = "Growth",
            targetYear = 2027,
            dueDateIso = "2027-03-01",
            isCompleted = true,
        )
        val archivedGoal = GoalEntity(
            id = 2L,
            title = "Archived",
            category = "Growth",
            targetYear = 2027,
            dueDateIso = "2027-03-01",
            isArchived = true,
        )
        val overdueHighProgress = GoalEntity(
            id = 3L,
            title = "90% Overdue",
            category = "Career",
            targetYear = 2027,
            dueDateIso = "2027-06-10",
            createdAtMillis = createdJan1,
        )
        val overdueMilestones = (1..10).map { idx ->
            com.yearos.android.data.local.MilestoneEntity(
                id = idx.toLong(),
                goalId = 3L,
                title = "M$idx",
                dueDateIso = "2027-06-10",
                isCompleted = idx <= 9,
            )
        }
        val distantZeroProgress = GoalEntity(
            id = 4L,
            title = "Zero progress late in timeline",
            category = "Finance",
            targetYear = 2027,
            dueDateIso = "2027-07-01",
            createdAtMillis = createdJan1,
        )
        val freshGoal = GoalEntity(
            id = 5L,
            title = "Fresh Q3 Goal",
            category = "Health",
            targetYear = 2027,
            dueDateIso = "2027-12-31",
            createdAtMillis = GregorianCalendar(2027, Calendar.JUNE, 14).timeInMillis,
        )

        assertEquals(GoalPaceStatus.COMPLETED, AnalyticsEngine.classifyGoalPace(completedGoal, emptyList(), today))
        assertEquals(GoalPaceStatus.ARCHIVED, AnalyticsEngine.classifyGoalPace(archivedGoal, emptyList(), today))
        assertEquals(GoalPaceStatus.OVERDUE, AnalyticsEngine.classifyGoalPace(overdueHighProgress, overdueMilestones, today))
        assertEquals(GoalPaceStatus.AT_RISK, AnalyticsEngine.classifyGoalPace(distantZeroProgress, emptyList(), today))
        assertEquals(GoalPaceStatus.ON_TRACK, AnalyticsEngine.classifyGoalPace(freshGoal, emptyList(), today))
    }

    @Test
    fun taskActiveNowWindowAndOvernightCarryoverRespectMinuteBoundaries() {
        assertTrue(CalendarEngine.isTaskBlockActiveNow("10:05", 60, nowMinutes = 10 * 60 + 5))
        assertTrue(CalendarEngine.isTaskBlockActiveNow("10:05", 60, nowMinutes = 10 * 60 + 55))
        assertFalse(CalendarEngine.isTaskBlockActiveNow("10:05", 60, nowMinutes = 11 * 60 + 5))

        // Overnight block 23:30 + 90m spans 23:30..24:00 today and 00:00..01:00 tomorrow
        assertTrue(CalendarEngine.isTaskBlockActiveNow("23:30", 90, nowMinutes = 23 * 60 + 45, isPreviousDayTask = false))
        assertTrue(CalendarEngine.isTaskBlockActiveNow("23:30", 90, nowMinutes = 30, isPreviousDayTask = true))
        assertFalse(CalendarEngine.isTaskBlockActiveNow("23:30", 90, nowMinutes = 65, isPreviousDayTask = true))

        // Overlap detection (NEW-05)
        assertTrue(CalendarEngine.doTimeBlocksOverlap("09:00", 60, "09:30", 30))
        assertFalse(CalendarEngine.doTimeBlocksOverlap("09:00", 60, "10:00", 30))
    }

    @Test
    fun availableYearsIncludesTasksMilestonesAndDayNotesOnlyHistoricalYears() {
        val years = CalendarEngine.availableYears(
            goalYears = emptyList(),
            focusDates = emptyList(),
            habitDates = emptyList(),
            journalDates = emptyList(),
            taskDates = listOf("2021-04-12"),
            milestoneDates = listOf("2022-08-01"),
            dayNoteDates = listOf("2020-11-30"),
        )
        assertTrue(years.contains(2020))
        assertTrue(years.contains(2021))
        assertTrue(years.contains(2022))
    }

    @Test
    fun habitConsistencyUsesStartDateIsoToAvoidRetroactiveZeroDenominatorPenalty() {
        val habit = HabitEntity(
            id = 5L,
            title = "Evening stretch",
            timeOfDay = "Evening",
            daysMask = "1,2,3,4,5,6,7",
            startDateIso = "2027-05-11",
        )
        val insights = AnalyticsEngine.calculateInsights(
            isMonthly = false,
            todayIso = "2027-05-12",
            habits = listOf(habit),
            habitLogs = listOf(
                HabitLogEntity(habitId = 5L, dateIso = "2027-05-11", completed = true),
                HabitLogEntity(habitId = 5L, dateIso = "2027-05-12", completed = true),
            ),
            focusSessions = emptyList(),
            goals = emptyList(),
            milestones = emptyList(),
            journalEntries = emptyList(),
        )
        assertEquals(2, insights.scheduledHabitsCount)
        assertEquals(2, insights.completedHabitsCount)
        assertEquals(100, insights.habitConsistencyPct)
    }

    @Test
    fun wcagContrastPassesAcrossLightAndDarkSemanticTokens() {
        val light = YearOsLightColorScheme
        val dark = YearOsDarkColorScheme

        assertTrue(contrastRatio(light.onBackground, light.background) >= 4.5)
        assertTrue(contrastRatio(light.onSurface, light.surface) >= 4.5)
        assertTrue(contrastRatio(light.onSurfaceVariant, light.surface) >= 4.5)
        assertTrue(contrastRatio(light.onPrimary, light.primary) >= 4.5)
        assertTrue(contrastRatio(light.onPrimaryContainer, light.primaryContainer) >= 4.5)
        assertTrue(contrastRatio(light.onSecondaryContainer, light.secondaryContainer) >= 4.5)
        assertTrue(contrastRatio(light.onErrorContainer, light.errorContainer) >= 4.5)
        // Progress fill & chart indicators require >= 3.0 against track
        assertTrue(contrastRatio(LightPrimary, LightSurfaceContainerLow) >= 3.0)

        assertTrue(contrastRatio(dark.onBackground, DarkBackground) >= 4.5)
        assertTrue(contrastRatio(dark.onSurface, DarkSurface) >= 4.5)
        assertTrue(contrastRatio(dark.onSurfaceVariant, DarkSurface) >= 4.5)
        assertTrue(contrastRatio(dark.onSurfaceVariant, DarkSurfaceContainer) >= 4.5)
        assertTrue(contrastRatio(dark.onPrimary, dark.primary) >= 4.5)
        assertTrue(contrastRatio(dark.onPrimaryContainer, dark.primaryContainer) >= 4.5)
        assertTrue(contrastRatio(dark.onSecondaryContainer, dark.secondaryContainer) >= 4.5)
        assertTrue(contrastRatio(dark.onErrorContainer, dark.errorContainer) >= 4.5)
        assertTrue(contrastRatio(dark.primary, DarkSurfaceContainerHigh) >= 3.0)

        // Ensure dark surfaces remain visually separated so charts and cards do not blend (UX-29)
        assertNotEquals(DarkSurface, DarkSurfaceContainer)
        assertNotEquals(DarkSurface, DarkBackground)
    }

    private fun contrastRatio(fg: Color, bg: Color): Double {
        val l1 = relativeLuminance(fg)
        val l2 = relativeLuminance(bg)
        val lighter = max(l1, l2)
        val darker = min(l1, l2)
        return (lighter + 0.05) / (darker + 0.05)
    }

    private fun relativeLuminance(color: Color): Double {
        fun channel(c: Float): Double {
            val v = c.toDouble()
            return if (v <= 0.03928) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
        }
        return 0.2126 * channel(color.red) +
            0.7152 * channel(color.green) +
            0.0722 * channel(color.blue)
    }
}
