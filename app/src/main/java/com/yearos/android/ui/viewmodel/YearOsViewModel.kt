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
import com.yearos.android.data.preferences.FutureCapsuleDraftState
import com.yearos.android.data.preferences.JournalDraftState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.data.repository.BackupIoException
import com.yearos.android.data.repository.BackupSizeExceededException
import com.yearos.android.data.repository.BackupUnsupportedVersionException
import com.yearos.android.data.repository.BackupValidationException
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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayOutputStream
import java.io.IOException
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
    private val _pendingBackupPreview = MutableStateFlow<BackupPreviewState?>(null)
    private val _isRestoringBackup = MutableStateFlow(false)
    private val _undoAction = MutableStateFlow<UndoActionState?>(null)
    private var undoJob: Job? = null
    private var pendingUndoRestore: (suspend () -> Unit)? = null

    private val inFlightKeys = ConcurrentHashMap.newKeySet<String>()
    private val toggleMutexes = ConcurrentHashMap<String, Mutex>()

    private inline fun launchSingleFlight(
        key: String,
        crossinline onFailure: (Throwable) -> Unit = {},
        crossinline block: suspend () -> Unit,
    ) {
        if (!inFlightKeys.add(key)) return
        viewModelScope.launch {
            try {
                block()
            } catch (t: Throwable) {
                onFailure(t)
                showBanner(t.localizedMessage ?: "Action could not be completed", isError = true)
            } finally {
                inFlightKeys.remove(key)
            }
        }
    }

    private fun launchSerialized(key: String, block: suspend () -> Unit) {
        viewModelScope.launch {
            val mutex = toggleMutexes.computeIfAbsent(key) { Mutex() }
            mutex.withLock {
                runCatching { block() }
                    .onFailure { err ->
                        showBanner(err.localizedMessage ?: "Unable to update item", isError = true)
                    }
            }
        }
    }

    private data class CoreBundle1(
        val prefs: UserPreferencesSnapshot,
        val goals: List<GoalEntity>,
        val allGoals: List<GoalEntity>,
        val milestones: List<MilestoneEntity>,
        val habits: List<HabitEntity>,
        val allHabits: List<HabitEntity>,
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

    private data class DraftBundle(
        val journalDraft: JournalDraftState,
        val capsuleDraft: FutureCapsuleDraftState,
        val resetDrafts: Map<String, QuarterlyResetDraft>,
        val plannerNotes: Map<String, String>,
    )

    private data class UiOverlayBundle(
        val todayIso: String,
        val banner: Pair<String, Boolean>?,
        val journalUnlocked: Boolean,
        val backupPreview: BackupPreviewState?,
        val isRestoringBackup: Boolean,
        val undoAction: UndoActionState?,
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
        repository.allHabits,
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
            allHabits = arr[5] as List<HabitEntity>,
            habitLogs = arr[6] as List<HabitLogEntity>,
            tasks = arr[7] as List<DailyTaskEntity>,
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

    private val draftBundleFlow = combine(
        prefsRepo.journalDraftFlow,
        prefsRepo.capsuleDraftFlow,
        prefsRepo.resetDraftsJsonFlow,
        prefsRepo.plannerNotesJsonFlow,
    ) { journalDraft, capsuleDraft, resetJson, plannerNotesJson ->
        val resetDrafts = if (resetJson.isBlank()) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, QuarterlyResetDraft>>(resetJson) }
                .getOrDefault(emptyMap())
        }
        val plannerNotes = if (plannerNotesJson.isBlank()) {
            emptyMap()
        } else {
            runCatching { json.decodeFromString<Map<String, String>>(plannerNotesJson) }
                .getOrDefault(emptyMap())
        }
        DraftBundle(
            journalDraft = journalDraft,
            capsuleDraft = capsuleDraft,
            resetDrafts = resetDrafts,
            plannerNotes = plannerNotes,
        )
    }

    private val overlayBundleFlow = combine(
        _todayIso,
        _statusBanner,
        _isJournalUnlocked,
        _pendingBackupPreview,
        _isRestoringBackup,
        _undoAction,
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        UiOverlayBundle(
            todayIso = arr[0] as String,
            banner = arr[1] as Pair<String, Boolean>?,
            journalUnlocked = arr[2] as Boolean,
            backupPreview = arr[3] as BackupPreviewState?,
            isRestoringBackup = arr[4] as Boolean,
            undoAction = arr[5] as UndoActionState?,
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
        draftBundleFlow,
        overlayBundleFlow,
    ) { b1, b2, timer, drafts, overlay ->
        YearOsMainState(
            isLoading = false,
            todayIso = overlay.todayIso,
            currentYear = overlay.todayIso.take(4).toIntOrNull() ?: CalendarEngine.currentYear(),
            preferences = b1.prefs,
            goals = b1.goals,
            allGoals = b1.allGoals,
            milestones = b1.milestones,
            habits = b1.habits,
            allHabits = b1.allHabits,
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
            statusBannerMessage = overlay.banner?.first,
            statusBannerIsError = overlay.banner?.second ?: false,
            isJournalUnlocked = overlay.journalUnlocked,
            journalDraft = drafts.journalDraft,
            capsuleDraft = drafts.capsuleDraft,
            resetDrafts = drafts.resetDrafts,
            plannerQuickNoteDrafts = drafts.plannerNotes,
            pendingBackupPreview = overlay.backupPreview,
            isRestoringBackup = overlay.isRestoringBackup,
            undoAction = overlay.undoAction,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = YearOsMainState(),
    )

    init {
        viewModelScope.launch {
            runCatching {
                if (prefsRepo.getPreferencesOnce().onboardingCompleted) {
                    syncRemindersFromPrefs()
                }
            }
        }

        viewModelScope.launch {
            while (isActive) {
                refreshDate()
                delay(millisUntilNextMidnight())
            }
        }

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
        val logged = runCatching {
            repository.completeFocusTimerSession(
                sessionId = effectiveSessionId,
                taskTitle = spec.activeTaskTitle,
                durationMinutes = mins,
                modeLabel = spec.modeLabel,
                totalSeconds = spec.totalSeconds,
                completedAtEpochMillis = spec.targetEndEpochMillis,
            )
        }.onFailure {
            showBanner("Unable to log focus session: ${it.localizedMessage}", isError = true)
        }.getOrDefault(false)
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

    private fun registerUndo(message: String, action: suspend () -> Unit) {
        undoJob?.cancel()
        val id = UUID.randomUUID().toString()
        pendingUndoRestore = action
        _undoAction.value = UndoActionState(id = id, message = message)
        undoJob = viewModelScope.launch {
            delay(6_000L)
            if (_undoAction.value?.id == id) {
                _undoAction.value = null
                pendingUndoRestore = null
            }
        }
    }

    fun performUndo() {
        val restore = pendingUndoRestore ?: return
        undoJob?.cancel()
        _undoAction.value = null
        pendingUndoRestore = null
        launchSingleFlight("undo_action") {
            restore()
            showBanner("Restored")
        }
    }

    fun dismissUndo() {
        undoJob?.cancel()
        _undoAction.value = null
        pendingUndoRestore = null
    }

    fun setJournalUnlocked(unlocked: Boolean) {
        _isJournalUnlocked.value = unlocked
    }

    fun toggleThemeQuickly(currentlyDark: Boolean) {
        val next = if (currentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
        setThemeMode(next)
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            runCatching { prefsRepo.setThemeMode(mode) }
                .onFailure { showBanner("Unable to update theme", isError = true) }
        }
    }

    fun markNotificationPromptShown() {
        viewModelScope.launch {
            runCatching { prefsRepo.markNotificationPromptShown() }
        }
    }

    fun setCoachMarksCompleted(completed: Boolean) {
        viewModelScope.launch {
            runCatching { prefsRepo.setCoachMarksCompleted(completed) }
        }
    }

    fun updateJournalDraft(mood: String, promptIndex: Int, content: String, gratitude: String) {
        viewModelScope.launch {
            runCatching {
                prefsRepo.saveJournalDraft(
                    JournalDraftState(
                        mood = mood,
                        promptIndex = promptIndex,
                        content = content,
                        gratitude = gratitude,
                    ),
                )
            }
        }
    }

    fun updateCapsuleDraft(title: String, letterBody: String, promise: String, unlockDateIso: String) {
        viewModelScope.launch {
            runCatching {
                prefsRepo.saveCapsuleDraft(
                    FutureCapsuleDraftState(
                        title = title,
                        letterBody = letterBody,
                        promise = promise,
                        unlockDateIso = unlockDateIso,
                    ),
                )
            }
        }
    }

    fun updateResetDraft(quarterKey: String, winsNote: String, letGoNote: String, pillars: List<String>) {
        viewModelScope.launch {
            runCatching {
                val updated = uiState.value.resetDrafts.toMutableMap()
                updated[quarterKey] = QuarterlyResetDraft(
                    winsNote = winsNote,
                    letGoNote = letGoNote,
                    pillars = pillars,
                )
                prefsRepo.saveResetDraftsJson(json.encodeToString(updated))
            }
        }
    }

    fun updatePlannerQuickNoteDraft(dateIso: String, note: String) {
        viewModelScope.launch {
            runCatching {
                val updated = uiState.value.plannerQuickNoteDrafts.toMutableMap()
                if (note.isEmpty()) {
                    updated.remove(dateIso)
                } else {
                    updated[dateIso] = note
                }
                prefsRepo.savePlannerNotesJson(json.encodeToString(updated))
            }
        }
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
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "onboarding",
            onFailure = { onResult(false, it.localizedMessage) },
        ) {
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
                        startDateIso = CalendarEngine.todayIso(),
                    ),
                )
            }
            runCatching { syncRemindersFromPrefs() }
            onResult(true, null)
        }
    }

    fun updateProfile(
        userName: String,
        priorities: List<String>,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "update_profile",
            onFailure = { onResult(false, it.localizedMessage) },
        ) {
            prefsRepo.updateProfile(userName, priorities)
            showBanner("Profile saved")
            onResult(true, null)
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
        onResult: (Boolean, Long, String?) -> Unit = { _, _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_goal_$id",
            onFailure = { onResult(false, 0L, it.localizedMessage) },
        ) {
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
            onResult(true, savedId, null)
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
        launchSerialized("goal_complete_${goal.id}") {
            val next = !goal.isCompleted
            repository.updateGoal(
                goal.copy(
                    isCompleted = next,
                    completedDateIso = if (next) CalendarEngine.todayIso() else null,
                ),
            )
        }
    }

    fun addMilestone(
        goalId: Long,
        title: String,
        dueDateIso: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "add_milestone_$goalId",
            onFailure = { onResult(false, it.localizedMessage) },
        ) {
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
            onResult(true, null)
        }
    }

    fun toggleMilestone(milestone: MilestoneEntity) {
        launchSerialized("milestone_${milestone.id}") {
            repository.toggleMilestone(milestone)
        }
    }

    fun deleteMilestone(milestone: MilestoneEntity) {
        launchSerialized("delete_milestone_${milestone.id}") {
            repository.deleteMilestone(milestone)
            registerUndo("Milestone \"${milestone.title}\" removed") {
                repository.restoreMilestone(milestone)
            }
        }
    }

    // Habits
    fun toggleHabitForDate(habitId: Long, dateIso: String = uiState.value.todayIso) {
        launchSerialized("habit_${habitId}_$dateIso") {
            repository.toggleHabitForDate(habitId, dateIso)
        }
    }

    fun setHabitActive(habit: HabitEntity, isActive: Boolean) {
        launchSerialized("habit_active_${habit.id}") {
            repository.setHabitActive(habit, isActive)
            runCatching { syncRemindersFromPrefs() }
                .onFailure {
                    showBanner(
                        if (isActive) "Habit resumed, but reminder sync failed" else "Habit paused",
                        isError = isActive,
                    )
                    return@launchSerialized
                }
            showBanner(if (isActive) "Habit resumed" else "Habit paused")
        }
    }

    suspend fun getHabitOnce(habitId: Long): HabitEntity? = repository.getHabitOnce(habitId)

    fun saveHabit(
        habit: HabitEntity,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        launchSingleFlight(
            key = "save_habit_${habit.id}",
            onFailure = { onError(it.localizedMessage ?: "Failed to save habit") },
        ) {
            val normalizedHabit = if (habit.id == 0L && habit.startDateIso.isBlank()) {
                habit.copy(startDateIso = CalendarEngine.todayIso())
            } else {
                habit
            }
            repository.saveHabit(normalizedHabit)
            val syncResult = runCatching { syncRemindersFromPrefs() }
            if (syncResult.isSuccess) {
                showBanner("Habit saved")
            } else {
                showBanner("Habit saved, but reminder scheduling failed. Retry in Notifications.", isError = true)
            }
            onDone()
        }
    }

    fun deleteHabit(habitId: Long, onDone: () -> Unit = {}) {
        launchSingleFlight("delete_habit_$habitId") {
            repository.deleteHabit(habitId)
            runCatching { syncRemindersFromPrefs() }
            showBanner("Habit removed")
            onDone()
        }
    }

    // Tasks
    suspend fun getTaskOnce(taskId: Long): DailyTaskEntity? = repository.getTaskOnce(taskId)

    fun saveTask(
        task: DailyTaskEntity,
        onDone: () -> Unit = {},
        onError: (String) -> Unit = {},
    ) {
        launchSingleFlight(
            key = "save_task_${task.id}",
            onFailure = { onError(it.localizedMessage ?: "Failed to save task") },
        ) {
            repository.saveTask(task)
            showBanner("Task saved to timeline")
            onDone()
        }
    }

    fun toggleTask(task: DailyTaskEntity, dateIso: String = uiState.value.todayIso) {
        launchSerialized("task_${task.id}_$dateIso") {
            repository.toggleTask(task, dateIso)
        }
    }

    fun deleteTask(taskId: Long, onDone: () -> Unit = {}) {
        launchSingleFlight("delete_task_$taskId") {
            val existing = repository.getTaskOnce(taskId)
            repository.deleteTask(taskId)
            if (existing != null && existing.recurrence == "None") {
                registerUndo("Task \"${existing.title}\" deleted") {
                    repository.saveTask(existing)
                }
            } else {
                showBanner("Task deleted")
            }
            onDone()
        }
    }

    fun saveQuickNote(
        dateIso: String,
        note: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_quick_note_$dateIso",
            onFailure = { onResult(false, it.localizedMessage) },
        ) {
            repository.saveQuickNote(dateIso, note)
            updatePlannerQuickNoteDraft(dateIso, "")
            showBanner("Quick note saved")
            onResult(true, null)
        }
    }

    fun saveDailyReflection(
        dateIso: String,
        reflection: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_reflection_$dateIso",
            onFailure = { onResult(false, it.localizedMessage) },
        ) {
            repository.saveDailyReflection(dateIso, reflection)
            showBanner(if (reflection.isBlank()) "Daily reflection cleared" else "Daily reflection saved")
            onResult(true, null)
        }
    }

    fun toggleRestDay(dateIso: String) {
        launchSerialized("rest_day_$dateIso") {
            repository.toggleRestDay(dateIso)
            showBanner("Day status updated")
        }
    }

    // Focus Timer
    fun selectFocusPreset(modeLabel: String, minutes: Int) {
        viewModelScope.launch {
            runCatching {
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
            }.onFailure { showBanner("Unable to switch focus preset", isError = true) }
        }
    }

    fun updateFocusTaskTitle(title: String) {
        viewModelScope.launch {
            runCatching {
                prefsRepo.saveFocusTimerState(uiState.value.focusTimer.copy(activeTaskTitle = title))
            }
        }
    }

    fun toggleFocusStartPause() {
        viewModelScope.launch {
            runCatching {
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
            }.onFailure { showBanner("Timer error: ${it.localizedMessage}", isError = true) }
        }
    }

    fun resetFocusTimer() {
        viewModelScope.launch {
            runCatching {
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
    }

    // Journal
    fun saveJournalEntry(
        mood: String,
        promptText: String,
        content: String,
        gratitudeNote: String,
        entryId: Long = 0L,
        dateIso: String = CalendarEngine.todayIso(),
        createdAtMillis: Long = System.currentTimeMillis(),
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_journal_$entryId",
            onFailure = { onResult(false, it.localizedMessage ?: "Failed to save journal entry") },
        ) {
            repository.saveJournalEntry(
                JournalEntryEntity(
                    id = entryId,
                    dateIso = dateIso,
                    mood = mood,
                    promptText = promptText,
                    content = content.trim(),
                    gratitudeNote = gratitudeNote.trim(),
                    createdAtMillis = createdAtMillis,
                ),
            )
            if (entryId == 0L) {
                prefsRepo.clearJournalDraft()
            }
            showBanner(if (entryId == 0L) "Journal entry saved" else "Journal entry updated")
            onResult(true, null)
        }
    }

    fun deleteJournalEntry(id: Long) {
        launchSingleFlight("delete_journal_$id") {
            val existing = uiState.value.journalEntries.firstOrNull { it.id == id }
            repository.deleteJournalEntry(id)
            if (existing != null) {
                registerUndo("Journal entry deleted") {
                    repository.saveJournalEntry(existing)
                }
            } else {
                showBanner("Entry removed")
            }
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
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_vision",
            onFailure = { onResult(false, it.localizedMessage ?: "Failed to save vision item") },
        ) {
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
            onResult(true, null)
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
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_life_balance",
            onFailure = { onResult(false, it.localizedMessage ?: "Failed to save check-in") },
        ) {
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
            onResult(true, null)
        }
    }

    // Future Self Capsules
    fun saveCapsule(
        title: String,
        letterBody: String,
        promise: String,
        unlockDateIso: String,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_capsule",
            onFailure = { onResult(false, it.localizedMessage ?: "Failed to seal capsule") },
        ) {
            repository.saveCapsule(
                FutureCapsuleEntity(
                    title = title.trim(),
                    letterBody = letterBody.trim(),
                    promise = promise.trim(),
                    writtenDateIso = CalendarEngine.todayIso(),
                    unlockDateIso = unlockDateIso.trim(),
                ),
            )
            prefsRepo.clearCapsuleDraft()
            showBanner("Time capsule sealed")
            onResult(true, null)
        }
    }

    fun openCapsule(capsule: FutureCapsuleEntity) {
        launchSerialized("open_capsule_${capsule.id}") {
            repository.markCapsuleOpened(capsule)
        }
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
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "save_reset_$quarterKey",
            onFailure = { onResult(false, it.localizedMessage ?: "Failed to lock quarterly reset") },
        ) {
            repository.saveQuarterlyReset(
                QuarterlyResetEntity(
                    quarterKey = quarterKey,
                    winsNote = winsNote.trim(),
                    letGoNote = letGoNote.trim(),
                    pillarTitlesCsv = pillars.joinToString("|"),
                ),
            )
            val updatedDrafts = uiState.value.resetDrafts.toMutableMap().apply { remove(quarterKey) }
            prefsRepo.saveResetDraftsJson(json.encodeToString(updatedDrafts))
            showBanner("$quarterKey plan locked")
            onResult(true, null)
        }
    }

    // Comeback Mode
    fun activateComebackRestart(
        selectedMicroSteps: List<String>,
        enableSoftRamp: Boolean,
        onResult: (Boolean, String?) -> Unit = { _, _ -> },
    ) {
        launchSingleFlight(
            key = "comeback_restart",
            onFailure = { onResult(false, it.localizedMessage ?: "Failed to activate gentle restart") },
        ) {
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
            onResult(true, null)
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
            val syncResult = runCatching {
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
            }
            if (syncResult.isSuccess) {
                showBanner("Reminder schedule updated")
            } else {
                showBanner("Preferences saved, but WorkManager scheduling failed", isError = true)
            }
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
            runCatching {
                prefsRepo.setBiometricLock(enabled)
                if (!enabled) _isJournalUnlocked.value = true
                showBanner(if (enabled) "Device lock enabled for journal" else "Device lock disabled")
            }.onFailure {
                showBanner("Unable to update journal lock setting", isError = true)
            }
        }
    }

    private suspend fun readBackupJsonBounded(uri: Uri): String = withContext(Dispatchers.IO) {
        val maxBytes = YearOsBackupBundle.MAX_BACKUP_FILE_BYTES
        val resolver = getApplication<Application>().contentResolver
        val input = try {
            resolver.openInputStream(uri)
        } catch (se: SecurityException) {
            throw SecurityException("Permission denied when opening the selected backup file.", se)
        } ?: throw BackupIoException("Unable to open the selected backup file.")

        input.use { stream ->
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0L
            while (true) {
                val read = stream.read(buffer)
                if (read == -1) break
                total += read
                if (total > maxBytes) {
                    throw BackupSizeExceededException(
                        "Backup file exceeds the 25 MB maximum size limit.",
                    )
                }
                out.write(buffer, 0, read)
            }
            out.toString(Charsets.UTF_8.name())
        }
    }

    private fun formatBackupFailureMessage(error: Throwable): String = when (error) {
        is SecurityException -> "File access permission denied. Re-select the backup file."
        is BackupSizeExceededException -> error.message ?: "Backup file is too large to restore safely."
        is BackupUnsupportedVersionException ->
            "${error.message}. Update YearOS to restore backups from newer versions."
        is BackupValidationException -> error.message ?: "Backup failed integrity validation."
        is SerializationException -> "File is not a valid YearOS JSON backup (corrupted or wrong format)."
        is BackupIoException, is IOException ->
            "Storage read/write error while handling backup: ${error.localizedMessage ?: "I/O failure"}"
        else -> "Backup restore failed: ${error.localizedMessage ?: "unexpected error"}"
    }

    fun inspectBackupFromUri(uri: Uri) {
        launchSingleFlight("inspect_backup") {
            runCatching {
                val raw = readBackupJsonBounded(uri)
                val bundle = json.decodeFromString<YearOsBackupBundle>(raw)
                val plan = repository.validateBackupBundle(bundle)
                BackupPreviewState(
                    sourceUri = uri,
                    formatVersion = plan.formatVersion,
                    exportedAtMillis = plan.exportedAtMillis,
                    goalsCount = plan.goals.size,
                    milestonesCount = plan.milestones.size,
                    habitsCount = plan.habits.size,
                    tasksCount = plan.dailyTasks.size,
                    focusSessionsCount = plan.focusSessions.size,
                    journalEntriesCount = plan.journalEntries.size,
                    visionItemsCount = plan.visionItems.size,
                    capsulesCount = plan.futureCapsules.size,
                    omittedOrphansCount = plan.omittedOrphansCount,
                    missingImagesCount = plan.missingImagesCount,
                )
            }.onSuccess { preview ->
                _pendingBackupPreview.value = preview
            }.onFailure { err ->
                _pendingBackupPreview.value = null
                showBanner(formatBackupFailureMessage(err), isError = true)
            }
        }
    }

    fun dismissBackupPreview() {
        _pendingBackupPreview.value = null
    }

    fun confirmRestoreBackup(uri: Uri) {
        launchSingleFlight("restore_backup") {
            _isRestoringBackup.value = true
            try {
                val raw = readBackupJsonBounded(uri)
                val bundle = json.decodeFromString<YearOsBackupBundle>(raw)
                repository.restoreFromBackup(bundle)
                _liveFocusRemainingSeconds.value = null
                _isJournalUnlocked.value = false
                _pendingBackupPreview.value = null
                val reminderResult = runCatching { syncRemindersFromPrefs() }
                if (reminderResult.isSuccess) {
                    showBanner("Backup restored locally")
                } else {
                    showBanner("Data restored, but reminder scheduling failed. Review Notifications.", isError = true)
                }
            } catch (err: Throwable) {
                showBanner(formatBackupFailureMessage(err), isError = true)
            } finally {
                _isRestoringBackup.value = false
            }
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
                    } ?: throw BackupIoException("Unable to open destination file for writing")
                }
            }.onSuccess {
                showBanner("Local JSON backup saved")
            }.onFailure { err ->
                val msg = when (err) {
                    is SecurityException -> "Permission denied saving backup file."
                    is IOException -> "Storage write failed: ${err.localizedMessage ?: "insufficient space"}"
                    else -> "Backup failed: ${err.localizedMessage}"
                }
                showBanner(msg, isError = true)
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
                    } ?: throw BackupIoException("Unable to open destination file for writing")
                }
            }.onSuccess {
                showBanner("Markdown archive exported")
            }.onFailure { err ->
                showBanner("Export failed: ${err.localizedMessage}", isError = true)
            }
        }
    }

    fun restoreBackupFromUri(uri: Uri) = confirmRestoreBackup(uri)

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
            _pendingBackupPreview.value = null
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
