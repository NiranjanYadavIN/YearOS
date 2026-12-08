package com.yearos.android.data.preferences

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearos.android.ui.theme.ThemeMode
import com.yearos.android.ui.viewmodel.QuarterlyResetDraft
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "yearos_preferences")

@Serializable
data class UserPreferencesSnapshot(
    val userName: String = "",
    val selectedPrioritiesCsv: String = "",
    val onboardingCompleted: Boolean = false,
    val themeMode: String = ThemeMode.SYSTEM.name,
    val morningBriefEnabled: Boolean = true,
    val morningBriefTime: String = "07:30",
    val habitRemindersEnabled: Boolean = true,
    val eveningReflectionEnabled: Boolean = true,
    val eveningReflectionTime: String = "21:00",
    val silenceDuringFocus: Boolean = true,
    val biometricJournalLock: Boolean = false,
    val lastBackupAtMillis: Long = 0L,
    val comebackSoftRampUntilIso: String = "",
    val notificationPromptShown: Boolean = false,
    val coachMarksCompleted: Boolean = false,
)

@Serializable
data class FocusTimerPersistedState(
    val modeLabel: String = "Pomodoro",
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val targetEndEpochMillis: Long = 0L,
    val activeTaskTitle: String = "",
    val sessionId: String = "",
)

data class JournalDraftState(
    val mood: String = "Grounded",
    val promptIndex: Int = 0,
    val content: String = "",
    val gratitude: String = "",
    val submissionToken: String = "",
    val pendingCreatedAtMillis: Long = 0L,
    val generation: Long = 0L,
    val draftEpoch: String = "",
)

data class FutureCapsuleDraftState(
    val title: String = "",
    val letterBody: String = "",
    val promise: String = "",
    val unlockDateIso: String = "",
    val submissionToken: String = "",
    val pendingCreatedAtMillis: Long = 0L,
    val generation: Long = 0L,
    val draftEpoch: String = "",
)

data class OnboardingCheckpointState(
    val pendingToken: String = "",
    val seedGoalId: Long = 0L,
    val seedHabitId: Long = 0L,
    val onboardingCompleted: Boolean = false,
)

class UserPreferencesRepository(private val context: Context) {

    private val draftJson = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @VisibleForTesting
    internal var onBeforeRestorePreferencesWrite: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onBeforeClearJournalDraft: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onBeforeClearCapsuleDraft: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onBeforeClearResetDraft: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onBeforeClearPlannerNoteDraft: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onBeforeSaveOnboardingCompleted: (suspend () -> Unit)? = null

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val PRIORITIES_CSV = stringPreferencesKey("priorities_csv")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ONBOARDING_PENDING_TOKEN = stringPreferencesKey("onboarding_pending_token")
        val ONBOARDING_SEED_GOAL_ID = longPreferencesKey("onboarding_seed_goal_id")
        val ONBOARDING_SEED_HABIT_ID = longPreferencesKey("onboarding_seed_habit_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MORNING_BRIEF_ENABLED = booleanPreferencesKey("morning_brief_enabled")
        val MORNING_BRIEF_TIME = stringPreferencesKey("morning_brief_time")
        val HABIT_REMINDERS_ENABLED = booleanPreferencesKey("habit_reminders_enabled")
        val EVENING_REFLECTION_ENABLED = booleanPreferencesKey("evening_reflection_enabled")
        val EVENING_REFLECTION_TIME = stringPreferencesKey("evening_reflection_time")
        val SILENCE_DURING_FOCUS = booleanPreferencesKey("silence_during_focus")
        val BIOMETRIC_JOURNAL_LOCK = booleanPreferencesKey("biometric_journal_lock")
        val LAST_BACKUP_AT_MILLIS = longPreferencesKey("last_backup_at_millis")
        val COMEBACK_SOFT_RAMP_UNTIL_ISO = stringPreferencesKey("comeback_soft_ramp_until_iso")
        val NOTIFICATION_PROMPT_SHOWN = booleanPreferencesKey("notification_prompt_shown")
        val COACH_MARKS_COMPLETED = booleanPreferencesKey("coach_marks_completed")

        // Focus timer persistence
        val TIMER_MODE = stringPreferencesKey("timer_mode")
        val TIMER_TOTAL_SEC = intPreferencesKey("timer_total_sec")
        val TIMER_REMAINING_SEC = intPreferencesKey("timer_remaining_sec")
        val TIMER_RUNNING = booleanPreferencesKey("timer_running")
        val TIMER_TARGET_END_MS = longPreferencesKey("timer_target_end_ms")
        val TIMER_TASK_TITLE = stringPreferencesKey("timer_task_title")
        val TIMER_SESSION_ID = stringPreferencesKey("timer_session_id")
        val LAST_COMPLETED_TIMER_SESSION_ID = stringPreferencesKey("last_completed_timer_session_id")

        // Durable local drafts
        val JOURNAL_DRAFT_MOOD = stringPreferencesKey("journal_draft_mood")
        val JOURNAL_DRAFT_PROMPT_IDX = intPreferencesKey("journal_draft_prompt_idx")
        val JOURNAL_DRAFT_CONTENT = stringPreferencesKey("journal_draft_content")
        val JOURNAL_DRAFT_GRATITUDE = stringPreferencesKey("journal_draft_gratitude")
        val JOURNAL_DRAFT_SUBMISSION_TOKEN = stringPreferencesKey("journal_draft_submission_token")
        val JOURNAL_DRAFT_PENDING_TS = longPreferencesKey("journal_draft_pending_ts")
        val JOURNAL_DRAFT_GEN = longPreferencesKey("journal_draft_gen")
        val JOURNAL_DRAFT_EPOCH = stringPreferencesKey("journal_draft_epoch")
        val JOURNAL_DRAFT_COMMITTED_GEN = longPreferencesKey("journal_draft_committed_gen")
        val JOURNAL_DRAFT_COMMITTED_EPOCH = stringPreferencesKey("journal_draft_committed_epoch")

        val CAPSULE_DRAFT_TITLE = stringPreferencesKey("capsule_draft_title")
        val CAPSULE_DRAFT_BODY = stringPreferencesKey("capsule_draft_body")
        val CAPSULE_DRAFT_PROMISE = stringPreferencesKey("capsule_draft_promise")
        val CAPSULE_DRAFT_UNLOCK_DATE = stringPreferencesKey("capsule_draft_unlock_date")
        val CAPSULE_DRAFT_SUBMISSION_TOKEN = stringPreferencesKey("capsule_draft_submission_token")
        val CAPSULE_DRAFT_PENDING_TS = longPreferencesKey("capsule_draft_pending_ts")
        val CAPSULE_DRAFT_GEN = longPreferencesKey("capsule_draft_gen")
        val CAPSULE_DRAFT_EPOCH = stringPreferencesKey("capsule_draft_epoch")
        val CAPSULE_DRAFT_COMMITTED_GEN = longPreferencesKey("capsule_draft_committed_gen")
        val CAPSULE_DRAFT_COMMITTED_EPOCH = stringPreferencesKey("capsule_draft_committed_epoch")

        val RESET_DRAFTS_JSON = stringPreferencesKey("reset_drafts_json")
        val RESET_DRAFT_GEN_JSON = stringPreferencesKey("reset_draft_gen_json")
        val RESET_DRAFT_EPOCH_JSON = stringPreferencesKey("reset_draft_epoch_json")
        val RESET_DRAFT_COMMITTED_GEN_JSON = stringPreferencesKey("reset_draft_committed_gen_json")
        val RESET_DRAFT_COMMITTED_EPOCH_JSON = stringPreferencesKey("reset_draft_committed_epoch_json")
        val PLANNER_NOTES_JSON = stringPreferencesKey("planner_notes_json")
        val PLANNER_NOTE_GEN_JSON = stringPreferencesKey("planner_note_gen_json")
        val PLANNER_NOTE_EPOCH_JSON = stringPreferencesKey("planner_note_epoch_json")
        val PLANNER_NOTE_COMMITTED_GEN_JSON = stringPreferencesKey("planner_note_committed_gen_json")
        val PLANNER_NOTE_COMMITTED_EPOCH_JSON = stringPreferencesKey("planner_note_committed_epoch_json")
    }

