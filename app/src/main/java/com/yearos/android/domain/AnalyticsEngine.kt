package com.yearos.android.domain

import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.DayNoteEntity
import com.yearos.android.data.local.FocusSessionEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.HabitLogEntity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.data.local.TaskLogEntity
import java.util.Calendar
import java.util.GregorianCalendar
import kotlin.math.roundToInt

data class PixelDaySummary(
    val dayOfYear: Int,
    val dateIso: String,
    val intensity: Int, // -1 future, 0 rest/empty, 1 light, 2 steady, 3 deep/milestone
    val isMilestone: Boolean,
    val milestoneTitle: String?,
    val completedTasks: Int,
    val totalTasks: Int,
    val completedHabits: Int,
    val totalHabits: Int,
    val focusMinutes: Int,
    val isRestDay: Boolean,
    val hasJournal: Boolean,
)

data class YearWrappedStats(
    val year: Int,
    val activeDays: Int,
    val totalFocusMinutes: Int,
    val totalHabitsCompleted: Int,
    val completedGoalsCount: Int,
    val completedMilestonesCount: Int,
    val journalEntriesCount: Int,
    val topMood: String?,
    val definingMilestones: List<MilestoneEntity>,
)

enum class GoalPaceStatus {
    COMPLETED,
    ARCHIVED,
    OVERDUE,
    ON_TRACK,
    AT_RISK,
}

data class InsightsSummary(
    val totalPeriodFocusMinutes: Int,
    val barValues: List<Pair<String, Int>>, // label to minutes
    val peakFocusWindow: String,
    val habitConsistencyPct: Int,
    val scheduledHabitsCount: Int,
    val completedHabitsCount: Int,
    val activeGoalsCount: Int,
    val onTrackGoalsCount: Int,
    val overdueGoalsCount: Int = 0,
    val observationText: String,
)

object AnalyticsEngine {

    fun isDeepFocusSession(session: FocusSessionEntity): Boolean =
        !session.modeLabel.equals("Break", ignoreCase = true)

    fun isTaskCompletedOnDate(
        task: DailyTaskEntity,
        dateIso: String,
        taskLogsByPair: Map<Pair<Long, String>, Boolean>,
    ): Boolean {
        val logged = taskLogsByPair[task.id to dateIso]
        if (logged != null) return logged
        return task.recurrence == "None" && task.dateIso == dateIso && task.isCompleted
    }

    fun calculateGoalProgress(goal: GoalEntity, milestones: List<MilestoneEntity>): Float {
        val linked = milestones.filter { it.goalId == goal.id }
        if (linked.isEmpty()) return if (goal.isCompleted) 1f else 0f
        val done = linked.count { it.isCompleted }
        return (done.toFloat() / linked.size.toFloat()).coerceIn(0f, 1f)
    }

    fun classifyGoalPace(
        goal: GoalEntity,
        milestones: List<MilestoneEntity>,
        todayIso: String = CalendarEngine.todayIso(),
    ): GoalPaceStatus {
        if (goal.isArchived) return GoalPaceStatus.ARCHIVED
        if (goal.isCompleted) return GoalPaceStatus.COMPLETED
        val daysLeft = CalendarEngine.daysBetween(todayIso, goal.dueDateIso)
        if (daysLeft < 0) return GoalPaceStatus.OVERDUE
        val progress = calculateGoalProgress(goal, milestones)
        if (progress >= 1f) return GoalPaceStatus.ON_TRACK
        val startIso = if (goal.createdAtMillis > 0L) {
            val createdIso = CalendarEngine.millisToIso(goal.createdAtMillis)
            if (createdIso <= goal.dueDateIso) createdIso else goal.dueDateIso
        } else {
            val yearStart = "${goal.targetYear}-01-01"
            if (yearStart <= goal.dueDateIso) yearStart else goal.dueDateIso
        }
        val totalDays = CalendarEngine.daysBetween(startIso, goal.dueDateIso).coerceAtLeast(1)
        val elapsedDays = CalendarEngine.daysBetween(startIso, todayIso).coerceIn(0, totalDays)
        val expectedFraction = elapsedDays.toFloat() / totalDays.toFloat()
        return when {
            progress == 0f && (daysLeft <= 14 || expectedFraction >= 0.5f) -> GoalPaceStatus.AT_RISK
            progress + 0.15f >= expectedFraction -> GoalPaceStatus.ON_TRACK
            daysLeft >= 14 && expectedFraction < 0.35f -> GoalPaceStatus.ON_TRACK
            else -> GoalPaceStatus.AT_RISK
        }
    }

