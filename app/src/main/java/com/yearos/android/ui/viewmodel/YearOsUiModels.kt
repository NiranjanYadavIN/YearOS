package com.yearos.android.ui.viewmodel

import android.net.Uri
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
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.theme.ThemeMode
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class QuarterlyResetDraft(
    val winsNote: String = "",
    val letGoNote: String = "",
    val pillars: List<String> = emptyList(),
)

data class BackupPreviewState(
    val sourceUri: Uri,
    val formatVersion: Int,
    val exportedAtMillis: Long,
    val goalsCount: Int,
    val milestonesCount: Int,
    val habitsCount: Int,
    val tasksCount: Int,
    val focusSessionsCount: Int,
    val journalEntriesCount: Int,
    val visionItemsCount: Int,
    val capsulesCount: Int,
    val omittedOrphansCount: Int,
    val missingImagesCount: Int,
    val previewToken: String = UUID.randomUUID().toString(),
    val payloadSha256: String = "",
)

data class UndoActionState(
    val id: String,
    val message: String,
    val actionLabel: String = "Undo",
)

data class YearOsMainState(
    val isLoading: Boolean = true,
    val todayIso: String = CalendarEngine.todayIso(),
    val currentYear: Int = CalendarEngine.currentYear(),
    val preferences: UserPreferencesSnapshot = UserPreferencesSnapshot(),
    val goals: List<GoalEntity> = emptyList(),
    val allGoals: List<GoalEntity> = emptyList(),
    val milestones: List<MilestoneEntity> = emptyList(),
    val habits: List<HabitEntity> = emptyList(),
    val allHabits: List<HabitEntity> = emptyList(),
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
    val journalDraft: JournalDraftState = JournalDraftState(),
    val capsuleDraft: FutureCapsuleDraftState = FutureCapsuleDraftState(),
    val resetDrafts: Map<String, QuarterlyResetDraft> = emptyMap(),
    val plannerQuickNoteDrafts: Map<String, String> = emptyMap(),
    val pendingBackupPreview: BackupPreviewState? = null,
    val isRestoringBackup: Boolean = false,
    val undoAction: UndoActionState? = null,
) {
    val themeMode: ThemeMode
        get() = runCatching { ThemeMode.valueOf(preferences.themeMode) }.getOrDefault(ThemeMode.SYSTEM)
}