    val preferencesFlow: Flow<UserPreferencesSnapshot> = context.dataStore.data.map { prefs ->
        UserPreferencesSnapshot(
            userName = prefs[Keys.USER_NAME].orEmpty(),
            selectedPrioritiesCsv = prefs[Keys.PRIORITIES_CSV].orEmpty(),
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            themeMode = prefs[Keys.THEME_MODE] ?: ThemeMode.SYSTEM.name,
            morningBriefEnabled = prefs[Keys.MORNING_BRIEF_ENABLED] ?: true,
            morningBriefTime = prefs[Keys.MORNING_BRIEF_TIME] ?: "07:30",
            habitRemindersEnabled = prefs[Keys.HABIT_REMINDERS_ENABLED] ?: true,
            eveningReflectionEnabled = prefs[Keys.EVENING_REFLECTION_ENABLED] ?: true,
            eveningReflectionTime = prefs[Keys.EVENING_REFLECTION_TIME] ?: "21:00",
            silenceDuringFocus = prefs[Keys.SILENCE_DURING_FOCUS] ?: true,
            biometricJournalLock = prefs[Keys.BIOMETRIC_JOURNAL_LOCK] ?: false,
            lastBackupAtMillis = prefs[Keys.LAST_BACKUP_AT_MILLIS] ?: 0L,
            comebackSoftRampUntilIso = prefs[Keys.COMEBACK_SOFT_RAMP_UNTIL_ISO].orEmpty(),
            notificationPromptShown = prefs[Keys.NOTIFICATION_PROMPT_SHOWN] ?: false,
            coachMarksCompleted = prefs[Keys.COACH_MARKS_COMPLETED] ?: false,
        )
    }

    val focusTimerFlow: Flow<FocusTimerPersistedState> = context.dataStore.data.map { prefs ->
        FocusTimerPersistedState(
            modeLabel = prefs[Keys.TIMER_MODE] ?: "Pomodoro",
            totalSeconds = prefs[Keys.TIMER_TOTAL_SEC] ?: (25 * 60),
            remainingSeconds = prefs[Keys.TIMER_REMAINING_SEC] ?: (25 * 60),
            isRunning = prefs[Keys.TIMER_RUNNING] ?: false,
            targetEndEpochMillis = prefs[Keys.TIMER_TARGET_END_MS] ?: 0L,
            activeTaskTitle = prefs[Keys.TIMER_TASK_TITLE].orEmpty(),
            sessionId = prefs[Keys.TIMER_SESSION_ID].orEmpty(),
        )
    }

