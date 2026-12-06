package com.yearos.android.ui.viewmodel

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
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.theme.ThemeMode

data class YearOsMainState(
    val isLoading: Boolean = true,
    val todayIso: String = CalendarEngine.todayIso(),
    val currentYear: Int = CalendarEngine.currentYear(),
    val preferences: UserPreferencesSnapshot = UserPreferencesSnapshot(),
    val goals: List<GoalEntity> = emptyList(),
    val allGoals: List<GoalEntity> = emptyList(),
    val milestones: List<MilestoneEntity> = emptyList(),
    val habits: List<HabitEntity> = emptyList(),
    val habitLogs: List<HabitLogEntity> = emptyList(),
    val tasks: List<DailyTaskEntity> = emptyList(),
    val taskLogs: List<TaskLogEntity> = emptyList(),
    val focusSessions: List<FocusSessionEntity> = emptyList(),
    val journalEntries: List<JournalEntryEntity> = emptyList(),
    val visionItems: List<VisionItemEntity> = emptyList(),
    val lifeBalanceEntries: List<LifeBalanceEntity> = emptyList(),
    val futureCapsules: List<FutureCapsuleEntity> = emptyList(),
    val quarterlyResets: List<QuarterlyResetEntity> = emptyList(),
    val dayNotes: List<DayNoteEntity> = emptyList(),
    val focusTimer: FocusTimerPersistedState = FocusTimerPersistedState(),
    val statusBannerMessage: String? = null,
    val statusBannerIsError: Boolean = false,
    val isJournalUnlocked: Boolean = false,
) {
    val themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(preferences.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
}
