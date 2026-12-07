package com.yearos.android.ui.viewmodel

import android.app.Application
import android.net.Uri
import android.os.SystemClock
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.yearos.android.YearOsApplication
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.DayNoteEntity
import com.yearos.android.data.local.FocusSessionEntity
import com.yearos.android.data.local.FutureCapsuleEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.HabitLogEntity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.data.local.LifeBalanceEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.data.local.QuarterlyResetEntity
import com.yearos.android.data.local.TaskLogEntity
import com.yearos.android.data.local.VisionItemEntity
import com.yearos.android.data.preferences.FocusTimerPersistedState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.data.repository.YearOsBackupBundle
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.theme.ThemeMode
import com.yearos.android.util.YearOsHaptics
import com.yearos.android.worker.ReminderScheduler
import com.yearos.android.worker.YearOsNotificationHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class YearOsViewModel(
    application: Application,
    private val repository: YearOsRepository,
    private val prefsRepo: UserPreferencesRepository,
) : AndroidViewModel(application) {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _todayIso = MutableStateFlow(CalendarEngine.todayIso())
    private val _statusBanner = MutableStateFlow<Pair<String, Boolean>?>(null)
    private var bannerJob: Job? = null
    private val _isJournalUnlocked = MutableStateFlow(false)
    private val _liveFocusRemainingSeconds = MutableStateFlow<Int?>(null)
    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()

    private inline fun launchSingleFlight(
        key: String,
        crossinline block: suspend () -> Unit,
    ) {
        if (!inFlightKeys.add(key)) return
        viewModelScope.launch {
            try {
                block()
            } finally {
                inFlightKeys.remove(key)
            }
        }
    }

    private data class CoreBundle1(
        val prefs: UserPreferencesSnapshot,
        val goals: List<GoalEntity>,
        val allGoals: List<GoalEntity>,
        val milestones: List<MilestoneEntity>,
        val habits: List<HabitEntity>,
        val habitLogs: List<HabitLogEntity>,
        val tasks: List<DailyTaskEntity>,
    )

    private data class CoreBundle2(
        val taskLogs: List<TaskLogEntity>,
        val focusSessions: List<FocusSessionEntity>,
        val journalEntries: List<JournalEntryEntity>,
        val visionItems: List<VisionItemEntity>,
        val lifeBalanceEntries: List<LifeBalanceEntity>,
        val futureCapsules: List<FutureCapsuleEntity>,
        val quarterlyResets: List<QuarterlyResetEntity>,
        val dayNotes: List<DayNoteEntity>,
    )

    private data class TimerRunSpec(
        val isRunning: Boolean,
        val sessionId: String,
        val targetEndEpochMillis: Long,
        val totalSeconds: Int,
        val modeLabel: String,
        val activeTaskTitle: String,
    )

    private val bundle1Flow = combine(
        prefsRepo.preferencesFlow,
        repository.goals,
        repository.allGoals,
        repository.milestones,
        repository.habits,
        repository.habitLogs,
        repository.tasks,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        CoreBundle1(
            prefs = arr[0] as UserPreferencesSnapshot,
            goals = arr[1] as List<GoalEntity>,
            allGoals = arr[2] as List<GoalEntity>,
            milestones = arr[3] as List<MilestoneEntity>,
            habits = arr[4] as List<HabitEntity>,
            habitLogs = arr[5] as List<HabitLogEntity>,
            tasks = arr[6] as List<DailyTaskEntity>,
        )
    }

    private val bundle2Flow = combine(
        repository.taskLogs,
        repository.focusSessions,
        repository.journalEntries,
        repository.visionItems,
        repository.lifeBalanceEntries,
        repository.futureCapsules,
        repository.quarterlyResets,
        repository.dayNotes,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        CoreBundle2(
            taskLogs = arr[0] as List<TaskLogEntity>,
            focusSessions = arr[1] as List<FocusSessionEntity>,
            journalEntries = arr[2] as List<JournalEntryEntity>,
            visionItems = arr[3] as List<VisionItemEntity>,
            lifeBalanceEntries = arr[4] as List<LifeBalanceEntity>,
            futureCapsules = arr[5] as List<FutureCapsuleEntity>,
            quarterlyResets = arr[6] as List<QuarterlyResetEntity>,
            dayNotes = arr[7] as List<DayNoteEntity>,
        )
    }

    private val effectiveFocusTimerFlow: Flow<FocusTimerPersistedState> = combine(
        prefsRepo.focusTimerFlow,
        _liveFocusRemainingSeconds,
    ) { persisted, liveRemaining ->
        if (persisted.isRunning && liveRemaining != null) {
            persisted.copy(remainingSeconds = liveRemaining.coerceIn(0, persisted.totalSeconds.coerceAtLeast(1)))
        } else {
            persisted
        }
    }

    val uiState: StateFlow<YearOsMainState> = combine(
        bundle1Flow,
        bundle2Flow,
        effectiveFocusTimerFlow,
        _todayIso,
        _statusBanner,
        _isJournalUnlocked,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val b1 = arr[0] as CoreBundle1
        val b2 = arr[1] as CoreBundle2
        val timer = arr[2] as FocusTimerPersistedState
        val today = arr[3] as String
        val banner = arr[4] as Pair<String, Boolean>?
        val unlocked = arr[5] as Boolean
        YearOsMainState(
            isLoading = false,
            todayIso = today,
            currentYear = today.take(4).toIntOrNull() ?: CalendarEngine.currentYear(),
            preferences = b1.prefs,
            goals = b1.goals,
            allGoals = b1.allGoals,
            milestones = b1.milestones,
            habits = b1.habits,
            habitLogs = b1.habitLogs,
            tasks = b1.tasks,
            taskLogs = b2.taskLogs,
            focusSessions = b2.focusSessions,
            journalEntries = b2.journalEntries,
            visionItems = b2.visionItems,
            lifeBalanceEntries = b2.lifeBalanceEntries,
            futureCapsules = b2.futureCapsules,
            quarterlyResets = b2.quarterlyResets,
            dayNotes = b2.dayNotes,
            focusTimer = timer,
            statusBannerMessage = banner?.first,
            statusBannerIsError = banner?.second ?: false,
            isJournalUnlocked = unlocked,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = YearOsMainState(),
    )

    init {
        // Ensure daily reminder schedules stay synchronized on app launch
        viewModelScope.launch {
            runCatching {
                if (prefsRepo.getPreferencesOnce().onboardingCompleted) {
                    syncRemindersFromPrefs()
                }
            }
        }

        // Targeted single-shot midnight watcher (zero idle 1s polling)
        viewModelScope.launch {
            while (isActive) {
                refreshDate()
                delay(millisUntilNextMidnight())
            }
        }

        // In-memory focus timer ticker: runs ONLY while timer is actively running, without 1s DataStore disk writes
        viewModelScope.launch {
            prefsRepo.focusTimerFlow
                .map {
                    TimerRunSpec(
                        isRunning = it.isRunning,
                        sessionId = it.sessionId,
                        targetEndEpochMillis = it.targetEndEpochMillis,
                        totalSeconds = it.totalSeconds,
                        modeLabel = it.modeLabel,
                        activeTaskTitle = it.activeTaskTitle,
                    )
                }
                .distinctUntilChanged()
                .collectLatest { spec ->
                    if (!spec.isRunning || spec.targetEndEpochMillis <= 0L) {
                        _liveFocusRemainingSeconds.value = null
                        return@collectLatest
                    }

                    val initialRemMs = spec.targetEndEpochMillis - System.currentTimeMillis()
                    if (initialRemMs <= 0L) {
                        completeFocusSessionFromTimer(spec)
                        return@collectLatest
                    }

                    val expectedEndRealtimeMs = SystemClock.elapsedRealtime() + initialRemMs
                    while (isActive) {
                        val remainingMs = expectedEndRealtimeMs - SystemClock.elapsedRealtime()
                        val remainingSec = ((remainingMs + 999L) / 1_000L).toInt().coerceAtLeast(0)
                        _liveFocusRemainingSeconds.value = remainingSec
                        if (remainingMs <= 0L) {
                            completeFocusSessionFromTimer(spec)
                            break
                        }
                        delay(1_000L)
                    }
                }
        }
    }

    fun refreshDate() {
        val nowIso = CalendarEngine.todayIso()
        if (_todayIso.value != nowIso) {
            _todayIso.value = nowIso
        }
    }

    private fun millisUntilNextMidnight(): Long {
        val now = System.currentTimeMillis()
        val nextMidnight = GregorianCalendar().apply {
            timeInMillis = now
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 250)
        }
        return (nextMidnight.timeInMillis - now).coerceAtLeast(1_000L)
    }

    private suspend fun completeFocusSessionFromTimer(spec: TimerRunSpec) {
        val mins = (spec.totalSeconds / 60).coerceAtLeast(1)
        val effectiveSessionId = spec.sessionId.ifBlank { "legacy_${spec.targetEndEpochMillis}" }
        val logged = repository.completeFocusTimerSession(
            sessionId = effectiveSessionId,
            taskTitle = spec.activeTaskTitle,
            durationMinutes = mins,
            modeLabel = spec.modeLabel,
            totalSeconds = spec.totalSeconds,
            completedAtEpochMillis = spec.targetEndEpochMillis,
        )
        _liveFocusRemainingSeconds.value = null
        if (logged) {
            val isBreak = spec.modeLabel.equals("Break", ignoreCase = true)
            val taskLabel = spec.activeTaskTitle.ifBlank { "Deep Focus" }
            YearOsHaptics.celebrate(getApplication())
            runCatching {
                YearOsNotificationHelper.showNotification(
                    context = getApplication(),
                    channelId = YearOsNotificationHelper.CHANNEL_DEEP_FOCUS,
                    notificationId = 2001,
                    title = if (isBreak) "Break complete" else "Focus session complete",
                    body = if (isBreak) {
                        "$mins min break finished. Ready when you are."
                    } else {
                        "$mins min completed on \"$taskLabel\". Step away and take a breath."
                    },
                    destination = YearOsNotificationHelper.DEST_FOCUS,
                    actionLabel = if (isBreak) "Start focus" else "Open Focus",
                    isHighPriority = true,
                )
            }
            showBanner(if (isBreak) "$mins min Break complete" else "$mins min ${spec.modeLabel} session logged")
        }
    }

    fun showBanner(message: String, isError: Boolean = false) {
        bannerJob?.cancel()
        _statusBanner.value = message to isError
        bannerJob = viewModelScope.launch {
            delay(3_500L)
            if (_statusBanner.value?.first == message) {
                _statusBanner.value = null
            }
        }
    }

    fun dismissBanner() {
        bannerJob?.cancel()
        _statusBanner.value = null
    }

    fun setJournalUnlocked(unlocked: Boolean) {
        _isJournalUnlocked.value = unlocked
    }

    fun toggleThemeQuickly(currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        setThemeMode(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { prefsRepo.setThemeMode(mode) }
    }

    fun markNotificationPromptShown() {
        viewModelScope.launch { prefsRepo.markNotificationPromptShown() }
    }

    private fun mapPriorityToGoalCategory(priority: String?): String = when {
        priority.isNullOrBlank() -> "Growth"
        priority.contains("Health", ignoreCase = true) -> "Health"
        priority.contains("Career", ignoreCase = true) -> "Career"
        priority.contains("Finance", ignoreCase = true) -> "Finance"
        priority.contains("Relationship", ignoreCase = true) -> "Relationships"
        else -> "Growth"
    }

    fun completeOnboarding(
        userName: String,
        priorities: List<String>,
        firstGoalTitle: String,
        firstHabitTitle: String,
    ) {
        launchSingleFlight("onboarding") {
            prefsRepo.saveOnboarding(userName, priorities)
            val year = CalendarEngine.currentYear()
            val goalId = if (firstGoalTitle.isNotBlank()) {
                repository.saveGoal(
                    GoalEntity(
                        title = firstGoalTitle.trim(),
                        category = mapPriorityToGoalCategory(priorities.firstOrNull()),
                        targetYear = year,
                        dueDateIso = "$year-12-31",
                        whyNote = "Started during $year YearOS setup",
                    ),
                )
            } else {
                null
            }
            if (firstHabitTitle.isNotBlank()) {
                repository.saveHabit(
                    HabitEntity(
                        title = firstHabitTitle.trim(),
                        timeOfDay = "Morning",
                        reminderTime = "07:30",
                        linkedGoalId = goalId,
                    ),
                )
            }
            syncRemindersFromPrefs()
        }
    }

    fun updateProfile(userName: String, priorities: List<String>) {
        launchSingleFlight("update_profile") {
            prefsRepo.updateProfile(userName, priorities)
            showBanner("Profile saved")
        }
    }

    // Goals & Milestones
    fun observeGoal(goalId: Long): Flow<GoalEntity?> = repository.observeGoal(goalId)
    fun observeMilestonesForGoal(goalId: Long): Flow<List<MilestoneEntity>> =
        repository.observeMilestonesForGoal(goalId)

    fun saveGoal(
        id: Long = 0L,
        title: String,
        category: String,
        dueDateIso: String,
        whyNote: String,
        onSaved: (Long) -> Unit = {},
    ) {
        launchSingleFlight("save_goal_$id") {
            val year = dueDateIso.take(4).toIntOrNull() ?: CalendarEngine.currentYear()
            val existing = uiState.value.allGoals.firstOrNull { it.id == id }
            val savedId = repository.saveGoal(
                GoalEntity(
                    id = id,
                    title = title.trim(),
                    category = category,
                    targetYear = year,
                    dueDateIso = dueDateIso.trim(),
                    whyNote = whyNote.trim(),
                    isCompleted = existing?.isCompleted ?: false,
                    completedDateIso = existing?.completedDateIso,
                    isArchived = existing?.isArchived ?: false,
                    createdAtMillis = existing?.createdAtMillis ?: System.currentTimeMillis(),
                ),
            )
            showBanner(if (id == 0L) "Goal created" else "Goal updated")
            onSaved(savedId)
        }
    }

    fun archiveGoal(goal: GoalEntity, onDone: () -> Unit = {}) {
        launchSingleFlight("archive_goal_${goal.id}") {
            repository.archiveGoal(goal)
            showBanner("Goal archived")
            onDone()
        }
    }

    fun unarchiveGoal(goal: GoalEntity, onDone: () -> Unit = {}) {
        launchSingleFlight("unarchive_goal_${goal.id}") {
            repository.unarchiveGoal(goal)
            showBanner("Goal restored to active list")
            onDone()
        }
    }

    fun deleteGoal(goal: GoalEntity, onDone: () -> Unit = {}) {
        launchSingleFlight("delete_goal_${goal.id}") {
            repository.deleteGoal(goal.id)
            showBanner("Goal deleted")
            onDone()
        }
    }

    fun toggleGoalComplete(goal: GoalEntity) {
        viewModelScope.launch {
            val next = !goal.isCompleted
            repository.updateGoal(
                goal.copy(
                    isCompleted = next,
                    completedDateIso = if (next) CalendarEngine.todayIso() else null,
                ),
            )
        }
    }

    fun addMilestone(goalId: Long, title: String, dueDateIso: String) {
        launchSingleFlight("add_milestone_$goalId") {
            val order = uiState.value.milestones.count { it.goalId == goalId }
            repository.saveMilestone(
                MilestoneEntity(
                    goalId = goalId,
                    title = title.trim(),
                    dueDateIso = dueDateIso.trim(),
                    sortOrder = order,
                ),
            )
            showBanner("Milestone added")
        }
    }

    fun toggleMilestone(milestone: MilestoneEntity) {
        viewModelScope.launch { repository.toggleMilestone(milestone) }
    }

    fun deleteMilestone(milestone: MilestoneEntity) {
        viewModelScope.launch { repository.deleteMilestone(milestone) }
    }

    // Habits
    fun toggleHabitForDate(habitId: Long, dateIso: String = uiState.value.todayIso) {
        viewModelScope.launch { repository.toggleHabitForDate(habitId, dateIso) }
    }

    suspend fun getHabitOnce(habitId: Long): HabitEntity? = repository.getHabitOnce(habitId)

    fun saveHabit(habit: HabitEntity, onDone: () -> Unit = {}) {
        launchSingleFlight("save_habit_${habit.id}") {
            repository.saveHabit(habit)
            syncRemindersFromPrefs()
            showBanner("Habit saved")
            onDone()
        }
    }

    fun deleteHabit(habitId: Long, onDone: () -> Unit = {}) {
        launchSingleFlight("delete_habit_$habitId") {
            repository.deleteHabit(habitId)
            syncRemindersFromPrefs()
            showBanner("Habit removed")
            onDone()
        }
    }

    // Tasks
    suspend fun getTaskOnce(taskId: Long): DailyTaskEntity? = repository.getTaskOnce(taskId)

    fun saveTask(task: DailyTaskEntity, onDone: () -> Unit = {}) {
        launchSingleFlight("save_task_${task.id}") {
            repository.saveTask(task)
            showBanner("Task saved to timeline")
            onDone()
        }
    }

    fun toggleTask(task: DailyTaskEntity, dateIso: String = uiState.value.todayIso) {
        viewModelScope.launch { repository.toggleTask(task, dateIso) }
    }

    fun deleteTask(taskId: Long, onDone: () -> Unit = {}) {
        launchSingleFlight("delete_task_$taskId") {
            repository.deleteTask(taskId)
            showBanner("Task deleted")
            onDone()
        }
    }

    fun saveQuickNote(dateIso: String, note: String) {
        viewModelScope.launch { repository.saveQuickNote(dateIso, note) }
    }

    fun saveDailyReflection(dateIso: String, reflection: String) {
        viewModelScope.launch {
            repository.saveDailyReflection(dateIso, reflection)
            showBanner("Daily reflection saved")
        }
    }

    fun toggleRestDay(dateIso: String) {
        viewModelScope.launch {
            repository.toggleRestDay(dateIso)
            showBanner("Day status updated")
        }
    }

    // Focus Timer
    fun selectFocusPreset(modeLabel: String, minutes: Int) {
        viewModelScope.launch {
            ReminderScheduler.cancelFocusCompletion(getApplication())
            _liveFocusRemainingSeconds.value = null
            val seconds = minutes * 60
            prefsRepo.saveFocusTimerState(
                uiState.value.focusTimer.copy(
                    modeLabel = modeLabel,
                    totalSeconds = seconds,
                    remainingSeconds = seconds,
                    isRunning = false,
                    targetEndEpochMillis = 0L,
                    sessionId = "",
                ),
            )
        }
    }

    fun updateFocusTaskTitle(title: String) {
        viewModelScope.launch {
            prefsRepo.saveFocusTimerState(uiState.value.focusTimer.copy(activeTaskTitle = title))
        }
    }

    fun toggleFocusStartPause() {
        viewModelScope.launch {
            val current = uiState.value.focusTimer
            if (current.isRunning) {
                val remaining = (_liveFocusRemainingSeconds.value
                    ?: if (current.targetEndEpochMillis > 0L) {
                        ((current.targetEndEpochMillis - System.currentTimeMillis()) / 1_000L).toInt()
                    } else {
                        current.remainingSeconds
                    }).coerceIn(1, current.totalSeconds.coerceAtLeast(1))
                ReminderScheduler.cancelFocusCompletion(getApplication())
                _liveFocusRemainingSeconds.value = null
                prefsRepo.saveFocusTimerState(
                    current.copy(
                        isRunning = false,
                        remainingSeconds = remaining,
                        targetEndEpochMillis = 0L,
                        sessionId = "",
                    ),
                )
            } else {
                val rem = current.remainingSeconds.coerceAtLeast(1)
                val targetEnd = System.currentTimeMillis() + (rem * 1_000L)
                val sessionId = UUID.randomUUID().toString()
                val totalMinutes = (current.totalSeconds / 60).coerceAtLeast(1)
                ReminderScheduler.scheduleFocusCompletion(
                    context = getApplication(),
                    delaySeconds = rem.toLong(),
                    taskTitle = current.activeTaskTitle.ifBlank { "Deep Focus" },
                    totalMinutes = totalMinutes,
                    modeLabel = current.modeLabel,
                    totalSeconds = current.totalSeconds,
                    sessionId = sessionId,
                    targetEndEpochMillis = targetEnd,
                )
                prefsRepo.saveFocusTimerState(
                    current.copy(
                        isRunning = true,
                        remainingSeconds = rem,
                        targetEndEpochMillis = targetEnd,
                        sessionId = sessionId,
                    ),
                )
            }
        }
    }

    fun resetFocusTimer() {
        viewModelScope.launch {
            ReminderScheduler.cancelFocusCompletion(getApplication())
            _liveFocusRemainingSeconds.value = null
            val current = uiState.value.focusTimer
            prefsRepo.saveFocusTimerState(
                current.copy(
                    isRunning = false,
                    remainingSeconds = current.totalSeconds,
                    targetEndEpochMillis = 0L,
                    sessionId = "",
                ),
            )
        }
    }

    // Journal
    fun saveJournalEntry(
        mood: String,
        promptText: String,
        content: String,
        gratitudeNote: String,
    ) {
        launchSingleFlight("save_journal") {
            repository.saveJournalEntry(
                JournalEntryEntity(
                    dateIso = CalendarEngine.todayIso(),
                    mood = mood,
                    promptText = promptText,
                    content = content.trim(),
                    gratitudeNote = gratitudeNote.trim(),
                ),
            )
            showBanner("Journal entry saved")
        }
    }

    fun deleteJournalEntry(id: Long) {
        launchSingleFlight("delete_journal_$id") {
            repository.deleteJournalEntry(id)
            showBanner("Entry removed")
        }
    }

    // Vision Board
    fun saveVisionItem(
        title: String,
        subtitle: String,
        quoteText: String,
        imageUri: String,
        targetDateIso: String,
        linkedGoalId: Long?,
        targetYear: Int,
    ) {
        launchSingleFlight("save_vision") {
            repository.saveVisionItem(
                VisionItemEntity(
                    title = title.trim(),
                    subtitle = subtitle.trim(),
                    quoteText = quoteText.trim(),
                    imageUri = imageUri,
                    targetDateIso = targetDateIso.trim(),
                    linkedGoalId = linkedGoalId,
                    targetYear = targetYear,
                ),
            )
            showBanner("Added to Vision Board")
        }
    }

    fun updateVisionItemImage(item: VisionItemEntity, newImageUri: String) {
        launchSingleFlight("update_vision_image_${item.id}") {
            repository.updateVisionItemImage(item, newImageUri)
            showBanner("Vision photo updated")
        }
    }

    fun deleteVisionItem(id: Long) {
        launchSingleFlight("delete_vision_$id") {
            repository.deleteVisionItem(id)
            showBanner("Vision item removed")
        }
    }

    // Life Balance
    fun saveLifeBalance(
        health: Int,
        career: Int,
        finances: Int,
        relationships: Int,
        personalGrowth: Int,
        mentalWellbeing: Int,
        recreation: Int,
    ) {
        launchSingleFlight("save_life_balance") {
            repository.saveLifeBalance(
                LifeBalanceEntity(
                    dateIso = CalendarEngine.todayIso(),
                    health = health,
                    career = career,
                    finances = finances,
                    relationships = relationships,
                    personalGrowth = personalGrowth,
                    mentalWellbeing = mentalWellbeing,
                    recreation = recreation,
                ),
            )
            showBanner("Life Balance check-in saved")
        }
    }

    // Future Self Capsules
    fun saveCapsule(
        title: String,
        letterBody: String,
        promise: String,
        unlockDateIso: String,
    ) {
        launchSingleFlight("save_capsule") {
            repository.saveCapsule(
                FutureCapsuleEntity(
                    title = title.trim(),
                    letterBody = letterBody.trim(),
                    promise = promise.trim(),
                    writtenDateIso = CalendarEngine.todayIso(),
                    unlockDateIso = unlockDateIso.trim(),
                ),
            )
            showBanner("Time capsule sealed")
        }
    }

    fun openCapsule(capsule: FutureCapsuleEntity) {
        viewModelScope.launch { repository.markCapsuleOpened(capsule) }
    }

    fun deleteCapsule(capsuleId: Long) {
        launchSingleFlight("delete_capsule_$capsuleId") {
            repository.deleteCapsule(capsuleId)
            showBanner("Capsule removed")
        }
    }

    // 90-Day Reset
    fun saveQuarterlyReset(
        quarterKey: String,
        winsNote: String,
        letGoNote: String,
        pillars: List<String>,
    ) {
        launchSingleFlight("save_reset_$quarterKey") {
            repository.saveQuarterlyReset(
                QuarterlyResetEntity(
                    quarterKey = quarterKey,
                    winsNote = winsNote.trim(),
                    letGoNote = letGoNote.trim(),
                    pillarTitlesCsv = pillars.joinToString("|"),
                ),
            )
            showBanner("$quarterKey plan locked")
        }
    }

    // Comeback Mode
    fun activateComebackRestart(
        selectedMicroSteps: List<String>,
        enableSoftRamp: Boolean,
    ) {
        launchSingleFlight("comeback_restart") {
            val today = CalendarEngine.todayIso()
            val existingTodayTitles = repository.getAllTasksOnce()
                .filter { CalendarEngine.isTaskScheduledForDate(it, today) }
                .map { it.title.trim().lowercase() }
                .toMutableSet()
            var addedCount = 0
            selectedMicroSteps.forEach { rawStep ->
                val cleanTitle = rawStep.trim()
                val key = cleanTitle.lowercase()
                if (cleanTitle.isNotEmpty() && existingTodayTitles.add(key)) {
                    repository.saveTask(
                        DailyTaskEntity(
                            title = cleanTitle,
                            dateIso = today,
                            isTopPriority = true,
                            durationMinutes = 10,
                        ),
                    )
                    addedCount++
                }
            }
            if (enableSoftRamp) {
                val rampEnd = CalendarEngine.addDays(today, 3)
                prefsRepo.setComebackSoftRampUntil(rampEnd)
            }
            showBanner(
                if (addedCount > 0) "Gentle restart ready" else "Micro-steps already scheduled for today",
            )
        }
    }

    // Notifications & Privacy
    fun updateNotificationPrefs(
        morningBriefEnabled: Boolean,
        morningBriefTime: String,
        habitRemindersEnabled: Boolean,
        eveningReflectionEnabled: Boolean,
        eveningReflectionTime: String,
        silenceDuringFocus: Boolean,
    ) {
        launchSingleFlight("update_notification_prefs") {
            prefsRepo.updateNotificationPreferences(
                morningBriefEnabled = morningBriefEnabled,
                morningBriefTime = morningBriefTime,
                habitRemindersEnabled = habitRemindersEnabled,
                eveningReflectionEnabled = eveningReflectionEnabled,
                eveningReflectionTime = eveningReflectionTime,
                silenceDuringFocus = silenceDuringFocus,
            )
            val habitTimes = repository.getActiveHabitsOnce().map { it.reminderTime }
            ReminderScheduler.syncDailyReminders(
                context = getApplication(),
                morningEnabled = morningBriefEnabled,
                morningTime = morningBriefTime,
                habitEnabled = habitRemindersEnabled,
                eveningEnabled = eveningReflectionEnabled,
                eveningTime = eveningReflectionTime,
                habitReminderTimes = habitTimes,
            )
            showBanner("Reminder schedule updated")
        }
    }

    fun syncRemindersNow() {
        viewModelScope.launch {
            runCatching { syncRemindersFromPrefs() }
        }
    }

    private suspend fun syncRemindersFromPrefs() {
        val prefs = prefsRepo.getPreferencesOnce()
        val habitTimes = repository.getActiveHabitsOnce().map { it.reminderTime }
        ReminderScheduler.syncDailyReminders(
            context = getApplication(),
            morningEnabled = prefs.morningBriefEnabled,
            morningTime = prefs.morningBriefTime,
            habitEnabled = prefs.habitRemindersEnabled,
            eveningEnabled = prefs.eveningReflectionEnabled,
            eveningTime = prefs.eveningReflectionTime,
            habitReminderTimes = habitTimes,
        )
    }

    fun setBiometricLock(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setBiometricLock(enabled)
            if (!enabled) _isJournalUnlocked.value = true
            showBanner(if (enabled) "Device lock enabled for journal" else "Device lock disabled")
        }
    }

    fun exportJsonToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val bundle = repository.exportBackupBundle()
                val text = json.encodeToString(bundle)
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(text.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
            }.onSuccess {
                showBanner("Local JSON backup saved")
            }.onFailure {
                showBanner("Backup failed: ${it.localizedMessage}", isError = true)
            }
        }
    }

    fun exportMarkdownToUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                val markdown = repository.exportMarkdownReport()
                withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(markdown.toByteArray(Charsets.UTF_8))
                    } ?: error("Unable to open output stream")
                }
            }.onSuccess {
                showBanner("Markdown archive exported")
            }.onFailure {
                showBanner("Export failed: ${it.localizedMessage}", isError = true)
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) {
        launchSingleFlight("restore_backup") {
            runCatching {
                val raw = withContext(Dispatchers.IO) {
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        input.bufferedReader(Charsets.UTF_8).readText()
                    } ?: error("Unable to read backup file")
                }
                val bundle = json.decodeFromString<YearOsBackupBundle>(raw)
                repository.restoreFromBackup(bundle)
                _liveFocusRemainingSeconds.value = null
                _isJournalUnlocked.value = false
                syncRemindersFromPrefs()
            }.onSuccess {
                showBanner("Backup restored locally")
            }.onFailure {
                showBanner("Invalid backup file: ${it.localizedMessage}", isError = true)
            }
        }
    }

    fun deleteAllLocalData(onCleared: () -> Unit = {}) {
        launchSingleFlight("delete_all") {
            ReminderScheduler.cancelFocusCompletion(getApplication())
            ReminderScheduler.syncDailyReminders(
                context = getApplication(),
                morningEnabled = false,
                morningTime = "07:30",
                habitEnabled = false,
                eveningEnabled = false,
                eveningTime = "21:00",
            )
            _liveFocusRemainingSeconds.value = null
            _isJournalUnlocked.value = false
            repository.deleteAllLocalData()
            showBanner("All local data erased")
            onCleared()
        }
    }

    class Factory(private val app: YearOsApplication) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return YearOsViewModel(app, app.repository, app.preferencesRepository) as T
        }
    }
}