    val journalDraftFlow: Flow<JournalDraftState> = context.dataStore.data.map { prefs ->
        JournalDraftState(
            mood = prefs[Keys.JOURNAL_DRAFT_MOOD] ?: "Grounded",
            promptIndex = prefs[Keys.JOURNAL_DRAFT_PROMPT_IDX] ?: 0,
            content = prefs[Keys.JOURNAL_DRAFT_CONTENT].orEmpty(),
            gratitude = prefs[Keys.JOURNAL_DRAFT_GRATITUDE].orEmpty(),
            submissionToken = prefs[Keys.JOURNAL_DRAFT_SUBMISSION_TOKEN].orEmpty(),
            pendingCreatedAtMillis = prefs[Keys.JOURNAL_DRAFT_PENDING_TS] ?: 0L,
            generation = prefs[Keys.JOURNAL_DRAFT_GEN] ?: 0L,
            draftEpoch = prefs[Keys.JOURNAL_DRAFT_EPOCH].orEmpty(),
        )
    }

    val capsuleDraftFlow: Flow<FutureCapsuleDraftState> = context.dataStore.data.map { prefs ->
        FutureCapsuleDraftState(
            title = prefs[Keys.CAPSULE_DRAFT_TITLE].orEmpty(),
            letterBody = prefs[Keys.CAPSULE_DRAFT_BODY].orEmpty(),
            promise = prefs[Keys.CAPSULE_DRAFT_PROMISE].orEmpty(),
            unlockDateIso = prefs[Keys.CAPSULE_DRAFT_UNLOCK_DATE].orEmpty(),
            submissionToken = prefs[Keys.CAPSULE_DRAFT_SUBMISSION_TOKEN].orEmpty(),
            pendingCreatedAtMillis = prefs[Keys.CAPSULE_DRAFT_PENDING_TS] ?: 0L,
            generation = prefs[Keys.CAPSULE_DRAFT_GEN] ?: 0L,
            draftEpoch = prefs[Keys.CAPSULE_DRAFT_EPOCH].orEmpty(),
        )
    }

