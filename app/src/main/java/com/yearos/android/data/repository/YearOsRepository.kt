package com.yearos.android.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.annotation.VisibleForTesting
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
import com.yearos.android.util.SupportedImageFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.io.File
import java.io.IOException
import java.util.GregorianCalendar

open class BackupValidationException(message: String) : IllegalArgumentException(message)
class BackupUnsupportedVersionException(version: Int) :
    BackupValidationException("Unsupported backup format version ($version)")
class BackupSizeExceededException(message: String) : BackupValidationException(message)
class BackupIoException(message: String, cause: Throwable? = null) : IOException(message, cause)

data class ValidatedBackupPlan(
    val formatVersion: Int,
    val exportedAtMillis: Long,
    val preferences: UserPreferencesSnapshot,
    val goals: List<GoalEntity>,
    val milestones: List<MilestoneEntity>,
    val habits: List<HabitEntity>,
    val habitLogs: List<HabitLogEntity>,
    val dailyTasks: List<DailyTaskEntity>,
    val taskLogs: List<TaskLogEntity>,
    val focusSessions: List<FocusSessionEntity>,
    val journalEntries: List<JournalEntryEntity>,
    val visionItems: List<VisionItemEntity>,
    val lifeBalanceEntries: List<LifeBalanceEntity>,
    val futureCapsules: List<FutureCapsuleEntity>,
    val quarterlyResets: List<QuarterlyResetEntity>,
    val dayNotes: List<DayNoteEntity>,
    val embeddedVisionImages: Map<String, String>,
    val omittedOrphansCount: Int,
    val missingImagesCount: Int,
)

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
    val embeddedVisionImages: Map<String, String> = emptyMap(),
) {
    companion object {
        const val CURRENT_FORMAT_VERSION = 2
        const val MAX_BACKUP_FILE_BYTES = 25 * 1024 * 1024L
        const val MAX_SINGLE_VISION_IMAGE_BYTES = 750 * 1024
        const val MAX_TOTAL_VISION_IMAGE_BYTES = 12 * 1024 * 1024
        const val MAX_IMAGE_DIMENSION_PX = 8192
    }
}

data class IdempotentInsertResult(
    val entityId: Long,
    val wasAlreadyPresent: Boolean,
)