    fun effectiveHabitStartIso(
        habit: HabitEntity,
        earliestCompletedIso: String? = null,
    ): String {
        val explicitStart = habit.startDateIso.takeIf { it.isNotBlank() && CalendarEngine.isValidIsoDate(it) }
            ?: if (habit.createdAtMillis > 0L) CalendarEngine.millisToIso(habit.createdAtMillis) else ""
        return when {
            explicitStart.isBlank() -> earliestCompletedIso.orEmpty()
            earliestCompletedIso != null && earliestCompletedIso < explicitStart -> earliestCompletedIso
            else -> explicitStart
        }
    }

    fun calculateHabitStreakDays(
        habit: HabitEntity,
        logs: List<HabitLogEntity>,
        dayNotes: List<DayNoteEntity>,
        referenceTodayIso: String = CalendarEngine.todayIso(),
    ): Int {
        val completedDates = logs.filter { it.habitId == habit.id && it.completed }.map { it.dateIso }.toSet()
        val restDates = dayNotes.filter { it.isRestDay }.map { it.dateIso }.toSet()
        var streak = 0
        var cursor = referenceTodayIso
        // Allow today to be pending without breaking yesterday's streak
        if (!completedDates.contains(cursor)) {
            cursor = CalendarEngine.addDays(cursor, -1)
        }
        var guard = 0
        while (guard < 3660) {
            guard++
            val scheduled = CalendarEngine.isHabitScheduledForDate(habit, cursor)
            when {
                completedDates.contains(cursor) -> {
                    streak++
                    cursor = CalendarEngine.addDays(cursor, -1)
                }
                !scheduled -> {
                    cursor = CalendarEngine.addDays(cursor, -1)
                }
                habit.restDayProtection && restDates.contains(cursor) -> {
                    cursor = CalendarEngine.addDays(cursor, -1)
                }
                else -> break
            }
        }
        return streak
    }

    fun buildYearPixels(
        year: Int,
        todayIso: String,
        tasks: List<DailyTaskEntity>,
        taskLogs: List<TaskLogEntity> = emptyList(),
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        focusSessions: List<FocusSessionEntity>,
        milestones: List<MilestoneEntity>,
        journalEntries: List<JournalEntryEntity>,
        dayNotes: List<DayNoteEntity>,
    ): List<PixelDaySummary> {
        val totalDays = CalendarEngine.daysInYear(year)
        val logsByDate = habitLogs.filter { it.completed }.groupBy { it.dateIso }
        val taskLogsByPair = taskLogs.associate { (it.taskId to it.dateIso) to it.completed }
        val focusByDate = focusSessions.filter(::isDeepFocusSession).groupBy { it.dateIso }
        val milestoneByDate = milestones.filter { it.isCompleted && !it.completedDateIso.isNullOrBlank() }
            .groupBy { it.completedDateIso!! }
        val journalDates = journalEntries.map { it.dateIso }.toSet()
        val notesByDate = dayNotes.associateBy { it.dateIso }

        return (1..totalDays).map { dayNum ->
            val dateIso = CalendarEngine.dayOfYearToIso(year, dayNum)
            val isFuture = dateIso > todayIso
            val dayMilestones = milestoneByDate[dateIso].orEmpty()
            val isMilestone = !isFuture && dayMilestones.isNotEmpty()
            val dayFocus = focusByDate[dateIso].orEmpty().sumOf { it.durationMinutes }
            val dayHabitsDone = logsByDate[dateIso].orEmpty().size
            val dayScheduledHabits = habits.count { CalendarEngine.isHabitScheduledForDate(it, dateIso) }
            val dayTasks = tasks.filter { CalendarEngine.isTaskScheduledForDate(it, dateIso) }
            val completedTasks = dayTasks.count { isTaskCompletedOnDate(it, dateIso, taskLogsByPair) }
            val isRest = notesByDate[dateIso]?.isRestDay == true
            val hasJournal = journalDates.contains(dateIso)

            val activityScore = dayHabitsDone + completedTasks + (dayFocus / 25) + (if (hasJournal) 1 else 0)
            val intensity = when {
                isFuture -> -1
                isMilestone || activityScore >= 5 || dayFocus >= 75 -> 3
                activityScore >= 3 || dayFocus >= 25 -> 2
                activityScore >= 1 -> 1
                else -> 0
            }

            PixelDaySummary(
                dayOfYear = dayNum,
                dateIso = dateIso,
                intensity = intensity,
                isMilestone = isMilestone,
                milestoneTitle = dayMilestones.firstOrNull()?.title,
                completedTasks = completedTasks,
                totalTasks = dayTasks.size,
                completedHabits = dayHabitsDone,
                totalHabits = dayScheduledHabits,
                focusMinutes = dayFocus,
                isRestDay = isRest,
                hasJournal = hasJournal,
            )
        }
    }