    val resetDraftsJsonFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.RESET_DRAFTS_JSON].orEmpty()
    }

    val plannerNotesJsonFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.PLANNER_NOTES_JSON].orEmpty()
    }

    suspend fun getPreferencesOnce(): UserPreferencesSnapshot = preferencesFlow.first()

    suspend fun getOnboardingCheckpoint(): OnboardingCheckpointState {
        val prefs = context.dataStore.data.first()
        return OnboardingCheckpointState(
            pendingToken = prefs[Keys.ONBOARDING_PENDING_TOKEN].orEmpty(),
            seedGoalId = prefs[Keys.ONBOARDING_SEED_GOAL_ID] ?: 0L,
            seedHabitId = prefs[Keys.ONBOARDING_SEED_HABIT_ID] ?: 0L,
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
        )
    }

    suspend fun saveOnboardingProfilePending(
        setupToken: String,
        userName: String,
        priorities: List<String>,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName.trim()
            prefs[Keys.PRIORITIES_CSV] = priorities.joinToString(",")
            val prevToken = prefs[Keys.ONBOARDING_PENDING_TOKEN].orEmpty()
            if (prevToken != setupToken) {
                prefs[Keys.ONBOARDING_PENDING_TOKEN] = setupToken
                prefs[Keys.ONBOARDING_SEED_GOAL_ID] = 0L
                prefs[Keys.ONBOARDING_SEED_HABIT_ID] = 0L
            }
            prefs[Keys.ONBOARDING_COMPLETED] = false
        }
    }

    suspend fun recordOnboardingSeedIds(
        setupToken: String,
        goalId: Long?,
        habitId: Long?,
    ) {
        context.dataStore.edit { prefs ->
            if (prefs[Keys.ONBOARDING_PENDING_TOKEN].orEmpty() == setupToken) {
                if (goalId != null) prefs[Keys.ONBOARDING_SEED_GOAL_ID] = goalId
                if (habitId != null) prefs[Keys.ONBOARDING_SEED_HABIT_ID] = habitId
            }
        }
    }

    suspend fun completeOnboardingAtomically(
        setupToken: String,
        userName: String,
        priorities: List<String>,
        goalId: Long?,
        habitId: Long?,
    ) {
        onBeforeSaveOnboardingCompleted?.invoke()
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName.trim()
            prefs[Keys.PRIORITIES_CSV] = priorities.joinToString(",")
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.ONBOARDING_PENDING_TOKEN] = setupToken
            if (goalId != null) prefs[Keys.ONBOARDING_SEED_GOAL_ID] = goalId
            if (habitId != null) prefs[Keys.ONBOARDING_SEED_HABIT_ID] = habitId
        }
    }

    suspend fun saveOnboarding(userName: String, priorities: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName.trim()
            prefs[Keys.PRIORITIES_CSV] = priorities.joinToString(",")
            prefs[Keys.ONBOARDING_COMPLETED] = true
        }
    }

    suspend fun updateProfile(userName: String, priorities: List<String>) {
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = userName.trim()
            prefs[Keys.PRIORITIES_CSV] = priorities.joinToString(",")
        }
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { prefs ->
            prefs[Keys.THEME_MODE] = mode.name
        }
    }

    suspend fun updateNotificationPreferences(
        morningBriefEnabled: Boolean,
        morningBriefTime: String,
        habitRemindersEnabled: Boolean,
        eveningReflectionEnabled: Boolean,
        eveningReflectionTime: String,
        silenceDuringFocus: Boolean,
    ) {
        context.dataStore.edit { prefs ->
            prefs[Keys.MORNING_BRIEF_ENABLED] = morningBriefEnabled
            prefs[Keys.MORNING_BRIEF_TIME] = morningBriefTime
            prefs[Keys.HABIT_REMINDERS_ENABLED] = habitRemindersEnabled
            prefs[Keys.EVENING_REFLECTION_ENABLED] = eveningReflectionEnabled
            prefs[Keys.EVENING_REFLECTION_TIME] = eveningReflectionTime
            prefs[Keys.SILENCE_DURING_FOCUS] = silenceDuringFocus
        }
    }

    suspend fun setBiometricLock(enabled: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.BIOMETRIC_JOURNAL_LOCK] = enabled
        }
    }

    suspend fun recordBackupTimestamp(millis: Long) {
        context.dataStore.edit { prefs ->
            prefs[Keys.LAST_BACKUP_AT_MILLIS] = millis
        }
    }

    suspend fun setComebackSoftRampUntil(dateIso: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COMEBACK_SOFT_RAMP_UNTIL_ISO] = dateIso
        }
    }

    suspend fun markNotificationPromptShown() {
        context.dataStore.edit { prefs ->
            prefs[Keys.NOTIFICATION_PROMPT_SHOWN] = true
        }
    }

    suspend fun setCoachMarksCompleted(completed: Boolean) {
        context.dataStore.edit { prefs ->
            prefs[Keys.COACH_MARKS_COMPLETED] = completed
        }
    }

    suspend fun saveJournalDraft(draft: JournalDraftState) {
        context.dataStore.edit { prefs ->
            val committedGen = prefs[Keys.JOURNAL_DRAFT_COMMITTED_GEN] ?: 0L
            val committedEpoch = prefs[Keys.JOURNAL_DRAFT_COMMITTED_EPOCH].orEmpty()
            val storedGen = prefs[Keys.JOURNAL_DRAFT_GEN] ?: 0L
            val storedEpoch = prefs[Keys.JOURNAL_DRAFT_EPOCH].orEmpty()
            val incomingEpoch = draft.draftEpoch
            val sameCommittedEpoch = incomingEpoch == committedEpoch
            val sameStoredEpoch = incomingEpoch == storedEpoch
            if (draft.generation > 0L && sameCommittedEpoch && draft.generation <= committedGen) {
                return@edit
            }
            if (draft.generation > 0L && sameStoredEpoch && draft.generation < storedGen) {
                return@edit
            }
            val nextGen = if (draft.generation > 0L) draft.generation else (storedGen + 1L)
            val existingToken = prefs[Keys.JOURNAL_DRAFT_SUBMISSION_TOKEN].orEmpty()
            val resolvedToken = when {
                draft.submissionToken.isNotBlank() -> draft.submissionToken
                existingToken.isNotBlank() -> existingToken
                else -> UUID.randomUUID().toString()
            }
            val existingTs = prefs[Keys.JOURNAL_DRAFT_PENDING_TS] ?: 0L
            val resolvedTs = when {
                draft.pendingCreatedAtMillis > 0L -> draft.pendingCreatedAtMillis
                existingTs > 0L -> existingTs
                else -> System.currentTimeMillis()
            }
            prefs[Keys.JOURNAL_DRAFT_MOOD] = draft.mood
            prefs[Keys.JOURNAL_DRAFT_PROMPT_IDX] = draft.promptIndex
            prefs[Keys.JOURNAL_DRAFT_CONTENT] = draft.content
            prefs[Keys.JOURNAL_DRAFT_GRATITUDE] = draft.gratitude
            prefs[Keys.JOURNAL_DRAFT_SUBMISSION_TOKEN] = resolvedToken
            prefs[Keys.JOURNAL_DRAFT_PENDING_TS] = resolvedTs
            prefs[Keys.JOURNAL_DRAFT_GEN] = nextGen
            prefs[Keys.JOURNAL_DRAFT_EPOCH] = incomingEpoch
        }
    }

    suspend fun ensureJournalPendingIdentity(): Pair<String, Long> {
        var resolvedToken = ""
        var resolvedTs = 0L
        context.dataStore.edit { prefs ->
            resolvedToken = prefs[Keys.JOURNAL_DRAFT_SUBMISSION_TOKEN].orEmpty()
                .ifBlank { UUID.randomUUID().toString() }
            resolvedTs = (prefs[Keys.JOURNAL_DRAFT_PENDING_TS] ?: 0L)
                .let { if (it > 0L) it else System.currentTimeMillis() }
            prefs[Keys.JOURNAL_DRAFT_SUBMISSION_TOKEN] = resolvedToken
            prefs[Keys.JOURNAL_DRAFT_PENDING_TS] = resolvedTs
        }
        return resolvedToken to resolvedTs
    }

    suspend fun clearJournalDraft(
        committedUpToGeneration: Long = Long.MAX_VALUE,
        draftEpoch: String = "",
    ) {
        onBeforeClearJournalDraft?.invoke()
        context.dataStore.edit { prefs ->
            val currentGen = prefs[Keys.JOURNAL_DRAFT_GEN] ?: 0L
            val storedEpoch = prefs[Keys.JOURNAL_DRAFT_EPOCH].orEmpty()
            val effectiveEpoch = draftEpoch.ifBlank { storedEpoch }
            val prevCommittedGen = prefs[Keys.JOURNAL_DRAFT_COMMITTED_GEN] ?: 0L
            val prevCommittedEpoch = prefs[Keys.JOURNAL_DRAFT_COMMITTED_EPOCH].orEmpty()
            val effectiveCommit = if (committedUpToGeneration == Long.MAX_VALUE) {
                currentGen
            } else {
                committedUpToGeneration
            }
            val nextCommitted = if (prevCommittedEpoch == effectiveEpoch) {
                maxOf(prevCommittedGen, effectiveCommit)
            } else {
                effectiveCommit
            }
            prefs[Keys.JOURNAL_DRAFT_COMMITTED_GEN] = nextCommitted
            prefs[Keys.JOURNAL_DRAFT_COMMITTED_EPOCH] = effectiveEpoch

            val epochMatches = storedEpoch.isBlank() || effectiveEpoch.isBlank() || storedEpoch == effectiveEpoch
            if (epochMatches && currentGen <= effectiveCommit) {
                prefs[Keys.JOURNAL_DRAFT_GEN] = nextCommitted
                prefs[Keys.JOURNAL_DRAFT_EPOCH] = effectiveEpoch
                prefs.remove(Keys.JOURNAL_DRAFT_MOOD)
                prefs.remove(Keys.JOURNAL_DRAFT_PROMPT_IDX)
                prefs.remove(Keys.JOURNAL_DRAFT_CONTENT)
                prefs.remove(Keys.JOURNAL_DRAFT_GRATITUDE)
                prefs.remove(Keys.JOURNAL_DRAFT_SUBMISSION_TOKEN)
                prefs.remove(Keys.JOURNAL_DRAFT_PENDING_TS)
            }
        }
    }

    suspend fun saveCapsuleDraft(draft: FutureCapsuleDraftState) {
        context.dataStore.edit { prefs ->
            val committedGen = prefs[Keys.CAPSULE_DRAFT_COMMITTED_GEN] ?: 0L
            val committedEpoch = prefs[Keys.CAPSULE_DRAFT_COMMITTED_EPOCH].orEmpty()
            val storedGen = prefs[Keys.CAPSULE_DRAFT_GEN] ?: 0L
            val storedEpoch = prefs[Keys.CAPSULE_DRAFT_EPOCH].orEmpty()
            val incomingEpoch = draft.draftEpoch
            val sameCommittedEpoch = incomingEpoch == committedEpoch
            val sameStoredEpoch = incomingEpoch == storedEpoch
            if (draft.generation > 0L && sameCommittedEpoch && draft.generation <= committedGen) {
                return@edit
            }
            if (draft.generation > 0L && sameStoredEpoch && draft.generation < storedGen) {
                return@edit
            }
            val nextGen = if (draft.generation > 0L) draft.generation else (storedGen + 1L)
            val existingToken = prefs[Keys.CAPSULE_DRAFT_SUBMISSION_TOKEN].orEmpty()
            val resolvedToken = when {
                draft.submissionToken.isNotBlank() -> draft.submissionToken
                existingToken.isNotBlank() -> existingToken
                else -> UUID.randomUUID().toString()
            }
            val existingTs = prefs[Keys.CAPSULE_DRAFT_PENDING_TS] ?: 0L
            val resolvedTs = when {
                draft.pendingCreatedAtMillis > 0L -> draft.pendingCreatedAtMillis
                existingTs > 0L -> existingTs
                else -> System.currentTimeMillis()
            }
            prefs[Keys.CAPSULE_DRAFT_TITLE] = draft.title
            prefs[Keys.CAPSULE_DRAFT_BODY] = draft.letterBody
            prefs[Keys.CAPSULE_DRAFT_PROMISE] = draft.promise
            prefs[Keys.CAPSULE_DRAFT_UNLOCK_DATE] = draft.unlockDateIso
            prefs[Keys.CAPSULE_DRAFT_SUBMISSION_TOKEN] = resolvedToken
            prefs[Keys.CAPSULE_DRAFT_PENDING_TS] = resolvedTs
            prefs[Keys.CAPSULE_DRAFT_GEN] = nextGen
            prefs[Keys.CAPSULE_DRAFT_EPOCH] = incomingEpoch
        }
    }

    suspend fun ensureCapsulePendingIdentity(): Pair<String, Long> {
        var resolvedToken = ""
        var resolvedTs = 0L
        context.dataStore.edit { prefs ->
            resolvedToken = prefs[Keys.CAPSULE_DRAFT_SUBMISSION_TOKEN].orEmpty()
                .ifBlank { UUID.randomUUID().toString() }
            resolvedTs = (prefs[Keys.CAPSULE_DRAFT_PENDING_TS] ?: 0L)
                .let { if (it > 0L) it else System.currentTimeMillis() }
            prefs[Keys.CAPSULE_DRAFT_SUBMISSION_TOKEN] = resolvedToken
            prefs[Keys.CAPSULE_DRAFT_PENDING_TS] = resolvedTs
        }
        return resolvedToken to resolvedTs
    }

    suspend fun clearCapsuleDraft(
        committedUpToGeneration: Long = Long.MAX_VALUE,
        draftEpoch: String = "",
    ) {
        onBeforeClearCapsuleDraft?.invoke()
        context.dataStore.edit { prefs ->
            val currentGen = prefs[Keys.CAPSULE_DRAFT_GEN] ?: 0L
            val storedEpoch = prefs[Keys.CAPSULE_DRAFT_EPOCH].orEmpty()
            val effectiveEpoch = draftEpoch.ifBlank { storedEpoch }
            val prevCommittedGen = prefs[Keys.CAPSULE_DRAFT_COMMITTED_GEN] ?: 0L
            val prevCommittedEpoch = prefs[Keys.CAPSULE_DRAFT_COMMITTED_EPOCH].orEmpty()
            val effectiveCommit = if (committedUpToGeneration == Long.MAX_VALUE) {
                currentGen
            } else {
                committedUpToGeneration
            }
            val nextCommitted = if (prevCommittedEpoch == effectiveEpoch) {
                maxOf(prevCommittedGen, effectiveCommit)
            } else {
                effectiveCommit
            }
            prefs[Keys.CAPSULE_DRAFT_COMMITTED_GEN] = nextCommitted
            prefs[Keys.CAPSULE_DRAFT_COMMITTED_EPOCH] = effectiveEpoch

            val epochMatches = storedEpoch.isBlank() || effectiveEpoch.isBlank() || storedEpoch == effectiveEpoch
            if (epochMatches && currentGen <= effectiveCommit) {
                prefs[Keys.CAPSULE_DRAFT_GEN] = nextCommitted
                prefs[Keys.CAPSULE_DRAFT_EPOCH] = effectiveEpoch
                prefs.remove(Keys.CAPSULE_DRAFT_TITLE)
                prefs.remove(Keys.CAPSULE_DRAFT_BODY)
                prefs.remove(Keys.CAPSULE_DRAFT_PROMISE)
                prefs.remove(Keys.CAPSULE_DRAFT_UNLOCK_DATE)
                prefs.remove(Keys.CAPSULE_DRAFT_SUBMISSION_TOKEN)
                prefs.remove(Keys.CAPSULE_DRAFT_PENDING_TS)
            }
        }
    }

    suspend fun saveResetDraftForQuarter(
        quarterKey: String,
        draft: QuarterlyResetDraft,
        generation: Long = 0L,
        draftEpoch: String = "",
    ) {
        context.dataStore.edit { prefs ->
            val committedGens = decodeGenMap(prefs[Keys.RESET_DRAFT_COMMITTED_GEN_JSON].orEmpty())
            val committedEpochs = decodeEpochMap(prefs[Keys.RESET_DRAFT_COMMITTED_EPOCH_JSON].orEmpty())
            val storedGens = decodeGenMap(prefs[Keys.RESET_DRAFT_GEN_JSON].orEmpty()).toMutableMap()
            val storedEpochs = decodeEpochMap(prefs[Keys.RESET_DRAFT_EPOCH_JSON].orEmpty()).toMutableMap()
            val committedGen = committedGens[quarterKey] ?: 0L
            val committedEpoch = committedEpochs[quarterKey].orEmpty()
            val storedGen = storedGens[quarterKey] ?: 0L
            val storedEpoch = storedEpochs[quarterKey].orEmpty()
            if (generation > 0L && draftEpoch == committedEpoch && generation <= committedGen) {
                return@edit
            }
            if (generation > 0L && draftEpoch == storedEpoch && generation < storedGen) {
                return@edit
            }
            val nextGen = if (generation > 0L) generation else (storedGen + 1L)
            storedGens[quarterKey] = nextGen
            storedEpochs[quarterKey] = draftEpoch
            prefs[Keys.RESET_DRAFT_GEN_JSON] = draftJson.encodeToString(storedGens)
            prefs[Keys.RESET_DRAFT_EPOCH_JSON] = draftJson.encodeToString(storedEpochs)
            val existingMap = decodeResetDraftsMap(prefs[Keys.RESET_DRAFTS_JSON].orEmpty()).toMutableMap()
            existingMap[quarterKey] = draft
            prefs[Keys.RESET_DRAFTS_JSON] = draftJson.encodeToString(existingMap)
        }
    }

    suspend fun clearResetDraftForQuarter(
        quarterKey: String,
        committedGeneration: Long = Long.MAX_VALUE,
        draftEpoch: String = "",
    ) {
        onBeforeClearResetDraft?.invoke()
        context.dataStore.edit { prefs ->
            val storedGens = decodeGenMap(prefs[Keys.RESET_DRAFT_GEN_JSON].orEmpty()).toMutableMap()
            val storedEpochs = decodeEpochMap(prefs[Keys.RESET_DRAFT_EPOCH_JSON].orEmpty()).toMutableMap()
            val currentGen = storedGens[quarterKey] ?: 0L
            val storedEpoch = storedEpochs[quarterKey].orEmpty()
            val effectiveEpoch = draftEpoch.ifBlank { storedEpoch }
            val committedGens = decodeGenMap(prefs[Keys.RESET_DRAFT_COMMITTED_GEN_JSON].orEmpty()).toMutableMap()
            val committedEpochs = decodeEpochMap(prefs[Keys.RESET_DRAFT_COMMITTED_EPOCH_JSON].orEmpty()).toMutableMap()
            val prevGen = committedGens[quarterKey] ?: 0L
            val prevEpoch = committedEpochs[quarterKey].orEmpty()
            val effectiveCommit = if (committedGeneration == Long.MAX_VALUE) currentGen else committedGeneration
            val nextCommitted = if (prevEpoch == effectiveEpoch) maxOf(prevGen, effectiveCommit) else effectiveCommit
            committedGens[quarterKey] = nextCommitted
            committedEpochs[quarterKey] = effectiveEpoch
            prefs[Keys.RESET_DRAFT_COMMITTED_GEN_JSON] = draftJson.encodeToString(committedGens)
            prefs[Keys.RESET_DRAFT_COMMITTED_EPOCH_JSON] = draftJson.encodeToString(committedEpochs)

            val epochMatches = storedEpoch.isBlank() || effectiveEpoch.isBlank() || storedEpoch == effectiveEpoch
            if (epochMatches && currentGen <= effectiveCommit) {
                storedGens[quarterKey] = nextCommitted
                storedEpochs[quarterKey] = effectiveEpoch
                prefs[Keys.RESET_DRAFT_GEN_JSON] = draftJson.encodeToString(storedGens)
                prefs[Keys.RESET_DRAFT_EPOCH_JSON] = draftJson.encodeToString(storedEpochs)
                val existingMap = decodeResetDraftsMap(prefs[Keys.RESET_DRAFTS_JSON].orEmpty()).toMutableMap()
                existingMap.remove(quarterKey)
                prefs[Keys.RESET_DRAFTS_JSON] = draftJson.encodeToString(existingMap)
            }
        }
    }

    suspend fun saveResetDraftsJson(jsonString: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.RESET_DRAFTS_JSON] = jsonString
        }
    }

    suspend fun savePlannerNoteDraftForDate(
        dateIso: String,
        note: String,
        generation: Long = 0L,
        draftEpoch: String = "",
    ) {
        context.dataStore.edit { prefs ->
            val committedGens = decodeGenMap(prefs[Keys.PLANNER_NOTE_COMMITTED_GEN_JSON].orEmpty())
            val committedEpochs = decodeEpochMap(prefs[Keys.PLANNER_NOTE_COMMITTED_EPOCH_JSON].orEmpty())
            val storedGens = decodeGenMap(prefs[Keys.PLANNER_NOTE_GEN_JSON].orEmpty()).toMutableMap()
            val storedEpochs = decodeEpochMap(prefs[Keys.PLANNER_NOTE_EPOCH_JSON].orEmpty()).toMutableMap()
            val committedGen = committedGens[dateIso] ?: 0L
            val committedEpoch = committedEpochs[dateIso].orEmpty()
            val storedGen = storedGens[dateIso] ?: 0L
            val storedEpoch = storedEpochs[dateIso].orEmpty()
            if (generation > 0L && draftEpoch == committedEpoch && generation <= committedGen) {
                return@edit
            }
            if (generation > 0L && draftEpoch == storedEpoch && generation < storedGen) {
                return@edit
            }
            val nextGen = if (generation > 0L) generation else (storedGen + 1L)
            storedGens[dateIso] = nextGen
            storedEpochs[dateIso] = draftEpoch
            prefs[Keys.PLANNER_NOTE_GEN_JSON] = draftJson.encodeToString(storedGens)
            prefs[Keys.PLANNER_NOTE_EPOCH_JSON] = draftJson.encodeToString(storedEpochs)
            val existingMap = decodePlannerNotesMap(prefs[Keys.PLANNER_NOTES_JSON].orEmpty()).toMutableMap()
            if (note.isEmpty()) {
                existingMap.remove(dateIso)
            } else {
                existingMap[dateIso] = note
            }
            prefs[Keys.PLANNER_NOTES_JSON] = draftJson.encodeToString(existingMap)
        }
    }

    suspend fun clearPlannerNoteDraftForDate(
        dateIso: String,
        committedGeneration: Long = Long.MAX_VALUE,
        draftEpoch: String = "",
    ) {
        onBeforeClearPlannerNoteDraft?.invoke()
        context.dataStore.edit { prefs ->
            val storedGens = decodeGenMap(prefs[Keys.PLANNER_NOTE_GEN_JSON].orEmpty()).toMutableMap()
            val storedEpochs = decodeEpochMap(prefs[Keys.PLANNER_NOTE_EPOCH_JSON].orEmpty()).toMutableMap()
            val currentGen = storedGens[dateIso] ?: 0L
            val storedEpoch = storedEpochs[dateIso].orEmpty()
            val effectiveEpoch = draftEpoch.ifBlank { storedEpoch }
            val committedGens = decodeGenMap(prefs[Keys.PLANNER_NOTE_COMMITTED_GEN_JSON].orEmpty()).toMutableMap()
            val committedEpochs = decodeEpochMap(prefs[Keys.PLANNER_NOTE_COMMITTED_EPOCH_JSON].orEmpty()).toMutableMap()
            val prevGen = committedGens[dateIso] ?: 0L
            val prevEpoch = committedEpochs[dateIso].orEmpty()
            val effectiveCommit = if (committedGeneration == Long.MAX_VALUE) currentGen else committedGeneration
            val nextCommitted = if (prevEpoch == effectiveEpoch) maxOf(prevGen, effectiveCommit) else effectiveCommit
            committedGens[dateIso] = nextCommitted
            committedEpochs[dateIso] = effectiveEpoch
            prefs[Keys.PLANNER_NOTE_COMMITTED_GEN_JSON] = draftJson.encodeToString(committedGens)
            prefs[Keys.PLANNER_NOTE_COMMITTED_EPOCH_JSON] = draftJson.encodeToString(committedEpochs)

            val epochMatches = storedEpoch.isBlank() || effectiveEpoch.isBlank() || storedEpoch == effectiveEpoch
            if (epochMatches && currentGen <= effectiveCommit) {
                storedGens[dateIso] = nextCommitted
                storedEpochs[dateIso] = effectiveEpoch
                prefs[Keys.PLANNER_NOTE_GEN_JSON] = draftJson.encodeToString(storedGens)
                prefs[Keys.PLANNER_NOTE_EPOCH_JSON] = draftJson.encodeToString(storedEpochs)
                val existingMap = decodePlannerNotesMap(prefs[Keys.PLANNER_NOTES_JSON].orEmpty()).toMutableMap()
                existingMap.remove(dateIso)
                prefs[Keys.PLANNER_NOTES_JSON] = draftJson.encodeToString(existingMap)
            }
        }
    }

    suspend fun savePlannerNotesJson(jsonString: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.PLANNER_NOTES_JSON] = jsonString
        }
    }

    suspend fun saveFocusTimerState(state: FocusTimerPersistedState) {
        context.dataStore.edit { prefs ->
            prefs[Keys.TIMER_MODE] = state.modeLabel
            prefs[Keys.TIMER_TOTAL_SEC] = state.totalSeconds
            prefs[Keys.TIMER_REMAINING_SEC] = state.remainingSeconds
            prefs[Keys.TIMER_RUNNING] = state.isRunning
            prefs[Keys.TIMER_TARGET_END_MS] = state.targetEndEpochMillis
            prefs[Keys.TIMER_TASK_TITLE] = state.activeTaskTitle
            prefs[Keys.TIMER_SESSION_ID] = state.sessionId
        }
    }

    suspend fun claimFocusTimerCompletion(
        sessionId: String,
        resetToTotalSeconds: Int,
    ): Boolean {
        if (sessionId.isBlank()) return false
        var claimed = false
        context.dataStore.edit { prefs ->
            val lastClaimed = prefs[Keys.LAST_COMPLETED_TIMER_SESSION_ID]
            val currentSessionId = prefs[Keys.TIMER_SESSION_ID].orEmpty()
            val isRunning = prefs[Keys.TIMER_RUNNING] ?: false
            val matchesActive = currentSessionId == sessionId
            val matchesLegacyRunning = currentSessionId.isEmpty() && isRunning && sessionId.startsWith("legacy_")
            if (lastClaimed != sessionId && (matchesActive || matchesLegacyRunning)) {
                prefs[Keys.LAST_COMPLETED_TIMER_SESSION_ID] = sessionId
                prefs[Keys.TIMER_RUNNING] = false
                prefs[Keys.TIMER_REMAINING_SEC] = resetToTotalSeconds
                prefs[Keys.TIMER_TARGET_END_MS] = 0L
                prefs[Keys.TIMER_SESSION_ID] = ""
                claimed = true
            }
        }
        return claimed
    }

    suspend fun restoreSnapshot(snapshot: UserPreferencesSnapshot) {
        restoreSnapshotAndTimer(snapshot, null)
    }

    suspend fun restoreSnapshotAndTimer(
        snapshot: UserPreferencesSnapshot,
        timerState: FocusTimerPersistedState?,
    ) {
        onBeforeRestorePreferencesWrite?.invoke()
        context.dataStore.edit { prefs ->
            applySnapshot(prefs, snapshot)
            if (timerState != null) {
                prefs[Keys.TIMER_MODE] = timerState.modeLabel
                prefs[Keys.TIMER_TOTAL_SEC] = timerState.totalSeconds
                prefs[Keys.TIMER_REMAINING_SEC] = timerState.remainingSeconds
                prefs[Keys.TIMER_RUNNING] = timerState.isRunning
                prefs[Keys.TIMER_TARGET_END_MS] = timerState.targetEndEpochMillis
                prefs[Keys.TIMER_TASK_TITLE] = timerState.activeTaskTitle
                prefs[Keys.TIMER_SESSION_ID] = timerState.sessionId
            }
        }
    }

    private fun applySnapshot(
        prefs: androidx.datastore.preferences.core.MutablePreferences,
        snapshot: UserPreferencesSnapshot,
    ) {
        prefs[Keys.USER_NAME] = snapshot.userName
        prefs[Keys.PRIORITIES_CSV] = snapshot.selectedPrioritiesCsv
        prefs[Keys.ONBOARDING_COMPLETED] = snapshot.onboardingCompleted
        prefs.remove(Keys.ONBOARDING_PENDING_TOKEN)
        prefs.remove(Keys.ONBOARDING_SEED_GOAL_ID)
        prefs.remove(Keys.ONBOARDING_SEED_HABIT_ID)
        prefs[Keys.THEME_MODE] = snapshot.themeMode
        prefs[Keys.MORNING_BRIEF_ENABLED] = snapshot.morningBriefEnabled
        prefs[Keys.MORNING_BRIEF_TIME] = snapshot.morningBriefTime
        prefs[Keys.HABIT_REMINDERS_ENABLED] = snapshot.habitRemindersEnabled
        prefs[Keys.EVENING_REFLECTION_ENABLED] = snapshot.eveningReflectionEnabled
        prefs[Keys.EVENING_REFLECTION_TIME] = snapshot.eveningReflectionTime
        prefs[Keys.SILENCE_DURING_FOCUS] = snapshot.silenceDuringFocus
        prefs[Keys.BIOMETRIC_JOURNAL_LOCK] = snapshot.biometricJournalLock
        prefs[Keys.LAST_BACKUP_AT_MILLIS] = snapshot.lastBackupAtMillis
        prefs[Keys.COMEBACK_SOFT_RAMP_UNTIL_ISO] = snapshot.comebackSoftRampUntilIso
        prefs[Keys.NOTIFICATION_PROMPT_SHOWN] = snapshot.notificationPromptShown
        prefs[Keys.COACH_MARKS_COMPLETED] = snapshot.coachMarksCompleted
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    private fun decodeResetDraftsMap(raw: String): Map<String, QuarterlyResetDraft> {
        if (raw.isBlank()) return emptyMap()
        return runCatching { draftJson.decodeFromString<Map<String, QuarterlyResetDraft>>(raw) }
            .getOrDefault(emptyMap())
    }

    private fun decodePlannerNotesMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching { draftJson.decodeFromString<Map<String, String>>(raw) }
            .getOrDefault(emptyMap())
    }

    private fun decodeGenMap(raw: String): Map<String, Long> {
        if (raw.isBlank()) return emptyMap()
        return runCatching { draftJson.decodeFromString<Map<String, Long>>(raw) }
            .getOrDefault(emptyMap())
    }

    private fun decodeEpochMap(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        return runCatching { draftJson.decodeFromString<Map<String, String>>(raw) }
            .getOrDefault(emptyMap())
    }
}
