package com.yearos.android.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface YearOsDao {

    // Goals
    @Query("SELECT * FROM goals WHERE isArchived = 0 ORDER BY isCompleted ASC, dueDateIso ASC, id DESC")
    fun observeActiveGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals ORDER BY targetYear DESC, id DESC")
    fun observeAllGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE id = :goalId")
    fun observeGoal(goalId: Long): Flow<GoalEntity?>

    @Query("SELECT * FROM goals WHERE id = :goalId LIMIT 1")
    suspend fun getGoalOnce(goalId: Long): GoalEntity?

    @Query("SELECT * FROM goals")
    suspend fun getAllGoalsOnce(): List<GoalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalEntity): Long

    @Update
    suspend fun updateGoal(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :goalId")
    suspend fun deleteGoal(goalId: Long)

    @Query("UPDATE habits SET linkedGoalId = NULL WHERE linkedGoalId = :goalId")
    suspend fun clearGoalLinkFromHabits(goalId: Long)

    @Query("UPDATE daily_tasks SET linkedGoalId = NULL WHERE linkedGoalId = :goalId")
    suspend fun clearGoalLinkFromTasks(goalId: Long)

    @Query("UPDATE vision_items SET linkedGoalId = NULL WHERE linkedGoalId = :goalId")
    suspend fun clearGoalLinkFromVisionItems(goalId: Long)

    // Milestones
    @Query("SELECT * FROM milestones ORDER BY sortOrder ASC, dueDateIso ASC, id ASC")
    fun observeAllMilestones(): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones WHERE goalId = :goalId ORDER BY sortOrder ASC, dueDateIso ASC, id ASC")
    fun observeMilestonesForGoal(goalId: Long): Flow<List<MilestoneEntity>>

    @Query("SELECT * FROM milestones WHERE goalId = :goalId")
    suspend fun getMilestonesForGoalOnce(goalId: Long): List<MilestoneEntity>

    @Query("SELECT * FROM milestones")
    suspend fun getAllMilestonesOnce(): List<MilestoneEntity>

    @Query("SELECT * FROM milestones WHERE id = :milestoneId LIMIT 1")
    suspend fun getMilestoneOnce(milestoneId: Long): MilestoneEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestone(milestone: MilestoneEntity): Long

    @Update
    suspend fun updateMilestone(milestone: MilestoneEntity)

    @Query("DELETE FROM milestones WHERE id = :milestoneId")
    suspend fun deleteMilestone(milestoneId: Long)

    // Habits & Logs
    @Query("SELECT * FROM habits WHERE isActive = 1 ORDER BY timeOfDay ASC, id ASC")
    fun observeActiveHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits ORDER BY isActive DESC, timeOfDay ASC, id ASC")
    fun observeAllHabits(): Flow<List<HabitEntity>>

    @Query("SELECT * FROM habits")
    suspend fun getAllHabitsOnce(): List<HabitEntity>

    @Query("SELECT * FROM habits WHERE id = :habitId")
    suspend fun getHabitOnce(habitId: Long): HabitEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: HabitEntity): Long

    @Update
    suspend fun updateHabit(habit: HabitEntity)

    @Query("DELETE FROM habits WHERE id = :habitId")
    suspend fun deleteHabit(habitId: Long)

    @Query("SELECT * FROM habit_logs ORDER BY dateIso DESC")
    fun observeAllHabitLogs(): Flow<List<HabitLogEntity>>

    @Query("SELECT * FROM habit_logs")
    suspend fun getAllHabitLogsOnce(): List<HabitLogEntity>

    @Query("SELECT * FROM habit_logs WHERE habitId = :habitId AND dateIso = :dateIso LIMIT 1")
    suspend fun getHabitLog(habitId: Long, dateIso: String): HabitLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabitLog(log: HabitLogEntity): Long

    @Query("DELETE FROM habit_logs WHERE habitId = :habitId AND dateIso = :dateIso")
    suspend fun deleteHabitLog(habitId: Long, dateIso: String)

    // Daily Tasks
    @Query("SELECT * FROM daily_tasks ORDER BY isTopPriority DESC, startTime ASC, id ASC")
    fun observeAllTasks(): Flow<List<DailyTaskEntity>>

    @Query("SELECT * FROM daily_tasks")
    suspend fun getAllTasksOnce(): List<DailyTaskEntity>

    @Query("SELECT * FROM daily_tasks WHERE id = :taskId")
    suspend fun getTaskOnce(taskId: Long): DailyTaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: DailyTaskEntity): Long

    @Update
    suspend fun updateTask(task: DailyTaskEntity)

    @Query("DELETE FROM daily_tasks WHERE id = :taskId")
    suspend fun deleteTask(taskId: Long)

    @Query("SELECT * FROM task_logs ORDER BY dateIso DESC")
    fun observeAllTaskLogs(): Flow<List<TaskLogEntity>>

    @Query("SELECT * FROM task_logs")
    suspend fun getAllTaskLogsOnce(): List<TaskLogEntity>

    @Query("SELECT * FROM task_logs WHERE taskId = :taskId AND dateIso = :dateIso LIMIT 1")
    suspend fun getTaskLog(taskId: Long, dateIso: String): TaskLogEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTaskLog(log: TaskLogEntity): Long

    @Query("DELETE FROM task_logs WHERE taskId = :taskId AND dateIso = :dateIso")
    suspend fun deleteTaskLog(taskId: Long, dateIso: String)

    // Focus Sessions
    @Query("SELECT * FROM focus_sessions ORDER BY completedAtMillis DESC")
    fun observeAllFocusSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions")
    suspend fun getAllFocusSessionsOnce(): List<FocusSessionEntity>

    @Query("SELECT * FROM focus_sessions WHERE sessionId = :sessionId LIMIT 1")
    suspend fun getFocusSessionBySessionId(sessionId: String): FocusSessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFocusSession(session: FocusSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFocusSessionIfAbsent(session: FocusSessionEntity): Long

    // Journal Entries
    @Query("SELECT * FROM journal_entries ORDER BY dateIso DESC, createdAtMillis DESC")
    fun observeAllJournalEntries(): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_entries")
    suspend fun getAllJournalEntriesOnce(): List<JournalEntryEntity>

    @Query("SELECT * FROM journal_entries WHERE id = :entryId LIMIT 1")
    suspend fun getJournalEntryOnce(entryId: Long): JournalEntryEntity?

    @Query(
        "SELECT * FROM journal_entries WHERE dateIso = :dateIso AND mood = :mood AND promptText = :promptText AND content = :content AND gratitudeNote = :gratitudeNote AND createdAtMillis = :createdAtMillis LIMIT 1",
    )
    suspend fun findMatchingJournalEntry(
        dateIso: String,
        mood: String,
        promptText: String,
        content: String,
        gratitudeNote: String,
        createdAtMillis: Long,
    ): JournalEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournalEntry(entry: JournalEntryEntity): Long

    @Query("DELETE FROM journal_entries WHERE id = :entryId")
    suspend fun deleteJournalEntry(entryId: Long)

    // Vision Board
    @Query("SELECT * FROM vision_items ORDER BY createdAtMillis DESC")
    fun observeAllVisionItems(): Flow<List<VisionItemEntity>>

    @Query("SELECT * FROM vision_items")
    suspend fun getAllVisionItemsOnce(): List<VisionItemEntity>

    @Query("SELECT * FROM vision_items WHERE id = :itemId")
    suspend fun getVisionItemOnce(itemId: Long): VisionItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisionItem(item: VisionItemEntity): Long

    @Query("DELETE FROM vision_items WHERE id = :itemId")
    suspend fun deleteVisionItem(itemId: Long)

    // Life Balance
    @Query("SELECT * FROM life_balance_entries ORDER BY dateIso DESC, createdAtMillis DESC")
    fun observeLifeBalanceEntries(): Flow<List<LifeBalanceEntity>>

    @Query("SELECT * FROM life_balance_entries")
    suspend fun getAllLifeBalanceOnce(): List<LifeBalanceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLifeBalance(entry: LifeBalanceEntity): Long

    // Future Capsules
    @Query("SELECT * FROM future_capsules ORDER BY unlockDateIso ASC, createdAtMillis DESC")
    fun observeFutureCapsules(): Flow<List<FutureCapsuleEntity>>

    @Query("SELECT * FROM future_capsules")
    suspend fun getAllCapsulesOnce(): List<FutureCapsuleEntity>

    @Query("SELECT * FROM future_capsules WHERE id = :capsuleId LIMIT 1")
    suspend fun getCapsuleOnce(capsuleId: Long): FutureCapsuleEntity?

    @Query(
        "SELECT * FROM future_capsules WHERE title = :title AND letterBody = :letterBody AND promise = :promise AND writtenDateIso = :writtenDateIso AND unlockDateIso = :unlockDateIso AND createdAtMillis = :createdAtMillis LIMIT 1",
    )
    suspend fun findMatchingCapsule(
        title: String,
        letterBody: String,
        promise: String,
        writtenDateIso: String,
        unlockDateIso: String,
        createdAtMillis: Long,
    ): FutureCapsuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCapsule(capsule: FutureCapsuleEntity): Long

    @Update
    suspend fun updateCapsule(capsule: FutureCapsuleEntity)

    @Query("DELETE FROM future_capsules WHERE id = :capsuleId")
    suspend fun deleteCapsule(capsuleId: Long)

    // Quarterly Resets
    @Query("SELECT * FROM quarterly_resets ORDER BY lockedAtMillis DESC")
    fun observeQuarterlyResets(): Flow<List<QuarterlyResetEntity>>

    @Query("SELECT * FROM quarterly_resets WHERE quarterKey = :quarterKey LIMIT 1")
    suspend fun getQuarterlyResetByKey(quarterKey: String): QuarterlyResetEntity?

    @Query("SELECT * FROM quarterly_resets")
    suspend fun getAllResetsOnce(): List<QuarterlyResetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertQuarterlyReset(reset: QuarterlyResetEntity): Long

    // Day Notes
    @Query("SELECT * FROM day_notes")
    fun observeAllDayNotes(): Flow<List<DayNoteEntity>>

    @Query("SELECT * FROM day_notes WHERE dateIso = :dateIso")
    fun observeDayNote(dateIso: String): Flow<DayNoteEntity?>

    @Query("SELECT * FROM day_notes WHERE dateIso = :dateIso LIMIT 1")
    suspend fun getDayNoteOnce(dateIso: String): DayNoteEntity?

    @Query("SELECT * FROM day_notes")
    suspend fun getAllDayNotesOnce(): List<DayNoteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDayNote(dayNote: DayNoteEntity)

    // Clear all tables for local reset / restore
    @Query("DELETE FROM milestones")
    suspend fun clearMilestones()

    @Query("DELETE FROM goals")
    suspend fun clearGoals()

    @Query("DELETE FROM habit_logs")
    suspend fun clearHabitLogs()

    @Query("DELETE FROM habits")
    suspend fun clearHabits()

    @Query("DELETE FROM task_logs")
    suspend fun clearTaskLogs()

    @Query("DELETE FROM daily_tasks")
    suspend fun clearTasks()

    @Query("DELETE FROM focus_sessions")
    suspend fun clearFocusSessions()

    @Query("DELETE FROM journal_entries")
    suspend fun clearJournalEntries()

    @Query("DELETE FROM vision_items")
    suspend fun clearVisionItems()

    @Query("DELETE FROM life_balance_entries")
    suspend fun clearLifeBalance()

    @Query("DELETE FROM future_capsules")
    suspend fun clearCapsules()

    @Query("DELETE FROM quarterly_resets")
    suspend fun clearQuarterlyResets()

    @Query("DELETE FROM day_notes")
    suspend fun clearDayNotes()
}
