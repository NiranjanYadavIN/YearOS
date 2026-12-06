package com.yearos.android

import androidx.biometric.BiometricPrompt
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.DayNoteEntity
import com.yearos.android.data.local.FocusSessionEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.HabitLogEntity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.data.local.TaskLogEntity
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.util.BiometricHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyticsEngineTest {

    @Test
    fun goalProgressReflectsCompletedMilestones() {
        val goal = GoalEntity(id = 1L, title = "Run Half Marathon", category = "Health", targetYear = 2027, dueDateIso = "2027-10-15")
        val milestones = listOf(
            MilestoneEntity(id = 1L, goalId = 1L, title = "5K", dueDateIso = "2027-03-01", isCompleted = true),
            MilestoneEntity(id = 2L, goalId = 1L, title = "10K", dueDateIso = "2027-05-01", isCompleted = true),
            MilestoneEntity(id = 3L, goalId = 1L, title = "15K", dueDateIso = "2027-07-01", isCompleted = false),
            MilestoneEntity(id = 4L, goalId = 1L, title = "21.1K", dueDateIso = "2027-10-15", isCompleted = false),
        )
        assertEquals(0.5f, AnalyticsEngine.calculateGoalProgress(goal, milestones), 0.001f)
    }

    @Test
    fun habitStreakPreservesRestDaysWhenProtectionEnabled() {
        val habit = HabitEntity(
            id = 10L,
            title = "Mobility",
            timeOfDay = "Morning",
            daysMask = "1,2,3,4,5,6,7",
            restDayProtection = true,
        )
        val logs = listOf(
            HabitLogEntity(habitId = 10L, dateIso = "2027-01-10", completed = true),
            HabitLogEntity(habitId = 10L, dateIso = "2027-01-08", completed = true),
            HabitLogEntity(habitId = 10L, dateIso = "2027-01-07", completed = true),
        )
        val notes = listOf(DayNoteEntity(dateIso = "2027-01-09", isRestDay = true))

        val streak = AnalyticsEngine.calculateHabitStreakDays(
            habit = habit,
            logs = logs,
            dayNotes = notes,
            referenceTodayIso = "2027-01-10",
        )
        assertEquals(3, streak)
    }

    @Test
    fun yearPixelsGridMatches365And366DaysWithRealIntensity() {
        val leapPixels = AnalyticsEngine.buildYearPixels(
            year = 2028,
            todayIso = "2028-03-05",
            tasks = emptyList(),
            habits = emptyList(),
            habitLogs = listOf(HabitLogEntity(habitId = 1L, dateIso = "2028-02-29", completed = true)),
            focusSessions = listOf(FocusSessionEntity(taskTitle = "Deep work", dateIso = "2028-02-29", durationMinutes = 50, modeLabel = "Deep")),
            milestones = emptyList(),
            journalEntries = emptyList(),
            dayNotes = emptyList(),
        )
        assertEquals(366, leapPixels.size)
        val leapDay = leapPixels.first { it.dateIso == "2028-02-29" }
        assertTrue(leapDay.intensity >= 2)
        val futureDay = leapPixels.first { it.dateIso == "2028-04-01" }
        assertEquals(-1, futureDay.intensity)
    }

    @Test
    fun yearWrappedSummarizesOnlyRealRecords() {
        val wrapped = AnalyticsEngine.calculateYearWrapped(
            year = 2027,
            goals = listOf(GoalEntity(id = 1L, title = "Book", category = "Growth", targetYear = 2027, dueDateIso = "2027-12-01", isCompleted = true, completedDateIso = "2027-11-15")),
            milestones = listOf(MilestoneEntity(id = 1L, goalId = 1L, title = "Draft 1", dueDateIso = "2027-06-01", isCompleted = true, completedDateIso = "2027-05-20")),
            habitLogs = listOf(HabitLogEntity(habitId = 1L, dateIso = "2027-05-21", completed = true)),
            focusSessions = listOf(FocusSessionEntity(taskTitle = "Write", dateIso = "2027-05-20", durationMinutes = 90, modeLabel = "Deep")),
            journalEntries = listOf(JournalEntryEntity(dateIso = "2027-05-22", mood = "Focused", promptText = "Q", content = "Good progress")),
        )
        assertEquals(3, wrapped.activeDays)
        assertEquals(90, wrapped.totalFocusMinutes)
        assertEquals(1, wrapped.totalHabitsCompleted)
        assertEquals(1, wrapped.completedGoalsCount)
        assertEquals("Focused", wrapped.topMood)
    }

    @Test
    fun recurringTasksCreditOnlyLoggedDatesInYearPixels() {
        val task = DailyTaskEntity(
            id = 42L,
            title = "Inbox triage",
            dateIso = "2028-02-01",
            recurrence = "Daily",
            isCompleted = false,
        )
        val pixels = AnalyticsEngine.buildYearPixels(
            year = 2028,
            todayIso = "2028-02-05",
            tasks = listOf(task),
            taskLogs = listOf(TaskLogEntity(taskId = 42L, dateIso = "2028-02-02", completed = true)),
            habits = emptyList(),
            habitLogs = emptyList(),
            focusSessions = emptyList(),
            milestones = emptyList(),
            journalEntries = emptyList(),
            dayNotes = emptyList(),
        )
        val jan31 = pixels.first { it.dateIso == "2028-01-31" }
        val feb2 = pixels.first { it.dateIso == "2028-02-02" }
        val feb3 = pixels.first { it.dateIso == "2028-02-03" }
        assertEquals(0, jan31.totalTasks)
        assertEquals(1, feb2.totalTasks)
        assertEquals(1, feb2.completedTasks)
        assertEquals(1, feb3.totalTasks)
        assertEquals(0, feb3.completedTasks)
    }

    @Test
    fun breakSessionsDoNotInflateDeepFocusMetrics() {
        val sessions = listOf(
            FocusSessionEntity(taskTitle = "Design", dateIso = "2027-05-10", durationMinutes = 25, modeLabel = "Pomodoro"),
            FocusSessionEntity(taskTitle = "Rest", dateIso = "2027-05-10", durationMinutes = 10, modeLabel = "Break"),
        )
        val insights = AnalyticsEngine.calculateInsights(
            isMonthly = false,
            todayIso = "2027-05-10",
            habits = emptyList(),
            habitLogs = emptyList(),
            focusSessions = sessions,
            goals = emptyList(),
            milestones = emptyList(),
            journalEntries = emptyList(),
        )
        val wrapped = AnalyticsEngine.calculateYearWrapped(
            year = 2027,
            goals = emptyList(),
            milestones = emptyList(),
            habitLogs = emptyList(),
            focusSessions = sessions,
            journalEntries = emptyList(),
        )
        val pixels = AnalyticsEngine.buildYearPixels(
            year = 2027,
            todayIso = "2027-05-10",
            tasks = emptyList(),
            habits = emptyList(),
            habitLogs = emptyList(),
            focusSessions = sessions,
            milestones = emptyList(),
            journalEntries = emptyList(),
            dayNotes = emptyList(),
        )
        assertEquals(25, insights.totalPeriodFocusMinutes)
        assertEquals(25, wrapped.totalFocusMinutes)
        assertEquals(25, pixels.first { it.dateIso == "2027-05-10" }.focusMinutes)
    }

    @Test
    fun biometricCancellationCodesAreIgnoredGracefully() {
        assertTrue(BiometricHelper.isCancellationError(BiometricPrompt.ERROR_USER_CANCELED))
        assertTrue(BiometricHelper.isCancellationError(BiometricPrompt.ERROR_NEGATIVE_BUTTON))
        assertTrue(BiometricHelper.isCancellationError(BiometricPrompt.ERROR_CANCELED))
        assertFalse(BiometricHelper.isCancellationError(BiometricPrompt.ERROR_LOCKOUT))
    }

    @Test
    fun habitConsistencyExcludesPreCreationDatesAndProtectedRestDays() {
        val may10Millis = java.util.GregorianCalendar(2027, java.util.Calendar.MAY, 10, 9, 0, 0).timeInMillis
        val brandNewHabit = HabitEntity(
            id = 1L,
            title = "Stretch",
            timeOfDay = "Morning",
            daysMask = "1,2,3,4,5,6,7",
            restDayProtection = true,
            createdAtMillis = may10Millis,
        )
        val firstDayInsights = AnalyticsEngine.calculateInsights(
            isMonthly = false,
            todayIso = "2027-05-10",
            habits = listOf(brandNewHabit),
            habitLogs = listOf(HabitLogEntity(habitId = 1L, dateIso = "2027-05-10", completed = true)),
            focusSessions = emptyList(),
            goals = emptyList(),
            milestones = emptyList(),
            journalEntries = emptyList(),
            dayNotes = emptyList(),
        )
        assertEquals(100, firstDayInsights.habitConsistencyPct)
        assertEquals(1, firstDayInsights.completedHabitsCount)
        assertEquals(1, firstDayInsights.scheduledHabitsCount)

        val wedHabit = brandNewHabit.copy(id = 2L, createdAtMillis = may10Millis)
        val restProtectedInsights = AnalyticsEngine.calculateInsights(
            isMonthly = false,
            todayIso = "2027-05-12",
            habits = listOf(wedHabit),
            habitLogs = listOf(
                HabitLogEntity(habitId = 2L, dateIso = "2027-05-10", completed = true),
                HabitLogEntity(habitId = 2L, dateIso = "2027-05-12", completed = true),
            ),
            focusSessions = emptyList(),
            goals = emptyList(),
            milestones = emptyList(),
            journalEntries = emptyList(),
            dayNotes = listOf(DayNoteEntity(dateIso = "2027-05-11", isRestDay = true)),
        )
        assertEquals(100, restProtectedInsights.habitConsistencyPct)
        assertEquals(2, restProtectedInsights.completedHabitsCount)
        assertEquals(2, restProtectedInsights.scheduledHabitsCount)
    }

    @Test
    fun calendarEngineNormalizesSingleDigitDatesAndTimes() {
        assertEquals("2027-03-05", CalendarEngine.normalizeDateInput("2027-3-5"))
        assertEquals("2027-03-05", CalendarEngine.normalizeDateInput("2027/3/5"))
        assertNull(CalendarEngine.normalizeDateInput("2027-02-29"))
        assertEquals("07:30", CalendarEngine.normalizeTimeInput("7:30"))
        assertEquals("07:30", CalendarEngine.normalizeTimeInput("7.30"))
        assertEquals("23:05", CalendarEngine.normalizeTimeInput("23:05"))
        assertNull(CalendarEngine.normalizeTimeInput("23:5"))
        assertNull(CalendarEngine.normalizeTimeInput("25:00"))
    }
}