    fun calculateInsights(
        isMonthly: Boolean,
        todayIso: String,
        habits: List<HabitEntity>,
        habitLogs: List<HabitLogEntity>,
        focusSessions: List<FocusSessionEntity>,
        goals: List<GoalEntity>,
        milestones: List<MilestoneEntity>,
        journalEntries: List<JournalEntryEntity>,
        dayNotes: List<DayNoteEntity> = emptyList(),
    ): InsightsSummary {
        val windowDates = if (isMonthly) {
            (29 downTo 0).map { CalendarEngine.addDays(todayIso, -it) }
        } else {
            CalendarEngine.currentWeekMonToSun(todayIso)
        }
        val windowSet = windowDates.toSet()

        val periodFocus = focusSessions.filter { isDeepFocusSession(it) && it.dateIso in windowSet }
        val totalFocusMinutes = periodFocus.sumOf { it.durationMinutes }

        val bars: List<Pair<String, Int>> = if (isMonthly) {
            // Partition all 30 days into 4 contiguous buckets [8, 7, 7, 8] so sum(bars) == totalFocusMinutes
            val ranges = listOf(0 until 8, 8 until 15, 15 until 22, 22 until windowDates.size)
            ranges.mapIndexed { idx, range ->
                val chunkSet = range.map { windowDates[it] }.toSet()
                val mins = periodFocus.filter { it.dateIso in chunkSet }.sumOf { it.durationMinutes }
                "W${idx + 1}" to mins
            }
        } else {
            windowDates.map { date ->
                val mins = periodFocus.filter { it.dateIso == date }.sumOf { it.durationMinutes }
                CalendarEngine.weekdaySingleLetter(date) to mins
            }
        }

        val peakWindow = if (periodFocus.isEmpty()) {
            "No sessions logged yet"
        } else {
            val hourBuckets = periodFocus.groupBy { session ->
                val cal = GregorianCalendar().apply { timeInMillis = session.completedAtMillis }
                cal.get(Calendar.HOUR_OF_DAY)
            }
            val bestHour = hourBuckets.maxByOrNull { (_, list) -> list.sumOf { it.durationMinutes } }?.key ?: 9
            val endHour = (bestHour + 2) % 24
            String.format("%02d:00 – %02d:00", bestHour, endHour)
        }

        val activeDates = windowDates.filter { it <= todayIso }
        val restDates = dayNotes.filter { it.isRestDay }.map { it.dateIso }.toSet()
        var scheduledTotal = 0
        var completedTotal = 0
        val completedLogPairs = habitLogs.filter { it.completed }.map { it.habitId to it.dateIso }.toSet()
        val earliestCompletedByHabit = habitLogs
            .filter { it.completed }
            .groupBy { it.habitId }
            .mapValues { (_, list) -> list.minOf { it.dateIso } }

        for (habit in habits.filter { it.isActive }) {
            val effectiveStartIso = effectiveHabitStartIso(habit, earliestCompletedByHabit[habit.id])
            for (date in activeDates) {
                if (effectiveStartIso.isNotBlank() && date < effectiveStartIso) continue
                if (CalendarEngine.isHabitScheduledForDate(habit, date)) {
                    val isCompleted = (habit.id to date) in completedLogPairs
                    if (habit.restDayProtection && date in restDates && !isCompleted) {
                        continue
                    }
                    scheduledTotal++
                    if (isCompleted) {
                        completedTotal++
                    }
                }
            }
        }
        val habitPct = if (scheduledTotal == 0) 0 else ((completedTotal * 100f) / scheduledTotal).roundToInt()

        val activeGoals = goals.filter { !it.isArchived && !it.isCompleted }
        val goalPaces = activeGoals.map { classifyGoalPace(it, milestones, todayIso) }
        val onTrack = goalPaces.count { it == GoalPaceStatus.ON_TRACK }
        val overdue = goalPaces.count { it == GoalPaceStatus.OVERDUE }

        val observation = when {
            periodFocus.isEmpty() && completedTotal == 0 && journalEntries.isEmpty() ->
                "Start logging habits, focus sessions, or journal reflections to reveal your personal patterns."
            overdue > 0 ->
                "$overdue active goal${if (overdue == 1) " is" else "s are"} past target date. Consider reviewing milestones or adjusting timelines."
            journalEntries.isNotEmpty() && periodFocus.isNotEmpty() -> {
                val journalDates = journalEntries.map { it.dateIso }.toSet()
                val journalFocusAvg = periodFocus.filter { it.dateIso in journalDates }
                    .let { list -> if (list.isEmpty()) 0 else list.sumOf { it.durationMinutes } / list.size }
                val otherFocusAvg = periodFocus.filter { it.dateIso !in journalDates }
                    .let { list -> if (list.isEmpty()) 0 else list.sumOf { it.durationMinutes } / list.size }
                if (journalFocusAvg > otherFocusAvg && otherFocusAvg > 0) {
                    val pctGain = (((journalFocusAvg - otherFocusAvg) * 100f) / otherFocusAvg).roundToInt()
                    "On days you journal, your focus sessions average $pctGain% longer ($journalFocusAvg min vs $otherFocusAvg min)."
                } else {
                    "You logged ${totalFocusMinutes / 60}h ${totalFocusMinutes % 60}m of deep focus and completed $completedTotal habits in this window."
                }
            }
            habitPct >= 80 ->
                "Your $habitPct% habit consistency shows strong daily momentum without over-scheduling."
            else ->
                "You have logged $totalFocusMinutes minutes of focus and $completedTotal habit check-ins so far."
        }

        return InsightsSummary(
            totalPeriodFocusMinutes = totalFocusMinutes,
            barValues = bars,
            peakFocusWindow = peakWindow,
            habitConsistencyPct = habitPct,
            scheduledHabitsCount = scheduledTotal,
            completedHabitsCount = completedTotal,
            activeGoalsCount = activeGoals.size,
            onTrackGoalsCount = onTrack,
            overdueGoalsCount = overdue,
            observationText = observation,
        )
    }

