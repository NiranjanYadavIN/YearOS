package com.yearos.android.worker

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.yearos.android.MainActivity
import com.yearos.android.R
import com.yearos.android.YearOsApplication
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.domain.CalendarEngine
import kotlinx.coroutines.flow.first
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.concurrent.TimeUnit

object YearOsNotificationHelper {
    const val CHANNEL_DAILY_RHYTHM = "yearos_daily_rhythm"
    const val CHANNEL_DEEP_FOCUS = "yearos_deep_focus"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val daily = NotificationChannel(
                CHANNEL_DAILY_RHYTHM,
                context.getString(R.string.notification_channel_daily_name),
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = context.getString(R.string.notification_channel_daily_desc)
            }
            val focus = NotificationChannel(
                CHANNEL_DEEP_FOCUS,
                context.getString(R.string.notification_channel_focus_name),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = context.getString(R.string.notification_channel_focus_desc)
            }
            nm.createNotificationChannel(daily)
            nm.createNotificationChannel(focus)
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    fun showNotification(
        context: Context,
        channelId: String,
        notificationId: Int,
        title: String,
        body: String,
    ) {
        if (!canPostNotifications(context)) return
        ensureChannels(context)
        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(context).notify(notificationId, notification)
    }
}

class DailyReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val kind = inputData.getString(KEY_KIND) ?: KIND_MORNING
        val prefsRepo = UserPreferencesRepository(applicationContext)
        val prefs = prefsRepo.getPreferencesOnce()
        val focusState = prefsRepo.focusTimerFlow.first()

        // Respect Deep Focus silence preference
        if (prefs.silenceDuringFocus && focusState.isRunning) {
            return Result.success()
        }

        // Respect Comeback Mode 3-day soft ramp for non-essential nudges
        val today = CalendarEngine.todayIso()
        if (prefs.comebackSoftRampUntilIso.isNotBlank() && today <= prefs.comebackSoftRampUntilIso) {
            if (kind == KIND_HABIT) return Result.success()
        }

        when (kind) {
            KIND_MORNING -> if (prefs.morningBriefEnabled) {
                YearOsNotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = YearOsNotificationHelper.CHANNEL_DAILY_RHYTHM,
                    notificationId = 1001,
                    title = "Morning brief · YearOS",
                    body = "Day ${CalendarEngine.dayOfYear(today)} of ${CalendarEngine.daysInYear(CalendarEngine.currentYear())}. Pick up to three calm priorities for today.",
                )
            }
            KIND_EVENING -> if (prefs.eveningReflectionEnabled) {
                YearOsNotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = YearOsNotificationHelper.CHANNEL_DAILY_RHYTHM,
                    notificationId = 1002,
                    title = "Evening reflection · YearOS",
                    body = "Take two quiet minutes to close out today and log your mood.",
                )
            }
            KIND_HABIT -> if (prefs.habitRemindersEnabled) {
                val dao = (applicationContext as? YearOsApplication)?.database?.dao()
                    ?: YearOsDatabase.getInstance(applicationContext).dao()
                val targetTime = inputData.getString(KEY_TARGET_TIME).orEmpty()
                val activeHabits = dao.getAllHabitsOnce().filter { it.isActive }
                val completedTodayIds = dao.getAllHabitLogsOnce()
                    .filter { it.dateIso == today && it.completed }
                    .map { it.habitId }
                    .toSet()
                val isRestDay = dao.getAllDayNotesOnce()
                    .firstOrNull { it.dateIso == today }
                    ?.isRestDay == true

                val pendingToday = activeHabits.filter { habit ->
                    CalendarEngine.isHabitScheduledForDate(habit, today) &&
                        !(habit.restDayProtection && isRestDay) &&
                        habit.id !in completedTodayIds
                }
                val relevantPending = if (targetTime.isNotBlank()) {
                    pendingToday.filter { it.reminderTime == targetTime }
                } else {
                    pendingToday
                }
                if (relevantPending.isEmpty()) {
                    return Result.success()
                }
                val body = if (relevantPending.size == 1) {
                    "Time for \"${relevantPending.first().title}\"."
                } else {
                    "${relevantPending.size} habits remaining · Start with \"${relevantPending.first().title}\"."
                }
                val notifId = if (targetTime.isBlank()) 1003 else 1003 + (targetTime.hashCode() and 0xFF)
                YearOsNotificationHelper.showNotification(
                    context = applicationContext,
                    channelId = YearOsNotificationHelper.CHANNEL_DAILY_RHYTHM,
                    notificationId = notifId,
                    title = "Habit rhythm · YearOS",
                    body = body,
                )
            }
        }
        return Result.success()
    }

    companion object {
        const val KEY_KIND = "reminder_kind"
        const val KEY_TARGET_TIME = "target_time"
        const val KIND_MORNING = "morning"
        const val KIND_EVENING = "evening"
        const val KIND_HABIT = "habit"
    }
}

class FocusTimerWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val taskTitle = inputData.getString(KEY_TASK_TITLE).orEmpty().ifBlank { "Deep Focus" }
        val minutes = inputData.getInt(KEY_MINUTES, 25).coerceAtLeast(1)
        val modeLabel = inputData.getString(KEY_MODE_LABEL).orEmpty().ifBlank { "Pomodoro" }
        val totalSeconds = inputData.getInt(KEY_TOTAL_SECONDS, minutes * 60).coerceAtLeast(60)
        val sessionId = inputData.getString(KEY_SESSION_ID).orEmpty()
        val targetEndMs = inputData.getLong(KEY_TARGET_END_MS, 0L)
            .let { if (it > 0L) it else System.currentTimeMillis() }

        if (sessionId.isNotBlank()) {
            val repository = (applicationContext as? YearOsApplication)?.repository ?: YearOsRepository(
                YearOsDatabase.getInstance(applicationContext),
                UserPreferencesRepository(applicationContext),
                applicationContext,
            )
            repository.completeFocusTimerSession(
                sessionId = sessionId,
                taskTitle = taskTitle,
                durationMinutes = minutes,
                modeLabel = modeLabel,
                totalSeconds = totalSeconds,
                completedAtEpochMillis = targetEndMs,
            )
        }

        val isBreak = modeLabel.equals("Break", ignoreCase = true)
        YearOsNotificationHelper.showNotification(
            context = applicationContext,
            channelId = YearOsNotificationHelper.CHANNEL_DEEP_FOCUS,
            notificationId = 2001,
            title = if (isBreak) "Break complete" else "Focus session complete",
            body = if (isBreak) {
                "$minutes min break finished. Ready when you are."
            } else {
                "$minutes min completed on \"$taskTitle\". Step away and take a breath."
            },
        )
        return Result.success()
    }

    companion object {
        const val KEY_TASK_TITLE = "task_title"
        const val KEY_MINUTES = "minutes"
        const val KEY_MODE_LABEL = "mode_label"
        const val KEY_TOTAL_SECONDS = "total_seconds"
        const val KEY_SESSION_ID = "session_id"
        const val KEY_TARGET_END_MS = "target_end_ms"
    }
}

object ReminderScheduler {
    private const val WORK_MORNING = "yearos_morning_brief"
    private const val WORK_EVENING = "yearos_evening_reflection"
    private const val WORK_HABIT = "yearos_habit_window"
    private const val WORK_HABIT_PREFIX = "yearos_habit_at_"
    private const val TAG_HABIT_REMINDER = "yearos_habit_reminder"
    private const val WORK_FOCUS = "yearos_focus_timer_complete"
    private val timeRegex = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

    fun syncDailyReminders(
        context: Context,
        morningEnabled: Boolean,
        morningTime: String,
        habitEnabled: Boolean,
        eveningEnabled: Boolean,
        eveningTime: String,
        habitReminderTimes: List<String> = emptyList(),
    ) {
        val wm = WorkManager.getInstance(context)
        if (morningEnabled) {
            scheduleDaily(wm, WORK_MORNING, DailyReminderWorker.KIND_MORNING, morningTime)
        } else {
            wm.cancelUniqueWork(WORK_MORNING)
        }
        if (eveningEnabled) {
            scheduleDaily(wm, WORK_EVENING, DailyReminderWorker.KIND_EVENING, eveningTime)
        } else {
            wm.cancelUniqueWork(WORK_EVENING)
        }
        wm.cancelUniqueWork(WORK_HABIT)
        wm.cancelAllWorkByTag(TAG_HABIT_REMINDER)
        if (habitEnabled) {
            val distinctTimes = habitReminderTimes
                .map { it.trim() }
                .filter { timeRegex.matches(it) }
                .distinct()
            if (distinctTimes.isEmpty()) {
                scheduleDaily(
                    wm = wm,
                    uniqueName = WORK_HABIT,
                    kind = DailyReminderWorker.KIND_HABIT,
                    hhmm = "12:30",
                    tag = TAG_HABIT_REMINDER,
                )
            } else {
                distinctTimes.forEach { time ->
                    scheduleDaily(
                        wm = wm,
                        uniqueName = "$WORK_HABIT_PREFIX$time",
                        kind = DailyReminderWorker.KIND_HABIT,
                        hhmm = time,
                        targetTime = time,
                        tag = TAG_HABIT_REMINDER,
                    )
                }
            }
        }
    }

    private fun scheduleDaily(
        wm: WorkManager,
        uniqueName: String,
        kind: String,
        hhmm: String,
        targetTime: String = "",
        tag: String? = null,
    ) {
        val delayMs = computeInitialDelayMillis(hhmm)
        val builder = PeriodicWorkRequestBuilder<DailyReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(
                workDataOf(
                    DailyReminderWorker.KEY_KIND to kind,
                    DailyReminderWorker.KEY_TARGET_TIME to targetTime,
                ),
            )
        if (tag != null) {
            builder.addTag(tag)
        }
        wm.enqueueUniquePeriodicWork(uniqueName, ExistingPeriodicWorkPolicy.UPDATE, builder.build())
    }

    fun scheduleFocusCompletion(
        context: Context,
        delaySeconds: Long,
        taskTitle: String,
        totalMinutes: Int,
        modeLabel: String,
        totalSeconds: Int,
        sessionId: String,
        targetEndEpochMillis: Long,
    ) {
        val req = OneTimeWorkRequestBuilder<FocusTimerWorker>()
            .setInitialDelay(delaySeconds.coerceAtLeast(1L), TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    FocusTimerWorker.KEY_TASK_TITLE to taskTitle,
                    FocusTimerWorker.KEY_MINUTES to totalMinutes,
                    FocusTimerWorker.KEY_MODE_LABEL to modeLabel,
                    FocusTimerWorker.KEY_TOTAL_SECONDS to totalSeconds,
                    FocusTimerWorker.KEY_SESSION_ID to sessionId,
                    FocusTimerWorker.KEY_TARGET_END_MS to targetEndEpochMillis,
                ),
            )
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_FOCUS, ExistingWorkPolicy.REPLACE, req)
    }

    fun cancelFocusCompletion(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_FOCUS)
    }

    private fun computeInitialDelayMillis(hhmm: String): Long {
        val parts = hhmm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
        val minute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val now = GregorianCalendar()
        val target = GregorianCalendar().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (target.timeInMillis <= now.timeInMillis) {
            target.add(Calendar.DAY_OF_MONTH, 1)
        }
        return (target.timeInMillis - now.timeInMillis).coerceAtLeast(1_000L)
    }
}