class YearOsRepository(
    private val db: YearOsDatabase,
    private val prefsRepo: UserPreferencesRepository,
    private val appContext: Context,
) {
    private val dao = db.dao()
    private val recoveryCoordinator = BackupRecoveryCoordinator(db, dao, prefsRepo, appContext)

    @VisibleForTesting
    internal var onOnboardingAfterProfileWrite: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onOnboardingAfterGoalWrite: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal var onOnboardingAfterHabitWrite: (suspend () -> Unit)? = null

    @VisibleForTesting
    internal fun setRestoreFaultPointHook(hook: (suspend (RestoreFaultPoint) -> Unit)?) {
        recoveryCoordinator.onRestoreFaultPoint = hook
    }

    @VisibleForTesting
    internal fun setTimerCancelOverride(hook: (suspend () -> Unit)?) {
        recoveryCoordinator.timerCancelOverride = hook
    }

    val goals: Flow<List<GoalEntity>> = dao.observeActiveGoals()
    val allGoals: Flow<List<GoalEntity>> = dao.observeAllGoals()
    val milestones: Flow<List<MilestoneEntity>> = dao.observeAllMilestones()
    val habits: Flow<List<HabitEntity>> = dao.observeActiveHabits()
    val allHabits: Flow<List<HabitEntity>> = dao.observeAllHabits()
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

    suspend fun reconcilePendingRestoreIfNeeded() {
        globalMutationMutex.withLock {
            reconcileLocked()
        }
    }

    suspend fun <T> withWorkerCoordinationLock(block: suspend () -> T): T {
        return globalMutationMutex.withLock {
            reconcileLocked()
            block()
        }
    }

    private suspend fun <T> withMutationLock(block: suspend () -> T): T {
        return globalMutationMutex.withLock {
            reconcileLocked()
            block()
        }
    }

    private suspend fun reconcileLocked() {
        if (recoveryCoordinator.hasPendingRecoveryJournal()) {
            recoveryCoordinator.reconcilePendingRestoreIfNeededLocked(::clearDatabaseTables)
        }
    }

    // Onboarding (REG-03): atomic/recoverable idempotent setup
    suspend fun completeOnboardingSetup(
        setupToken: String,
        userName: String,
        priorities: List<String>,
        firstGoalTitle: String,
        firstHabitTitle: String,
    ): Pair<Long?, Long?> = withMutationLock {
        val normalizedName = userName.trim()
        val cleanGoalTitle = firstGoalTitle.trim()
        val cleanHabitTitle = firstHabitTitle.trim()
        val year = CalendarEngine.currentYear()
        val expectedWhy = "Started during $year YearOS setup"

        prefsRepo.saveOnboardingProfilePending(setupToken, normalizedName, priorities)
        onOnboardingAfterProfileWrite?.invoke()

        val checkpoint = prefsRepo.getOnboardingCheckpoint()
        val goalId: Long? = if (cleanGoalTitle.isNotBlank()) {
            val resolvedGoalId = db.withTransaction {
                val existingByCheckpoint = if (checkpoint.pendingToken == setupToken && checkpoint.seedGoalId > 0L) {
                    dao.getGoalOnce(checkpoint.seedGoalId)
                } else {
                    null
                }
                val existing = existingByCheckpoint ?: dao.getAllGoalsOnce().firstOrNull {
                    it.title == cleanGoalTitle &&
                        it.whyNote == expectedWhy &&
                        it.targetYear == year
                }
                existing?.id ?: dao.insertGoal(
                    GoalEntity(
                        title = cleanGoalTitle,
                        category = mapPriorityToGoalCategory(priorities.firstOrNull()),
                        targetYear = year,
                        dueDateIso = "$year-12-31",
                        whyNote = expectedWhy,
                    ),
                )
            }
            prefsRepo.recordOnboardingSeedIds(setupToken, resolvedGoalId, null)
            resolvedGoalId
        } else {
            null
        }
        onOnboardingAfterGoalWrite?.invoke()

        val habitId: Long? = if (cleanHabitTitle.isNotBlank()) {
            val resolvedHabitId = db.withTransaction {
                val existingByCheckpoint = if (checkpoint.pendingToken == setupToken && checkpoint.seedHabitId > 0L) {
                    dao.getHabitOnce(checkpoint.seedHabitId)
                } else {
                    null
                }
                val existing = existingByCheckpoint ?: dao.getAllHabitsOnce().firstOrNull {
                    it.title == cleanHabitTitle &&
                        it.linkedGoalId == goalId &&
                        it.timeOfDay == "Morning" &&
                        it.reminderTime == "07:30"
                }
                existing?.id ?: dao.insertHabit(
                    HabitEntity(
                        title = cleanHabitTitle,
                        timeOfDay = "Morning",
                        reminderTime = "07:30",
                        linkedGoalId = goalId,
                        startDateIso = CalendarEngine.todayIso(),
                    ),
                )
            }
            prefsRepo.recordOnboardingSeedIds(setupToken, goalId, resolvedHabitId)
            resolvedHabitId
        } else {
            null
        }
        onOnboardingAfterHabitWrite?.invoke()

        prefsRepo.completeOnboardingAtomically(
            setupToken = setupToken,
            userName = normalizedName,
            priorities = priorities,
            goalId = goalId,
            habitId = habitId,
        )
        goalId to habitId
    }

    private fun mapPriorityToGoalCategory(priority: String?): String = when {
        priority.isNullOrBlank() -> "Growth"
        priority.contains("Health", ignoreCase = true) -> "Health"
        priority.contains("Career", ignoreCase = true) -> "Career"
        priority.contains("Finance", ignoreCase = true) -> "Finance"
        priority.contains("Relationship", ignoreCase = true) -> "Relationships"
        else -> "Growth"
    }

    // Goals & Milestones (REG-04 fresh transactional reads)
    suspend fun saveGoal(goal: GoalEntity): Long = withMutationLock {
        if (goal.id == 0L) {
            dao.insertGoal(goal)
        } else {
            db.withTransaction {
                val fresh = dao.getGoalOnce(goal.id)
                    ?: throw IllegalStateException("Goal no longer exists.")
                dao.updateGoal(
                    fresh.copy(
                        title = goal.title,
                        category = goal.category,
                        targetYear = goal.targetYear,
                        dueDateIso = goal.dueDateIso,
                        whyNote = goal.whyNote,
                    ),
                )
                fresh.id
            }
        }
    }

    suspend fun saveOrUpdateGoalFields(
        id: Long,
        title: String,
        category: String,
        targetYear: Int,
        dueDateIso: String,
        whyNote: String,
    ): Long = withMutationLock {
        db.withTransaction {
            if (id == 0L) {
                dao.insertGoal(
                    GoalEntity(
                        title = title,
                        category = category,
                        targetYear = targetYear,
                        dueDateIso = dueDateIso,
                        whyNote = whyNote,
                    ),
                )
            } else {
                val fresh = dao.getGoalOnce(id)
                    ?: throw IllegalStateException("Goal no longer exists.")
                dao.updateGoal(
                    fresh.copy(
                        title = title,
                        category = category,
                        targetYear = targetYear,
                        dueDateIso = dueDateIso,
                        whyNote = whyNote,
                    ),
                )
                fresh.id
            }
        }
    }

    suspend fun updateGoal(goal: GoalEntity) = withMutationLock {
        db.withTransaction {
            val fresh = dao.getGoalOnce(goal.id) ?: return@withTransaction
            dao.updateGoal(
                fresh.copy(
                    title = goal.title,
                    category = goal.category,
                    targetYear = goal.targetYear,
                    dueDateIso = goal.dueDateIso,
                    whyNote = goal.whyNote,
                    isCompleted = goal.isCompleted,
                    completedDateIso = goal.completedDateIso,
                    isArchived = goal.isArchived,
                ),
            )
        }
    }

    suspend fun toggleGoalComplete(goalId: Long): Boolean = withMutationLock {
        db.withTransaction {
            val fresh = dao.getGoalOnce(goalId) ?: return@withTransaction false
            val next = !fresh.isCompleted
            dao.updateGoal(
                fresh.copy(
                    isCompleted = next,
                    completedDateIso = if (next) CalendarEngine.todayIso() else null,
                ),
            )
            true
        }
    }

    suspend fun toggleGoalComplete(goal: GoalEntity): Boolean = toggleGoalComplete(goal.id)

    suspend fun archiveGoal(goalId: Long) = withMutationLock {
        db.withTransaction {
            val fresh = dao.getGoalOnce(goalId) ?: return@withTransaction
            if (!fresh.isArchived) {
                dao.updateGoal(fresh.copy(isArchived = true))
            }
        }
    }

    suspend fun archiveGoal(goal: GoalEntity) = archiveGoal(goal.id)

    suspend fun unarchiveGoal(goalId: Long) = withMutationLock {
        db.withTransaction {
            val fresh = dao.getGoalOnce(goalId) ?: return@withTransaction
            if (fresh.isArchived) {
                dao.updateGoal(fresh.copy(isArchived = false))
            }
        }
    }

    suspend fun unarchiveGoal(goal: GoalEntity) = unarchiveGoal(goal.id)

    suspend fun deleteGoal(goalId: Long) = withMutationLock {
        db.withTransaction {
            dao.clearGoalLinkFromHabits(goalId)
            dao.clearGoalLinkFromTasks(goalId)
            dao.clearGoalLinkFromVisionItems(goalId)
            dao.deleteGoal(goalId)
        }
    }

    suspend fun saveMilestone(milestone: MilestoneEntity): Long = withMutationLock {
        db.withTransaction {
            val id = dao.insertMilestone(milestone)
            syncGoalCompletionFromMilestones(milestone.goalId)
            id
        }
    }

    suspend fun restoreMilestone(milestone: MilestoneEntity): Long = withMutationLock {
        db.withTransaction {
            if (dao.getGoalOnce(milestone.goalId) == null) return@withTransaction 0L
            val id = dao.insertMilestone(milestone)
            syncGoalCompletionFromMilestones(milestone.goalId)
            id
        }
    }

    suspend fun toggleMilestone(milestoneId: Long): Boolean = withMutationLock {
        db.withTransaction {
            val fresh = dao.getMilestoneOnce(milestoneId) ?: return@withTransaction false
            val next = !fresh.isCompleted
            dao.updateMilestone(
                fresh.copy(
                    isCompleted = next,
                    completedDateIso = if (next) CalendarEngine.todayIso() else null,
                ),
            )
            syncGoalCompletionFromMilestones(fresh.goalId)
            true
        }
    }

    suspend fun toggleMilestone(milestone: MilestoneEntity): Boolean = toggleMilestone(milestone.id)

    suspend fun deleteMilestone(milestone: MilestoneEntity) = withMutationLock {
        db.withTransaction {
            val fresh = dao.getMilestoneOnce(milestone.id) ?: return@withTransaction
            dao.deleteMilestone(fresh.id)
            syncGoalCompletionFromMilestones(fresh.goalId)
        }
    }

    private suspend fun syncGoalCompletionFromMilestones(goalId: Long) {
        val goal = dao.getGoalOnce(goalId) ?: return
        val list = dao.getMilestonesForGoalOnce(goalId)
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

    // Habits
    suspend fun saveHabit(habit: HabitEntity): Long = withMutationLock {
        if (habit.id == 0L) {
            dao.insertHabit(habit)
        } else {
            db.withTransaction {
                val fresh = dao.getHabitOnce(habit.id)
                    ?: throw IllegalStateException("Habit no longer exists.")
                dao.updateHabit(
                    habit.copy(
                        createdAtMillis = fresh.createdAtMillis,
                    ),
                )
                fresh.id
            }
        }
    }

    suspend fun getHabitOnce(habitId: Long): HabitEntity? = dao.getHabitOnce(habitId)
    suspend fun getActiveHabitsOnce(): List<HabitEntity> = dao.getAllHabitsOnce().filter { it.isActive }

    suspend fun setHabitActive(habitId: Long, isActive: Boolean) = withMutationLock {
        db.withTransaction {
            val fresh = dao.getHabitOnce(habitId) ?: return@withTransaction
            if (fresh.isActive != isActive) {
                dao.updateHabit(fresh.copy(isActive = isActive))
            }
        }
    }

    suspend fun setHabitActive(habit: HabitEntity, isActive: Boolean) = setHabitActive(habit.id, isActive)

    suspend fun deleteHabit(habitId: Long) = withMutationLock {
        dao.deleteHabit(habitId)
    }

    suspend fun toggleHabitForDate(habitId: Long, dateIso: String) = withMutationLock {
        db.withTransaction {
            if (dao.getHabitOnce(habitId) == null) return@withTransaction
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
    }

    // Tasks
    suspend fun saveTask(task: DailyTaskEntity): Long = withMutationLock {
        dao.insertTask(task)
    }

    suspend fun getTaskOnce(taskId: Long): DailyTaskEntity? = dao.getTaskOnce(taskId)
    suspend fun getAllTasksOnce(): List<DailyTaskEntity> = dao.getAllTasksOnce()

    suspend fun toggleTask(task: DailyTaskEntity, dateIso: String = CalendarEngine.todayIso()) = withMutationLock {
        db.withTransaction {
            val freshTask = dao.getTaskOnce(task.id) ?: return@withTransaction
            val existingLog = dao.getTaskLog(freshTask.id, dateIso)
            val currentlyDone = existingLog?.completed
                ?: (freshTask.recurrence == "None" && freshTask.dateIso == dateIso && freshTask.isCompleted)
            if (currentlyDone) {
                dao.deleteTaskLog(freshTask.id, dateIso)
                if (freshTask.isCompleted && (freshTask.recurrence == "None" || freshTask.dateIso == dateIso)) {
                    dao.updateTask(freshTask.copy(isCompleted = false))
                }
            } else {
                dao.insertTaskLog(
                    TaskLogEntity(
                        id = existingLog?.id ?: 0L,
                        taskId = freshTask.id,
                        dateIso = dateIso,
                        completed = true,
                        completedAtMillis = System.currentTimeMillis(),
                    ),
                )
                if (freshTask.recurrence == "None" && !freshTask.isCompleted) {
                    dao.updateTask(freshTask.copy(isCompleted = true))
                }
            }
        }
    }

    suspend fun deleteTask(taskId: Long) = withMutationLock {
        dao.deleteTask(taskId)
    }

    // Focus
    suspend fun logFocusSession(
        taskTitle: String,
        durationMinutes: Int,
        modeLabel: String,
        completedAtEpochMillis: Long = System.currentTimeMillis(),
        sessionId: String? = null,
    ) = withMutationLock {
        val completionCal = GregorianCalendar().apply { timeInMillis = completedAtEpochMillis }
        val isBreak = modeLabel.equals("Break", ignoreCase = true)
        dao.insertFocusSession(
            FocusSessionEntity(
                taskTitle = taskTitle.ifBlank { if (isBreak) "Rest Break" else "Deep focus session" },
                dateIso = CalendarEngine.calendarToIso(completionCal),
                durationMinutes = durationMinutes.coerceAtLeast(1),
                modeLabel = modeLabel.ifBlank { "Pomodoro" },
                completedAtMillis = completedAtEpochMillis,
                sessionId = sessionId?.takeIf { it.isNotBlank() },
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
    ): Boolean = withMutationLock {
        val cleanSessionId = sessionId.trim()
        if (cleanSessionId.isBlank()) return@withMutationLock false

        val timer = prefsRepo.focusTimerFlow.first()
        val matchesActive = timer.sessionId == cleanSessionId
        val matchesLegacyRunning = timer.sessionId.isEmpty() && timer.isRunning && cleanSessionId.startsWith("legacy_")
        val existingSession = dao.getFocusSessionBySessionId(cleanSessionId)
        if (!matchesActive && !matchesLegacyRunning && existingSession == null) {
            return@withMutationLock false
        }

        val isBreak = modeLabel.equals("Break", ignoreCase = true)
        val completionCal = GregorianCalendar().apply { timeInMillis = completedAtEpochMillis }
        if (existingSession == null) {
            db.withTransaction {
                if (dao.getFocusSessionBySessionId(cleanSessionId) == null) {
                    dao.insertFocusSessionIfAbsent(
                        FocusSessionEntity(
                            taskTitle = taskTitle.ifBlank { if (isBreak) "Rest Break" else "Deep focus session" },
                            dateIso = CalendarEngine.calendarToIso(completionCal),
                            durationMinutes = durationMinutes.coerceAtLeast(1),
                            modeLabel = modeLabel.ifBlank { "Pomodoro" },
                            completedAtMillis = completedAtEpochMillis,
                            sessionId = cleanSessionId,
                        ),
                    )
                }
            }
        }
        prefsRepo.claimFocusTimerCompletion(cleanSessionId, totalSeconds)
    }

    // Journal (REG-05)
    suspend fun saveJournalEntry(entry: JournalEntryEntity): Long = withMutationLock {
        dao.insertJournalEntry(entry)
    }

    suspend fun saveJournalEntryIdempotent(entry: JournalEntryEntity): IdempotentInsertResult =
        withMutationLock {
            db.withTransaction {
                if (entry.id > 0L) {
                    val fresh = dao.getJournalEntryOnce(entry.id)
                        ?: throw IllegalStateException("Journal entry no longer exists.")
                    dao.insertJournalEntry(
                        fresh.copy(
                            mood = entry.mood,
                            content = entry.content,
                            gratitudeNote = entry.gratitudeNote,
                        ),
                    )
                    IdempotentInsertResult(fresh.id, wasAlreadyPresent = false)
                } else {
                    val existing = dao.findMatchingJournalEntry(
                        dateIso = entry.dateIso,
                        mood = entry.mood,
                        promptText = entry.promptText,
                        content = entry.content,
                        gratitudeNote = entry.gratitudeNote,
                        createdAtMillis = entry.createdAtMillis,
                    )
                    if (existing != null) {
                        IdempotentInsertResult(existing.id, wasAlreadyPresent = true)
                    } else {
                        val insertedId = dao.insertJournalEntry(entry)
                        IdempotentInsertResult(insertedId, wasAlreadyPresent = false)
                    }
                }
            }
        }

    suspend fun findMatchingJournalEntryOnce(
        dateIso: String,
        mood: String,
        promptText: String,
        content: String,
        gratitudeNote: String,
        createdAtMillis: Long,
    ): JournalEntryEntity? = dao.findMatchingJournalEntry(
        dateIso = dateIso,
        mood = mood,
        promptText = promptText,
        content = content,
        gratitudeNote = gratitudeNote,
        createdAtMillis = createdAtMillis,
    )

    suspend fun hasCommittedPendingJournal(
        content: String,
        gratitudeNote: String,
        createdAtMillis: Long,
    ): Boolean {
        if (createdAtMillis <= 0L) return false
        val cleanContent = content.trim()
        val cleanGratitude = gratitudeNote.trim()
        return dao.getAllJournalEntriesOnce().any {
            it.createdAtMillis == createdAtMillis &&
                it.content == cleanContent &&
                it.gratitudeNote == cleanGratitude
        }
    }

    suspend fun deleteJournalEntry(entryId: Long) = withMutationLock {
        dao.deleteJournalEntry(entryId)
    }

    // Vision Board (REG-04 fresh transactional updates)
    suspend fun saveVisionItem(item: VisionItemEntity): Long = withMutationLock {
        dao.insertVisionItem(item)
    }

    suspend fun updateVisionItemImage(itemId: Long, newImageUri: String) = withMutationLock {
        var oldUri = ""
        val updated = db.withTransaction {
            val fresh = dao.getVisionItemOnce(itemId) ?: return@withTransaction false
            oldUri = fresh.imageUri
            dao.insertVisionItem(fresh.copy(imageUri = newImageUri))
            true
        }
        if (updated && oldUri.isNotBlank() && oldUri != newImageUri) {
            deleteUnreferencedVisionFile(oldUri)
        }
    }

    suspend fun updateVisionItemImage(item: VisionItemEntity, newImageUri: String) =
        updateVisionItemImage(item.id, newImageUri)

    suspend fun deleteVisionItem(itemId: Long) = withMutationLock {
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

    private suspend fun deleteAllVisionFiles() {
        withContext(Dispatchers.IO) {
            val visionDir = File(appContext.filesDir, "vision")
            if (visionDir.exists()) {
                visionDir.deleteRecursively()
            }
        }
    }

    // Life Balance
    suspend fun saveLifeBalance(entry: LifeBalanceEntity): Long = withMutationLock {
        dao.insertLifeBalance(entry)
    }

    // Future Capsules (REG-04 & REG-05)
    suspend fun saveCapsule(capsule: FutureCapsuleEntity): Long = withMutationLock {
        dao.insertCapsule(capsule)
    }

    suspend fun saveCapsuleIdempotent(capsule: FutureCapsuleEntity): IdempotentInsertResult =
        withMutationLock {
            db.withTransaction {
                val existing = dao.findMatchingCapsule(
                    title = capsule.title,
                    letterBody = capsule.letterBody,
                    promise = capsule.promise,
                    writtenDateIso = capsule.writtenDateIso,
                    unlockDateIso = capsule.unlockDateIso,
                    createdAtMillis = capsule.createdAtMillis,
                )
                if (existing != null) {
                    IdempotentInsertResult(existing.id, wasAlreadyPresent = true)
                } else {
                    val insertedId = dao.insertCapsule(capsule)
                    IdempotentInsertResult(insertedId, wasAlreadyPresent = false)
                }
            }
        }

    suspend fun findMatchingCapsuleOnce(
        title: String,
        letterBody: String,
        promise: String,
        writtenDateIso: String,
        unlockDateIso: String,
        createdAtMillis: Long,
    ): FutureCapsuleEntity? = dao.findMatchingCapsule(
        title = title,
        letterBody = letterBody,
        promise = promise,
        writtenDateIso = writtenDateIso,
        unlockDateIso = unlockDateIso,
        createdAtMillis = createdAtMillis,
    )

    suspend fun hasCommittedPendingCapsule(
        title: String,
        letterBody: String,
        promise: String,
        unlockDateIso: String,
        createdAtMillis: Long,
    ): Boolean {
        if (createdAtMillis <= 0L) return false
        val cleanTitle = title.trim()
        val cleanBody = letterBody.trim()
        val cleanPromise = promise.trim()
        val cleanUnlock = unlockDateIso.trim()
        return dao.getAllCapsulesOnce().any {
            it.createdAtMillis == createdAtMillis &&
                it.title == cleanTitle &&
                it.letterBody == cleanBody &&
                it.promise == cleanPromise &&
                it.unlockDateIso == cleanUnlock
        }
    }

    suspend fun deleteCapsule(capsuleId: Long) = withMutationLock {
        dao.deleteCapsule(capsuleId)
    }

    suspend fun markCapsuleOpened(capsuleId: Long) = withMutationLock {
        db.withTransaction {
            val fresh = dao.getCapsuleOnce(capsuleId) ?: return@withTransaction
            if (!fresh.isOpened) {
                dao.updateCapsule(
                    fresh.copy(
                        isOpened = true,
                        openedDateIso = CalendarEngine.todayIso(),
                    ),
                )
            }
        }
    }

    suspend fun markCapsuleOpened(capsule: FutureCapsuleEntity) = markCapsuleOpened(capsule.id)

    // Quarterly Reset & Day Notes
    suspend fun saveQuarterlyReset(reset: QuarterlyResetEntity): Long = withMutationLock {
        db.withTransaction {
            val existing = dao.getQuarterlyResetByKey(reset.quarterKey)
            val resolved = if (existing != null) reset.copy(id = existing.id) else reset
            dao.insertQuarterlyReset(resolved)
        }
    }

    suspend fun saveDailyReflection(dateIso: String, reflection: String) = withMutationLock {
        db.withTransaction {
            val existing = dao.getDayNoteOnce(dateIso)
            dao.upsertDayNote(
                DayNoteEntity(
                    dateIso = dateIso,
                    quickNote = existing?.quickNote.orEmpty(),
                    dailyReflection = reflection,
                    isRestDay = existing?.isRestDay ?: false,
                ),
            )
        }
    }

    suspend fun saveQuickNote(dateIso: String, quickNote: String) = withMutationLock {
        db.withTransaction {
            val existing = dao.getDayNoteOnce(dateIso)
            dao.upsertDayNote(
                DayNoteEntity(
                    dateIso = dateIso,
                    quickNote = quickNote,
                    dailyReflection = existing?.dailyReflection.orEmpty(),
                    isRestDay = existing?.isRestDay ?: false,
                ),
            )
        }
    }

    suspend fun toggleRestDay(dateIso: String) = withMutationLock {
        db.withTransaction {
            val existing = dao.getDayNoteOnce(dateIso)
            dao.upsertDayNote(
                DayNoteEntity(
                    dateIso = dateIso,
                    quickNote = existing?.quickNote.orEmpty(),
                    dailyReflection = existing?.dailyReflection.orEmpty(),
                    isRestDay = !(existing?.isRestDay ?: false),
                ),
            )
        }
    }

    // Export & Backup
    suspend fun exportBackupBundle(recordTimestamp: Boolean = true): YearOsBackupBundle = withMutationLock {
        exportBackupBundleLocked(recordTimestamp)
    }

    private suspend fun exportBackupBundleLocked(recordTimestamp: Boolean): YearOsBackupBundle {
        val now = System.currentTimeMillis()
        if (recordTimestamp) {
            prefsRepo.recordBackupTimestamp(now)
        }
        val visionItems = dao.getAllVisionItemsOnce()
        val embeddedImages = withContext(Dispatchers.IO) {
            var remainingBudget = YearOsBackupBundle.MAX_TOTAL_VISION_IMAGE_BYTES
            buildMap {
                visionItems.forEach { item ->
                    val uri = item.imageUri
                    if (uri.isNotBlank() && !containsKey(uri)) {
                        val file = resolveInternalVisionFile(uri)
                        if (file != null && file.exists() && file.isFile) {
                            val fileLen = file.length()
                            if (fileLen in 1L..YearOsBackupBundle.MAX_SINGLE_VISION_IMAGE_BYTES.toLong() &&
                                fileLen <= remainingBudget
                            ) {
                                val bytes = runCatching { file.readBytes() }.getOrNull()
                                if (bytes != null && bytes.isNotEmpty()) {
                                    put(uri, Base64.encodeToString(bytes, Base64.NO_WRAP))
                                    remainingBudget -= bytes.size
                                }
                            }
                        }
                    }
                }
            }
        }
        return YearOsBackupBundle(
            formatVersion = YearOsBackupBundle.CURRENT_FORMAT_VERSION,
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
            visionItems = visionItems,
            lifeBalanceEntries = dao.getAllLifeBalanceOnce(),
            futureCapsules = dao.getAllCapsulesOnce(),
            quarterlyResets = dao.getAllResetsOnce(),
            dayNotes = dao.getAllDayNotesOnce(),
            embeddedVisionImages = embeddedImages,
        )
    }

    suspend fun exportMarkdownReport(): String = withMutationLock {
        val bundle = exportBackupBundleLocked(recordTimestamp = false)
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
            val stateLabel = if (h.isActive) "Active" else "Paused"
            sb.appendLine("- ${h.title} ($stateLabel, ${h.timeOfDay}, reminder ${h.reminderTime})")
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
        sb.toString()
    }

    fun validateBackupBundle(bundle: YearOsBackupBundle): ValidatedBackupPlan {
        return validateBackupBundleInternal(bundle).first
    }

    private fun validateBackupBundleInternal(
        bundle: YearOsBackupBundle,
    ): Pair<ValidatedBackupPlan, Map<String, Pair<ByteArray, SupportedImageFormat>>> {
        if (bundle.formatVersion !in 1..YearOsBackupBundle.CURRENT_FORMAT_VERSION) {
            throw BackupUnsupportedVersionException(bundle.formatVersion)
        }
        if (bundle.exportedAtMillis < 0L) {
            throw BackupValidationException("Backup export timestamp is invalid.")
        }

        fun requireUniquePositiveIds(label: String, ids: List<Long>) {
            val nonZero = ids.filter { it > 0L }
            if (nonZero.size != nonZero.toSet().size) {
                throw BackupValidationException("Backup contains duplicate $label IDs.")
            }
        }

        requireUniquePositiveIds("goal", bundle.goals.map { it.id })
        requireUniquePositiveIds("milestone", bundle.milestones.map { it.id })
        requireUniquePositiveIds("habit", bundle.habits.map { it.id })
        requireUniquePositiveIds("habit log", bundle.habitLogs.map { it.id })
        requireUniquePositiveIds("task", bundle.dailyTasks.map { it.id })
        requireUniquePositiveIds("task log", bundle.taskLogs.map { it.id })
        requireUniquePositiveIds("focus session", bundle.focusSessions.map { it.id })
        requireUniquePositiveIds("journal entry", bundle.journalEntries.map { it.id })
        requireUniquePositiveIds("vision item", bundle.visionItems.map { it.id })
        requireUniquePositiveIds("life balance entry", bundle.lifeBalanceEntries.map { it.id })
        requireUniquePositiveIds("time capsule", bundle.futureCapsules.map { it.id })
        requireUniquePositiveIds("quarterly reset", bundle.quarterlyResets.map { it.id })

        val focusSessionIds = bundle.focusSessions.mapNotNull { it.sessionId?.trim()?.takeIf(String::isNotEmpty) }
        if (focusSessionIds.size != focusSessionIds.toSet().size) {
            throw BackupValidationException("Backup contains duplicate focus session identifiers.")
        }

        val dayNoteDates = bundle.dayNotes.map { it.dateIso }
        if (dayNoteDates.size != dayNoteDates.toSet().size) {
            throw BackupValidationException("Backup contains duplicate day note dates.")
        }

        val resetKeys = bundle.quarterlyResets.map { it.quarterKey }
        if (resetKeys.size != resetKeys.toSet().size) {
            throw BackupValidationException("Backup contains duplicate quarterly reset keys.")
        }

        val validGoals = bundle.goals.filter { it.title.isNotBlank() }.map { goal ->
            if (!CalendarEngine.isValidIsoDate(goal.dueDateIso)) {
                throw BackupValidationException("Goal '${goal.title}' has an invalid due date.")
            }
            if (goal.targetYear !in 1900..2200) {
                throw BackupValidationException("Goal '${goal.title}' has an invalid target year.")
            }
            goal
        }
        val goalIds = validGoals.map { it.id }.toSet()

        var omittedOrphans = 0
        val validMilestones = bundle.milestones.filter { it.title.isNotBlank() }.mapNotNull { milestone ->
            if (!CalendarEngine.isValidIsoDate(milestone.dueDateIso)) {
                throw BackupValidationException("Milestone '${milestone.title}' has an invalid due date.")
            }
            if (milestone.goalId !in goalIds) {
                omittedOrphans++
                null
            } else {
                milestone
            }
        }

        val validHabits = bundle.habits.filter { it.title.isNotBlank() }.map { habit ->
            if (habit.startDateIso.isNotBlank() && !CalendarEngine.isValidIsoDate(habit.startDateIso)) {
                throw BackupValidationException("Habit '${habit.title}' has an invalid start date.")
            }
            if (habit.linkedGoalId != null && habit.linkedGoalId !in goalIds) {
                omittedOrphans++
                habit.copy(linkedGoalId = null)
            } else {
                habit
            }
        }
        val habitIds = validHabits.map { it.id }.toSet()

        val validHabitLogs = bundle.habitLogs.mapNotNull { log ->
            if (!CalendarEngine.isValidIsoDate(log.dateIso)) {
                throw BackupValidationException("Habit log contains invalid date '${log.dateIso}'.")
            }
            if (log.habitId !in habitIds) {
                omittedOrphans++
                null
            } else {
                log
            }
        }
        if (validHabitLogs.map { it.habitId to it.dateIso }.let { it.size != it.toSet().size }) {
            throw BackupValidationException("Backup contains duplicate habit completion logs.")
        }

        val validTasks = bundle.dailyTasks.filter { it.title.isNotBlank() }.map { task ->
            if (!CalendarEngine.isValidIsoDate(task.dateIso)) {
                throw BackupValidationException("Task '${task.title}' has an invalid date.")
            }
            if (task.durationMinutes < 0) {
                throw BackupValidationException("Task '${task.title}' has negative duration.")
            }
            if (task.linkedGoalId != null && task.linkedGoalId !in goalIds) {
                omittedOrphans++
                task.copy(linkedGoalId = null)
            } else {
                task
            }
        }
        val taskIds = validTasks.map { it.id }.toSet()

        val validTaskLogs = if (bundle.taskLogs.isNotEmpty()) {
            bundle.taskLogs.mapNotNull { log ->
                if (!CalendarEngine.isValidIsoDate(log.dateIso)) {
                    throw BackupValidationException("Task log contains invalid date '${log.dateIso}'.")
                }
                if (log.taskId !in taskIds) {
                    omittedOrphans++
                    null
                } else {
                    log
                }
            }
        } else {
            validTasks.filter { it.isCompleted }.map { task ->
                TaskLogEntity(
                    taskId = task.id,
                    dateIso = task.dateIso,
                    completed = true,
                    completedAtMillis = task.createdAtMillis,
                )
            }
        }
        if (validTaskLogs.map { it.taskId to it.dateIso }.let { it.size != it.toSet().size }) {
            throw BackupValidationException("Backup contains duplicate task completion logs.")
        }

        val validFocus = bundle.focusSessions.map { session ->
            if (!CalendarEngine.isValidIsoDate(session.dateIso) || session.durationMinutes <= 0) {
                throw BackupValidationException("Focus session record contains invalid date or duration.")
            }
            session
        }
        val validJournals = bundle.journalEntries.filter { it.content.isNotBlank() }.map { entry ->
            if (!CalendarEngine.isValidIsoDate(entry.dateIso)) {
                throw BackupValidationException("Journal entry contains invalid date '${entry.dateIso}'.")
            }
            entry
        }
        val validLifeBalance = bundle.lifeBalanceEntries.map { entry ->
            if (!CalendarEngine.isValidIsoDate(entry.dateIso)) {
                throw BackupValidationException("Life balance entry contains invalid date '${entry.dateIso}'.")
            }
            val scores = listOf(
                entry.health, entry.career, entry.finances, entry.relationships,
                entry.personalGrowth, entry.mentalWellbeing, entry.recreation,
            )
            if (scores.any { it !in 1..10 }) {
                throw BackupValidationException("Life balance entry contains out-of-range scores.")
            }
            entry
        }
        val validCapsules = bundle.futureCapsules.filter { it.title.isNotBlank() }.map { capsule ->
            if (!CalendarEngine.isValidIsoDate(capsule.writtenDateIso) ||
                !CalendarEngine.isValidIsoDate(capsule.unlockDateIso)
            ) {
                throw BackupValidationException("Time capsule '${capsule.title}' contains invalid dates.")
            }
            capsule
        }
        val validDayNotes = bundle.dayNotes.map { note ->
            if (!CalendarEngine.isValidIsoDate(note.dateIso)) {
                throw BackupValidationException("Day note contains invalid date '${note.dateIso}'.")
            }
            note
        }

        // REG-02: strict decode + bounds + MIME + full pixel decode + total decoded limit in preview & restore
        val decodedImages = BackupRecoveryCoordinator.validateEmbeddedImagesForBundle(bundle.embeddedVisionImages)

        var missingImages = 0
        val validVision = bundle.visionItems.filter { it.title.isNotBlank() }.map { item ->
            if (item.targetYear !in 1900..2200) {
                throw BackupValidationException("Vision item '${item.title}' has an invalid target year.")
            }
            val safeUri = when {
                item.imageUri.isBlank() -> ""
                bundle.embeddedVisionImages.containsKey(item.imageUri) -> item.imageUri
                resolveInternalVisionFile(item.imageUri) != null -> {
                    if (resolveInternalVisionFile(item.imageUri)?.exists() != true) {
                        missingImages++
                    }
                    item.imageUri
                }
                else -> {
                    missingImages++
                    ""
                }
            }
            val normalizedGoalId = if (item.linkedGoalId != null && item.linkedGoalId !in goalIds) {
                omittedOrphans++
                null
            } else {
                item.linkedGoalId
            }
            item.copy(imageUri = safeUri, linkedGoalId = normalizedGoalId)
        }

        val plan = ValidatedBackupPlan(
            formatVersion = bundle.formatVersion,
            exportedAtMillis = bundle.exportedAtMillis,
            preferences = bundle.preferences,
            goals = validGoals,
            milestones = validMilestones,
            habits = validHabits,
            habitLogs = validHabitLogs,
            dailyTasks = validTasks,
            taskLogs = validTaskLogs,
            focusSessions = validFocus,
            journalEntries = validJournals,
            visionItems = validVision,
            lifeBalanceEntries = validLifeBalance,
            futureCapsules = validCapsules,
            quarterlyResets = bundle.quarterlyResets,
            dayNotes = validDayNotes,
            embeddedVisionImages = bundle.embeddedVisionImages,
            omittedOrphansCount = omittedOrphans,
            missingImagesCount = missingImages,
        )
        return plan to decodedImages
    }

    suspend fun restoreFromBackup(bundle: YearOsBackupBundle) = withMutationLock {
        val (plan, decodedImages) = validateBackupBundleInternal(bundle)
        recoveryCoordinator.executeAtomicRestoreLocked(
            plan = plan,
            decodedImages = decodedImages,
            resolveInternalVisionFile = ::resolveInternalVisionFile,
            exportSnapshotLocked = { exportBackupBundleLocked(recordTimestamp = false) },
            clearTables = ::clearDatabaseTables,
        )
    }

    suspend fun deleteAllLocalData() = withMutationLock {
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

    companion object {
        private val globalMutationMutex = Mutex()
    }
}
