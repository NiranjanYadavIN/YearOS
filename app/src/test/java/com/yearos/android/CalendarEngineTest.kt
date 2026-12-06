package com.yearos.android

import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.domain.CalendarEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CalendarEngineTest {

    @Test
    fun leapYearsAndStandardYearsHaveExactDayCounts() {
        assertFalse(CalendarEngine.isLeapYear(2026))
        assertEquals(365, CalendarEngine.daysInYear(2026))

        assertFalse(CalendarEngine.isLeapYear(2027))
        assertEquals(365, CalendarEngine.daysInYear(2027))

        assertTrue(CalendarEngine.isLeapYear(2028))
        assertEquals(366, CalendarEngine.daysInYear(2028))
    }

    @Test
    fun isoDateValidationHandlesLeapDayProperly() {
        assertTrue(CalendarEngine.isValidIsoDate("2028-02-29"))
        assertFalse(CalendarEngine.isValidIsoDate("2027-02-29"))
        assertFalse(CalendarEngine.isValidIsoDate("2026-04-31"))
        assertFalse(CalendarEngine.isValidIsoDate("invalid-date"))
    }

    @Test
    fun yearProgressAndRemainingDaysWorkForAnyYear() {
        val mid2027 = "2027-07-02"
        val day = CalendarEngine.dayOfYear(mid2027)
        val remaining = CalendarEngine.daysRemainingInYear(2027, mid2027)
        assertEquals(365, day + remaining)
        assertEquals(0f, CalendarEngine.yearProgressFraction(2028, "2027-12-31"), 0.001f)
        assertEquals(1f, CalendarEngine.yearProgressFraction(2026, "2027-01-01"), 0.001f)
    }

    @Test
    fun recurringTasksEvaluateDailyWeekdaysWeeklyAndMonthly() {
        val baseTask = DailyTaskEntity(
            title = "Monthly Review",
            dateIso = "2027-01-31",
            recurrence = "Monthly",
        )
        assertTrue(CalendarEngine.isTaskScheduledForDate(baseTask, "2027-02-28"))
        assertTrue(CalendarEngine.isTaskScheduledForDate(baseTask, "2028-02-29"))
        assertFalse(CalendarEngine.isTaskScheduledForDate(baseTask, "2027-02-27"))

        val weekdayTask = baseTask.copy(dateIso = "2026-12-07", recurrence = "Weekdays") // Monday
        assertTrue(CalendarEngine.isTaskScheduledForDate(weekdayTask, "2026-12-11")) // Friday
        assertFalse(CalendarEngine.isTaskScheduledForDate(weekdayTask, "2026-12-12")) // Saturday
    }

    @Test
    fun habitMaskSchedulingAndQuarterKeysMatch() {
        val habit = HabitEntity(title = "Run", timeOfDay = "Morning", daysMask = "1,3,5")
        assertTrue(CalendarEngine.isHabitScheduledForDate(habit, "2026-12-07")) // Mon = 1
        assertFalse(CalendarEngine.isHabitScheduledForDate(habit, "2026-12-08")) // Tue = 2
        assertEquals("2027-Q1", CalendarEngine.currentQuarterKey("2027-02-15"))
        assertEquals("2027-Q4", CalendarEngine.currentQuarterKey("2027-11-20"))
    }
}