    fun calculateYearWrapped(
        year: Int,
        goals: List<GoalEntity>,
        milestones: List<MilestoneEntity>,
        habitLogs: List<HabitLogEntity>,
        focusSessions: List<FocusSessionEntity>,
        journalEntries: List<JournalEntryEntity>,
    ): YearWrappedStats {
        val prefix = "$year-"
        val yearLogs = habitLogs.filter { it.completed && it.dateIso.startsWith(prefix) }
        val yearFocus = focusSessions.filter { isDeepFocusSession(it) && it.dateIso.startsWith(prefix) }
        val yearJournals = journalEntries.filter { it.dateIso.startsWith(prefix) }
        val yearGoals = goals.filter { it.targetYear == year || it.completedDateIso?.startsWith(prefix) == true }
        val yearMilestones = milestones.filter { it.isCompleted && it.completedDateIso?.startsWith(prefix) == true }

        val activeDates = buildSet {
            yearLogs.forEach { add(it.dateIso) }
            yearFocus.forEach { add(it.dateIso) }
            yearJournals.forEach { add(it.dateIso) }
            yearMilestones.forEach { it.completedDateIso?.let(::add) }
        }

        val topMood = yearJournals
            .groupingBy { it.mood }
            .eachCount()
            .maxByOrNull { it.value }
            ?.key

        return YearWrappedStats(
            year = year,
            activeDays = activeDates.size,
            totalFocusMinutes = yearFocus.sumOf { it.durationMinutes },
            totalHabitsCompleted = yearLogs.size,
            completedGoalsCount = yearGoals.count { it.isCompleted },
            completedMilestonesCount = yearMilestones.size,
            journalEntriesCount = yearJournals.size,
            topMood = topMood,
            definingMilestones = yearMilestones.sortedByDescending { it.completedDateIso }.take(5),
        )
    }

    fun daysSinceLastActivity(
        todayIso: String,
        habitLogs: List<HabitLogEntity>,
        focusSessions: List<FocusSessionEntity>,
        journalEntries: List<JournalEntryEntity>,
        tasks: List<DailyTaskEntity>,
        taskLogs: List<TaskLogEntity> = emptyList(),
    ): Int {
        val latestDates = buildList {
            habitLogs.filter { it.completed }.maxOfOrNull { it.dateIso }?.let(::add)
            focusSessions.filter(::isDeepFocusSession).maxOfOrNull { it.dateIso }?.let(::add)
            journalEntries.maxOfOrNull { it.dateIso }?.let(::add)
            taskLogs.filter { it.completed }.maxOfOrNull { it.dateIso }?.let(::add)
            tasks.filter { it.recurrence == "None" && it.isCompleted }.maxOfOrNull { it.dateIso }?.let(::add)
        }
        val mostRecent = latestDates.maxOrNull() ?: return 0
        return CalendarEngine.daysBetween(mostRecent, todayIso).coerceAtLeast(0)
    }
}
