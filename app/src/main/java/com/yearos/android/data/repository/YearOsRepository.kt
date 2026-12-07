package com.yearos.android.data.repository

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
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
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.FocusTimerPersistedState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.worker.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.util.GregorianCalendar

@Serializable
data class YearOsBackupBundle(
    val formatVersion: Int = CURRENT_FORMAT_VERSION,
    val exportedAtMillis: Long,
    val preferences: UserPreferencesSnapshot,
    val goals: List<GoalEntity>,
    val milestones: List<MilestoneEntity>,
    val habits: List<HabitEntity>,
    val habitLogs: List<HabitLogEntity>,
    val dailyTasks: List<DailyTaskEntity>,
    val taskLogs: List<TaskLogEntity> = emptyList(),
    val focusSessions: List<FocusSessionEntity>,
    val journalEntries: List<JournalEntryEntity>,
    val visionItems: List<VisionItemEntity>,
    val lifeBalanceEntries: List<LifeBalanceEntity>,
    val futureCapsules: List<FutureCapsuleEntity>,
    val quarterlyResets: List<QuarterlyResetEntity>,
    val dayNotes: List<DayNoteEntity>,
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 1
    }
}

class YearOsRepository(
    private val db: YearOsDatabase,
    private val prefsRepo: UserPreferencesRepository,
    private val appContext: Context,
) {
    private val dao = db.dao()

    val goals: Flow<List<GoalEntity>> = dao.observeActiveGoals()
    val allGoals: Flow<List<GoalEntity>> = dao.observeAllGoals()
    val milestones: Flow<List<MilestoneEntity>> = dao.observeAllMilestones()
    val habits: Flow<List<HabitEntity>> = dao.observeActiveHabits()
    val habitLogs: Flow<List<HabitLogEntity>> = dao.observeAllHabitLogs()
    val tasks: Flow<List<DailyTaskEntity>> = dao.observeAllTasks()
    val taskLogs: Flow<List<TaskLogEntity>> = dao.observeAllTaskLogs()
    val focusSessions: Flow<List<FocusSessionEntity>> = dao.observeAllFocusSessions()
    val journalEntries: Flow<List<JournalEntryEntity>> = dao.observeAllJournalEntries()
    val visionItems: Flow<List<VisionItemEntity>> = dao.observeAllVisionItems()
    val lifeBalanceEntries: Flow<List<LifeBalanceEntity>> = dao.observeLifeBalanceEntries()
    val futureCapsules: Flow<List<FutureCapsuleEntity>> = dao.observeFutureCapsules()
    val quarterlyResets: Flow<List<QuarterlyResetEntity>> = dao.observeQuarterlyResets()
    val dayNotes: Flow<List<DayNoteEntity>> = dao.observeAllDayNotes()

    fun observeGoal(goalId: Long): Flow<GoalEntity?> = dao.observeGoal(goalId)
    fun observeMilestonesForGoal(goalId: Long): Flow<List<MilestoneEntity>> = dao.observeMilestonesForGoal(goalId)
    fun observeDayNote(dateIso: String): Flow<DayNoteEntity?> = dao.observeDayNote(dateIso)

    suspend fun saveGoal(goal: GoalEntity): Long = dao.insertGoal(goal)
    suspend fun updateGoal(goal: GoalEntity) = dao.updateGoal(goal)
    suspend fun archiveGoal(goal: GoalEntity) = dao.updateGoal(goal.copy(isArchived = true))
    suspend fun unarchiveGoal(goal: GoalEntity) = dao.updateGoal(goal.copy(isArchived = false))
    suspend fun deleteGoal(goalId: Long) {
        db.withTransaction {
            dao.clearGoalLinkFromHabits(goalId)
            dao.clearGoalLinkFromTasks(goalId)
            dao.clearGoalLinkFromVisionItems(goalId)
            dao.deleteGoal(goalId)
        }
    }

    suspend fun saveMilestone(milestone: MilestoneEntity): Long {
        val id = dao.insertMilestone(milestone)
        syncGoalCompletionFromMilestones(milestone.goalId)
        return id
    }

    suspend fun toggleMilestone(milestone: MilestoneEntity) {
        val next = !milestone.isCompleted
        dao.updateMilestone(
            milestone.copy(
                isCompleted = next,
                completedDateIso = if (next) CalendarEngine.todayIso() else null,
            ),
        )
        syncGoalCompletionFromMilestones(milestone.goalId)
    }

    suspend fun deleteMilestone(milestone: MilestoneEntity) {
        dao.deleteMilestone(milestone.id)
        syncGoalCompletionFromMilestones(milestone.goalId)
    }

    private suspend fun syncGoalCompletionFromMilestones(goalId: Long) {
        val goal = dao.getAllGoalsOnce().firstOrNull { it.id == goalId } ?: return
        val list = dao.getAllMilestonesOnce().filter { it.goalId == goalId }
        if (list.isNotEmpty()) {
            val allDone = list.all { it.isCompleted }
            if (allDone != goal.isCompleted) {
                dao.updateGoal(
                    goal.copy(
                        isCompleted = allDone,
                        completedDateIso = if (allDone) CalendarEngine.todayIso() else null,
                    ),
                )
            }
        }
    }

    suspend fun saveHabit(habit: HabitEntity): Long = dao.insertHabit(habit)
    suspend fun getHabitOnce(habitId: Long): HabitEntity? = dao.getHabitOnce(habitId)
    suspend fun getActiveHabitsOnce(): List<HabitEntity> = dao.getAllHabitsOnce().filter { it.isActive }
    suspend fun deleteHabit(habitId: Long) = dao.deleteHabit(habitId)

    suspend fun toggleHabitForDate(habitId: Long, dateIso: String) {
        val existing = dao.getHabitLog(habitId, dateIso)
        if (existing != null && existing.completed) {
            dao.deleteHabitLog(habitId, dateIso)
        } else {
            dao.insertHabitLog(
                HabitLogEntity(
                    id = existing?.id ?: 0L,
                    habitId = habitId,
                    dateIso = dateIso,
                    completed = true,
                    completedAtMillis = System.currentTimeMillis(),
                ),
            )
        }
    }

    suspend fun saveTask(task: DailyTaskEntity): Long = dao.insertTask(task)
    suspend fun getTaskOnce(taskId: Long): DailyTaskEntity? = dao.getTaskOnce(taskId)
    suspend fun getAllTasksOnce(): List<DailyTaskEntity> = dao.getAllTasksOnce()
    suspend fun toggleTask(task: DailyTaskEntity, dateIso: String = CalendarEngine.todayIso()) {
        val existingLog = dao.getTaskLog(task.id, dateIso)
        val currentlyDone = existingLog?.completed ?: (task.recurrence == "None" && task.dateIso == dateIso && task.isCompleted)
        if (currentlyDone) {
            dao.deleteTaskLog(task.id, dateIso)
            if (task.isCompleted && (task.recurrence == "None" || task.dateIso == dateIso)) {
                dao.updateTask(task.copy(isCompleted = false))
            }
        } else {
            dao.insertTaskLog(
                TaskLogEntity(
                    id = existingLog?.id ?: 0L,
                    taskId = task.id,
                    dateIso = dateIso,
                    completed = true,
                    completedAtMillis = System.currentTimeMillis(),
                ),
            )
            if (task.recurrence == "None" && !task.isCompleted) {
                dao.updateTask(task.copy(isCompleted = true))
            }
        }
    }

    suspend fun deleteTask(taskId: Long) = dao.deleteTask(taskId)

    suspend fun logFocusSession(
        taskTitle: String,
        durationMinutes: Int,
        modeLabel: String,
        completedAtEpochMillis: Long = System.currentTimeMillis(),
    ) {
        val completionCal = GregorianCalendar().apply { timeInMillis = completedAtEpochMillis }
        dao.insertFocusSession(
            FocusSessionEntity(
                taskTitle = taskTitle.ifBlank { "Deep focus session" },
                dateIso = CalendarEngine.calendarToIso(completionCal),
                durationMinutes = durationMinutes.coerceAtLeast(1),
                modeLabel = modeLabel.ifBlank { "Pomodoro" },
                completedAtMillis = completedAtEpochMillis,
            ),
        )
    }

    suspend fun completeFocusTimerSession(
        sessionId: String,
        taskTitle: String,
        durationMinutes: Int,
        modeLabel: String,
        totalSeconds: Int,
        completedAtEpochMillis: Long,
    ): Boolean {
        val claimed = prefsRepo.claimFocusTimerCompletion(sessionId, totalSeconds)
        if (!claimed) return false
        logFocusSession(
            taskTitle = taskTitle,
            durationMinutes = durationMinutes,
            modeLabel = modeLabel,
            completedAtEpochMillis = completedAtEpochMillis,
        )
        return true
    }

    suspend fun saveJournalEntry(entry: JournalEntryEntity): Long = dao.insertJournalEntry(entry)
    suspend fun deleteJournalEntry(entryId: Long) = dao.deleteJournalEntry(entryId)

    suspend fun saveVisionItem(item: VisionItemEntity): Long = dao.insertVisionItem(item)

    suspend fun updateVisionItemImage(item: VisionItemEntity, newImageUri: String) {
        val oldUri = item.imageUri
        dao.insertVisionItem(item.copy(imageUri = newImageUri))
        if (oldUri.isNotBlank() && oldUri != newImageUri) {
            deleteUnreferencedVisionFile(oldUri)
        }
    }

    suspend fun deleteVisionItem(itemId: Long) {
        val existing = dao.getVisionItemOnce(itemId)
        dao.deleteVisionItem(itemId)
        val uri = existing?.imageUri.orEmpty()
        if (uri.isNotBlank()) {
            deleteUnreferencedVisionFile(uri)
        }
    }

    private suspend fun deleteUnreferencedVisionFile(uriString: String) {
        val stillReferenced = dao.getAllVisionItemsOnce().any { it.imageUri == uriString }
        if (stillReferenced) return
        withContext(Dispatchers.IO) {
            resolveInternalVisionFile(uriString)?.takeIf { it.exists() }?.delete()
        }
    }

    private fun resolveInternalVisionFile(uriString: String): File? {
        if (!uriString.startsWith("file:", ignoreCase = true)) return null
        val path = runCatching { Uri.parse(uriString).path }.getOrNull() ?: return null
        val visionDir = File(appContext.filesDir, "vision").canonicalFile
        val targetFile = File(path).canonicalFile
        val parentDir = targetFile.parentFile ?: return null
        return if (parentDir == visionDir) targetFile else null
    }

    private suspend fun cleanupOrphanedVisionFiles(retainedUris: Set<String>) {
        withContext(Dispatchers.IO) {
            val visionDir = File(appContext.filesDir, "vision")
            if (!visionDir.exists()) return@withContext
            val retainedPaths = retainedUris.mapNotNull { resolveInternalVisionFile(it)?.canonicalPath }.toSet()
            visionDir.listFiles()?.forEach { file ->
                if (file.canonicalPath !in retainedPaths) {
                    file.delete()
                }
            }
        }
    }

    private suspend fun deleteAllVisionFiles() {
        withContext(Dispatchers.IO) {
            val visionDir = File(appContext.filesDir, "vision")
            if (visionDir.exists()) {
                visionDir.deleteRecursively()
            }
        }
    }

    suspend fun saveLifeBalance(entry: LifeBalanceEntity): Long = dao.insertLifeBalance(entry)

    suspend fun saveCapsule(capsule: FutureCapsuleEntity): Long = dao.insertCapsule(capsule)
    suspend fun deleteCapsule(capsuleId: Long) = dao.deleteCapsule(capsuleId)
    suspend fun markCapsuleOpened(capsule: FutureCapsuleEntity) {
        if (!capsule.isOpened) {
            dao.updateCapsule(
                capsule.copy(
                    isOpened = true,
                    openedDateIso = CalendarEngine.todayIso(),
                ),
            )
        }
    }

    suspend fun saveQuarterlyReset(reset: QuarterlyResetEntity): Long {
        val existing = dao.getQuarterlyResetByKey(reset.quarterKey)
        val resolved = if (existing != null) reset.copy(id = existing.id) else reset
        return dao.insertQuarterlyReset(resolved)
    }

    suspend fun saveDailyReflection(dateIso: String, reflection: String) {
        val existing = dao.getAllDayNotesOnce().firstOrNull { it.dateIso == dateIso }
        dao.upsertDayNote(
            DayNoteEntity(
                dateIso = dateIso,
                quickNote = existing?.quickNote.orEmpty(),
                dailyReflection = reflection,
                isRestDay = existing?.isRestDay ?: false,
            ),
        )
    }

    suspend fun saveQuickNote(dateIso: String, quickNote: String) {
        val existing = dao.getAllDayNotesOnce().firstOrNull { it.dateIso == dateIso }
        dao.upsertDayNote(
            DayNoteEntity(
                dateIso = dateIso,
                quickNote = quickNote,
                dailyReflection = existing?.dailyReflection.orEmpty(),
                isRestDay = existing?.isRestDay ?: false,
            ),
        )
    }

    suspend fun toggleRestDay(dateIso: String) {
        val existing = dao.getAllDayNotesOnce().firstOrNull { it.dateIso == dateIso }
        dao.upsertDayNote(
            DayNoteEntity(
                dateIso = dateIso,
                quickNote = existing?.quickNote.orEmpty(),
                dailyReflection = existing?.dailyReflection.orEmpty(),
                isRestDay = !(existing?.isRestDay ?: false),
            ),
        )
    }

    suspend fun exportBackupBundle(recordTimestamp: Boolean = true): YearOsBackupBundle {
        val now = System.currentTimeMillis()
        if (recordTimestamp) {
            prefsRepo.recordBackupTimestamp(now)
        }
        return YearOsBackupBundle(
            exportedAtMillis = now,
            preferences = prefsRepo.getPreferencesOnce(),
            goals = dao.getAllGoalsOnce(),
            milestones = dao.getAllMilestonesOnce(),
            habits = dao.getAllHabitsOnce(),
            habitLogs = dao.getAllHabitLogsOnce(),
            dailyTasks = dao.getAllTasksOnce(),
            taskLogs = dao.getAllTaskLogsOnce(),
            focusSessions = dao.getAllFocusSessionsOnce(),
            journalEntries = dao.getAllJournalEntriesOnce(),
            visionItems = dao.getAllVisionItemsOnce(),
            lifeBalanceEntries = dao.getAllLifeBalanceOnce(),
            futureCapsules = dao.getAllCapsulesOnce(),
            quarterlyResets = dao.getAllResetsOnce(),
            dayNotes = dao.getAllDayNotesOnce(),
        )
    }

    suspend fun exportMarkdownReport(): String {
        val bundle = exportBackupBundle(recordTimestamp = false)
        val sb = StringBuilder()
        sb.appendLine("# YearOS Personal Archive")
        sb.appendLine("Exported: ${CalendarEngine.formatMillisDateTime(bundle.exportedAtMillis)}")
        if (bundle.preferences.userName.isNotBlank()) {
            sb.appendLine("Name: ${bundle.preferences.userName}")
        }
        sb.appendLine()
        sb.appendLine("## Goals (${bundle.goals.size})")
        bundle.goals.forEach { g ->
            val status = if (g.isCompleted) "[x]" else "[ ]"
            sb.appendLine("- $status ${g.title} (${g.category}, target ${g.dueDateIso})")
            bundle.milestones.filter { it.goalId == g.id }.forEach { m ->
                val mStatus = if (m.isCompleted) "[x]" else "[ ]"
                sb.appendLine("  - $mStatus ${m.title} (${m.dueDateIso})")
            }
        }
        sb.appendLine()
        sb.appendLine("## Habits (${bundle.habits.size})")
        bundle.habits.forEach { h ->
            sb.appendLine("- ${h.title} (${h.timeOfDay}, reminder ${h.reminderTime})")
        }
        sb.appendLine()
        sb.appendLine("## Journal Entries (${bundle.journalEntries.size})")
        bundle.journalEntries.forEach { j ->
            sb.appendLine("### ${j.dateIso} · ${j.mood}")
            sb.appendLine(j.content)
            if (j.gratitudeNote.isNotBlank()) sb.appendLine("Gratitude: ${j.gratitudeNote}")
            sb.appendLine()
        }
        sb.appendLine("## Future Self Capsules (${bundle.futureCapsules.size})")
        bundle.futureCapsules.forEach { c ->
            sb.appendLine("- ${c.title} (written ${c.writtenDateIso}, unlocks ${c.unlockDateIso})")
        }
        return sb.toString()
    }

    suspend fun restoreFromBackup(bundle: YearOsBackupBundle) {
        require(bundle.formatVersion in 1..YearOsBackupBundle.CURRENT_FORMAT_VERSION) {
            "Unsupported backup format version (${bundle.formatVersion})"
        }

        val validGoals = bundle.goals.filter { it.title.isNotBlank() }
        val goalIds = validGoals.map { it.id }.toSet()
        val validMilestones = bundle.milestones.filter { it.title.isNotBlank() && it.goalId in goalIds }
        val validHabits = bundle.habits
            .filter { it.title.isNotBlank() }
            .map { habit ->
                if (habit.linkedGoalId != null && habit.linkedGoalId !in goalIds) {
                    habit.copy(linkedGoalId = null)
                } else {
                    habit
                }
            }
        val habitIds = validHabits.map { it.id }.toSet()
        val validHabitLogs = bundle.habitLogs.filter { it.habitId in habitIds }
        val validTasks = bundle.dailyTasks
            .filter { it.title.isNotBlank() }
            .map { task ->
                if (task.linkedGoalId != null && task.linkedGoalId !in goalIds) {
                    task.copy(linkedGoalId = null)
                } else {
                    task
                }
            }
        val taskIds = validTasks.map { it.id }.toSet()
        val validTaskLogs = if (bundle.taskLogs.isNotEmpty()) {
            bundle.taskLogs.filter { it.taskId in taskIds }
        } else {
            validTasks
                .filter { it.isCompleted }
                .map { task ->
                    TaskLogEntity(
                        taskId = task.id,
                        dateIso = task.dateIso,
                        completed = true,
                        completedAtMillis = task.createdAtMillis,
                    )
                }
        }
        val validVisionItems = bundle.visionItems.map { item ->
            if (item.linkedGoalId != null && item.linkedGoalId !in goalIds) {
                item.copy(linkedGoalId = null)
            } else {
                item
            }
        }

        db.withTransaction {
            clearDatabaseTables()
            validGoals.forEach { dao.insertGoal(it) }
            validMilestones.forEach { dao.insertMilestone(it) }
            validHabits.forEach { dao.insertHabit(it) }
            validHabitLogs.forEach { dao.insertHabitLog(it) }
            validTasks.forEach { dao.insertTask(it) }
            validTaskLogs.forEach { dao.insertTaskLog(it) }
            bundle.focusSessions.forEach { dao.insertFocusSession(it) }
            bundle.journalEntries.filter { it.content.isNotBlank() }.forEach { dao.insertJournalEntry(it) }
            validVisionItems.forEach { dao.insertVisionItem(it) }
            bundle.lifeBalanceEntries.forEach { dao.insertLifeBalance(it) }
            bundle.futureCapsules.filter { it.title.isNotBlank() }.forEach { dao.insertCapsule(it) }
            bundle.quarterlyResets.forEach { dao.insertQuarterlyReset(it) }
            bundle.dayNotes.forEach { dao.upsertDayNote(it) }
        }
        cleanupOrphanedVisionFiles(validVisionItems.map { it.imageUri }.toSet())
        ReminderScheduler.cancelFocusCompletion(appContext)
        prefsRepo.saveFocusTimerState(FocusTimerPersistedState())
        prefsRepo.restoreSnapshot(bundle.preferences)
    }

    suspend fun deleteAllLocalData() {
        db.withTransaction {
            clearDatabaseTables()
        }
        deleteAllVisionFiles()
        prefsRepo.clearAll()
    }

    private suspend fun clearDatabaseTables() {
        dao.clearMilestones()
        dao.clearGoals()
        dao.clearHabitLogs()
        dao.clearHabits()
        dao.clearTaskLogs()
        dao.clearTasks()
        dao.clearFocusSessions()
        dao.clearJournalEntries()
        dao.clearVisionItems()
        dao.clearLifeBalance()
        dao.clearCapsules()
        dao.clearQuarterlyResets()
        dao.clearDayNotes()
    }
}
