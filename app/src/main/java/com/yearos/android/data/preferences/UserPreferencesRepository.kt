package com.yearos.android.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.yearos.android.ui.theme.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable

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
)

data class FocusTimerPersistedState(
    val modeLabel: String = "Pomodoro",
    val totalSeconds: Int = 25 * 60,
    val remainingSeconds: Int = 25 * 60,
    val isRunning: Boolean = false,
    val targetEndEpochMillis: Long = 0L,
    val activeTaskTitle: String = "",
    val sessionId: String = "",
)

class UserPreferencesRepository(private val context: Context) {

    private object Keys {
        val USER_NAME = stringPreferencesKey("user_name")
        val PRIORITIES_CSV = stringPreferencesKey("priorities_csv")
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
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

        // Focus timer persistence
        val TIMER_MODE = stringPreferencesKey("timer_mode")
        val TIMER_TOTAL_SEC = intPreferencesKey("timer_total_sec")
        val TIMER_REMAINING_SEC = intPreferencesKey("timer_remaining_sec")
        val TIMER_RUNNING = booleanPreferencesKey("timer_running")
        val TIMER_TARGET_END_MS = longPreferencesKey("timer_target_end_ms")
        val TIMER_TASK_TITLE = stringPreferencesKey("timer_task_title")
        val TIMER_SESSION_ID = stringPreferencesKey("timer_session_id")
        val LAST_COMPLETED_TIMER_SESSION_ID = stringPreferencesKey("last_completed_timer_session_id")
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

    suspend fun getPreferencesOnce(): UserPreferencesSnapshot = preferencesFlow.first()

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
            if (lastClaimed != sessionId && (currentSessionId == sessionId || currentSessionId.isEmpty())) {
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
        context.dataStore.edit { prefs ->
            prefs[Keys.USER_NAME] = snapshot.userName
            prefs[Keys.PRIORITIES_CSV] = snapshot.selectedPrioritiesCsv
            prefs[Keys.ONBOARDING_COMPLETED] = snapshot.onboardingCompleted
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
        }
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }
}
