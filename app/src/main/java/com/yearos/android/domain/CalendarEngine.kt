package com.yearos.android.domain

import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.HabitEntity
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.GregorianCalendar
import java.util.Locale
import java.util.TimeZone

object CalendarEngine {

    private val shortMonths = arrayOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec",
    )
    private val shortWeekdays = arrayOf(
        "Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat",
    )

    fun nowCalendar(): GregorianCalendar = GregorianCalendar()

    fun currentYear(): Int = nowCalendar().get(Calendar.YEAR)

    fun todayIso(): String = calendarToIso(nowCalendar())

    fun isLeapYear(year: Int): Boolean = GregorianCalendar().isLeapYear(year)

    fun daysInYear(year: Int): Int = if (isLeapYear(year)) 366 else 365

    fun calendarToIso(cal: Calendar): String {
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun millisToIso(millis: Long): String {
        val cal = GregorianCalendar().apply { timeInMillis = millis }
        return calendarToIso(cal)
    }

    fun epochDayUtcToIso(utcMillis: Long): String {
        val cal = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = utcMillis
        }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return String.format(Locale.US, "%04d-%02d-%02d", y, m, d)
    }

    fun isoToEpochUtcMillis(dateIso: String): Long? {
        val parsed = parseIso(dateIso) ?: return null
        val utc = GregorianCalendar(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                parsed.get(Calendar.YEAR),
                parsed.get(Calendar.MONTH),
                parsed.get(Calendar.DAY_OF_MONTH),
                0,
                0,
                0,
            )
            set(Calendar.MILLISECOND, 0)
        }
        return utc.timeInMillis
    }

    fun normalizeDateInput(raw: String): String? {
        val trimmed = raw.trim().replace('/', '-')
        val parts = trimmed.split("-")
        if (parts.size != 3) return null
        val year = parts[0].trim().toIntOrNull() ?: return null
        val month = parts[1].trim().toIntOrNull() ?: return null
        val day = parts[2].trim().toIntOrNull() ?: return null
        if (year !in 1900..2200 || month !in 1..12 || day !in 1..31) return null
        val candidate = String.format(Locale.US, "%04d-%02d-%02d", year, month, day)
        return if (parseIso(candidate) != null) candidate else null
    }

    fun normalizeTimeInput(raw: String): String? {
        val trimmed = raw.trim().replace('.', ':')
        val parts = trimmed.split(":")
        if (parts.size != 2) return null
        val hourPart = parts[0].trim()
        val minutePart = parts[1].trim()
        if (minutePart.length != 2) return null
        val hour = hourPart.toIntOrNull() ?: return null
        val minute = minutePart.toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    fun isValidTime24(raw: String): Boolean = normalizeTimeInput(raw) != null

    fun parseIso(dateIso: String): GregorianCalendar? {
        val parts = dateIso.trim().split("-")
        if (parts.size != 3) return null
        val year = parts[0].toIntOrNull() ?: return null
        val month = parts[1].toIntOrNull() ?: return null
        val day = parts[2].toIntOrNull() ?: return null
        if (month !in 1..12 || day !in 1..31 || year < 1900 || year > 2200) return null
        val cal = GregorianCalendar(year, month - 1, 1)
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        if (day > maxDay) return null
        cal.set(Calendar.DAY_OF_MONTH, day)
        return cal
    }

    fun isValidIsoDate(dateIso: String): Boolean = parseIso(dateIso) != null

    fun dayOfYear(dateIso: String): Int {
        val cal = parseIso(dateIso) ?: return 1
        return cal.get(Calendar.DAY_OF_YEAR)
    }

    fun dayOfYearToIso(year: Int, dayOfYear: Int): String {
        val clamped = dayOfYear.coerceIn(1, daysInYear(year))
        val cal = GregorianCalendar(year, Calendar.JANUARY, 1)
        cal.set(Calendar.DAY_OF_YEAR, clamped)
        return calendarToIso(cal)
    }

    fun isoDayOfWeek(dateIso: String): Int {
        // Returns 1 = Monday .. 7 = Sunday
        val cal = parseIso(dateIso) ?: nowCalendar()
        val dow = cal.get(Calendar.DAY_OF_WEEK)
        return if (dow == Calendar.SUNDAY) 7 else dow - 1
    }

    fun addDays(dateIso: String, deltaDays: Int): String {
        val cal = parseIso(dateIso) ?: nowCalendar()
        cal.add(Calendar.DAY_OF_MONTH, deltaDays)
        return calendarToIso(cal)
    }

    fun addMonths(dateIso: String, deltaMonths: Int): String {
        val cal = parseIso(dateIso) ?: nowCalendar()
        cal.add(Calendar.MONTH, deltaMonths)
        return calendarToIso(cal)
    }

    fun addYears(dateIso: String, deltaYears: Int): String {
        val cal = parseIso(dateIso) ?: nowCalendar()
        cal.add(Calendar.YEAR, deltaYears)
        return calendarToIso(cal)
    }

    fun daysBetween(startIso: String, endIso: String): Int {
        val s = parseIso(startIso) ?: return 0
        val e = parseIso(endIso) ?: return 0
        s.set(Calendar.HOUR_OF_DAY, 12)
        s.set(Calendar.MINUTE, 0)
        s.set(Calendar.SECOND, 0)
        s.set(Calendar.MILLISECOND, 0)
        e.set(Calendar.HOUR_OF_DAY, 12)
        e.set(Calendar.MINUTE, 0)
        e.set(Calendar.SECOND, 0)
        e.set(Calendar.MILLISECOND, 0)
        val diff = e.timeInMillis - s.timeInMillis
        return (diff / 86_400_000L).toInt()
    }

    fun yearProgressFraction(year: Int, referenceTodayIso: String = todayIso()): Float {
        val refCal = parseIso(referenceTodayIso) ?: nowCalendar()
        val refYear = refCal.get(Calendar.YEAR)
        val total = daysInYear(year).toFloat()
        return when {
            refYear > year -> 1f
            refYear < year -> 0f
            else -> (refCal.get(Calendar.DAY_OF_YEAR).toFloat() / total).coerceIn(0f, 1f)
        }
    }

    fun daysRemainingInYear(year: Int, referenceTodayIso: String = todayIso()): Int {
        val refCal = parseIso(referenceTodayIso) ?: nowCalendar()
        val refYear = refCal.get(Calendar.YEAR)
        val total = daysInYear(year)
        return when {
            refYear > year -> 0
            refYear < year -> total
            else -> (total - refCal.get(Calendar.DAY_OF_YEAR)).coerceAtLeast(0)
        }
    }

    fun formatEditorialDate(dateIso: String): String {
        val cal = parseIso(dateIso) ?: return dateIso
        val wd = shortWeekdays[cal.get(Calendar.DAY_OF_WEEK) - 1]
        val m = shortMonths[cal.get(Calendar.MONTH)]
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val y = cal.get(Calendar.YEAR)
        return "$wd, $m $d, $y"
    }

    fun formatShortMonthDay(dateIso: String): String {
        val cal = parseIso(dateIso) ?: return dateIso
        val m = shortMonths[cal.get(Calendar.MONTH)]
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return "$m $d"
    }

    fun formatShortMonthDayYear(dateIso: String): String {
        val cal = parseIso(dateIso) ?: return dateIso
        val m = shortMonths[cal.get(Calendar.MONTH)]
        val d = cal.get(Calendar.DAY_OF_MONTH)
        val y = cal.get(Calendar.YEAR)
        return "$m $d, $y"
    }

    fun formatMillisDateTime(millis: Long): String {
        if (millis <= 0L) return "Never"
        val fmt = SimpleDateFormat("MMM d, yyyy · hh:mm a", Locale.US)
        return fmt.format(Date(millis))
    }

    fun formatTimeHourMinute(millis: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.US)
        return fmt.format(Date(millis))
    }

    fun last7DaysIso(endDateIso: String = todayIso()): List<String> {
        return (-6..0).map { offset -> addDays(endDateIso, offset) }
    }

    fun currentWeekMonToSun(referenceIso: String = todayIso()): List<String> {
        val dow = isoDayOfWeek(referenceIso) // 1..7
        val monday = addDays(referenceIso, -(dow - 1))
        return (0..6).map { addDays(monday, it) }
    }

    fun weekdaySingleLetter(dateIso: String): String {
        return when (isoDayOfWeek(dateIso)) {
            1 -> "M"
            2 -> "T"
            3 -> "W"
            4 -> "T"
            5 -> "F"
            6 -> "S"
            else -> "S"
        }
    }

    fun currentQuarterKey(dateIso: String = todayIso()): String {
        val cal = parseIso(dateIso) ?: nowCalendar()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) // 0..11
        val q = (month / 3) + 1
        return "$year-Q$q"
    }

    fun greetingForHour(hour24: Int = nowCalendar().get(Calendar.HOUR_OF_DAY)): String {
        return when {
            hour24 < 12 -> "Good morning"
            hour24 < 17 -> "Good afternoon"
            else -> "Good evening"
        }
    }

    fun isHabitScheduledForDate(habit: HabitEntity, dateIso: String): Boolean {
        val dow = isoDayOfWeek(dateIso).toString()
        val days = habit.daysMask.split(",").map { it.trim() }
        return days.contains(dow)
    }

    fun isTaskScheduledForDate(task: DailyTaskEntity, dateIso: String): Boolean {
        if (task.dateIso == dateIso) return true
        if (task.dateIso > dateIso) return false
        return when (task.recurrence) {
            "Daily" -> true
            "Weekdays" -> isoDayOfWeek(dateIso) in 1..5
            "Weekly" -> isoDayOfWeek(task.dateIso) == isoDayOfWeek(dateIso)
            "Monthly" -> {
                val base = parseIso(task.dateIso) ?: return false
                val target = parseIso(dateIso) ?: return false
                val desiredDom = base.get(Calendar.DAY_OF_MONTH)
                val maxDom = target.getActualMaximum(Calendar.DAY_OF_MONTH)
                target.get(Calendar.DAY_OF_MONTH) == desiredDom.coerceAtMost(maxDom)
            }
            else -> false
        }
    }

    fun parseTimeMinutesOfDay(hhmm: String): Int? {
        val normalized = normalizeTimeInput(hhmm) ?: return null
        val parts = normalized.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: return null
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: return null
        return hour * 60 + minute
    }

    fun currentMinutesOfDay(cal: Calendar = nowCalendar()): Int =
        cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)

    fun isTaskBlockActiveNow(
        startTime: String,
        durationMinutes: Int,
        nowMinutes: Int = currentMinutesOfDay(),
        isPreviousDayTask: Boolean = false,
    ): Boolean {
        val start = parseTimeMinutesOfDay(startTime) ?: return false
        val end = start + durationMinutes.coerceAtLeast(15)
        return if (isPreviousDayTask) {
            end > 1440 && nowMinutes in 0 until (end - 1440)
        } else {
            nowMinutes in start until end
        }
    }

    fun doTimeBlocksOverlap(
        startTimeA: String,
        durationMinutesA: Int,
        startTimeB: String,
        durationMinutesB: Int,
    ): Boolean {
        val startA = parseTimeMinutesOfDay(startTimeA) ?: return false
        val startB = parseTimeMinutesOfDay(startTimeB) ?: return false
        val endA = startA + durationMinutesA.coerceAtLeast(15)
        val endB = startB + durationMinutesB.coerceAtLeast(15)
        return startA < endB && startB < endA
    }

    fun availableYears(
        goalYears: List<Int>,
        focusDates: List<String>,
        habitDates: List<String>,
        journalDates: List<String>,
        taskDates: List<String> = emptyList(),
        milestoneDates: List<String> = emptyList(),
        dayNoteDates: List<String> = emptyList(),
    ): List<Int> {
        val current = currentYear()
        val years = mutableSetOf(current, current - 1)
        years.addAll(goalYears.filter { it in 2000..2100 })
        (focusDates + habitDates + journalDates + taskDates + milestoneDates + dayNoteDates).forEach { iso ->
            iso.take(4).toIntOrNull()?.takeIf { it in 2000..2100 }?.let { years.add(it) }
        }
        return years.sorted()
    }
}
