package com.yearos.android.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.serialization.Serializable

@Serializable
@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val category: String,
    val targetYear: Int,
    val dueDateIso: String,
    val whyNote: String = "",
    val isCompleted: Boolean = false,
    val completedDateIso: String? = null,
    val isArchived: Boolean = false,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "milestones",
    foreignKeys = [
        ForeignKey(
            entity = GoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("goalId")],
)
data class MilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val goalId: Long,
    val title: String,
    val dueDateIso: String,
    val isCompleted: Boolean = false,
    val completedDateIso: String? = null,
    val sortOrder: Int = 0,
)

@Serializable
@Entity(tableName = "habits")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val timeOfDay: String, // Morning, Daytime, Evening
    val reminderTime: String = "08:00",
    val daysMask: String = "1,2,3,4,5,6,7", // 1=Mon .. 7=Sun
    val linkedGoalId: Long? = null,
    val restDayProtection: Boolean = true,
    val isActive: Boolean = true,
    val createdAtMillis: Long = System.currentTimeMillis(),
    val startDateIso: String = "",
)

@Serializable
@Entity(
    tableName = "habit_logs",
    foreignKeys = [
        ForeignKey(
            entity = HabitEntity::class,
            parentColumns = ["id"],
            childColumns = ["habitId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("habitId"), Index("dateIso"), Index(value = ["habitId", "dateIso"], unique = true)],
)
data class HabitLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val habitId: Long,
    val dateIso: String,
    val completed: Boolean,
    val completedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "daily_tasks")
data class DailyTaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val dateIso: String,
    val startTime: String = "",
    val durationMinutes: Int = 30,
    val isTopPriority: Boolean = false,
    val isCompleted: Boolean = false,
    val recurrence: String = "None", // None, Daily, Weekdays, Weekly, Monthly
    val linkedGoalId: Long? = null,
    val notes: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "task_logs",
    foreignKeys = [
        ForeignKey(
            entity = DailyTaskEntity::class,
            parentColumns = ["id"],
            childColumns = ["taskId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("taskId"), Index("dateIso"), Index(value = ["taskId", "dateIso"], unique = true)],
)
data class TaskLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val dateIso: String,
    val completed: Boolean,
    val completedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(
    tableName = "focus_sessions",
    indices = [Index(value = ["sessionId"], unique = true)],
)
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskTitle: String,
    val dateIso: String,
    val durationMinutes: Int,
    val modeLabel: String, // Pomodoro, Deep, Break
    val completedAtMillis: Long = System.currentTimeMillis(),
    val sessionId: String? = null,
)

@Serializable
@Entity(tableName = "journal_entries")
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateIso: String,
    val mood: String, // Grounded, Focused, Tired, Grateful
    val promptText: String,
    val content: String,
    val gratitudeNote: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "vision_items")
data class VisionItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val subtitle: String = "",
    val quoteText: String = "",
    val imageUri: String = "",
    val targetDateIso: String = "",
    val linkedGoalId: Long? = null,
    val targetYear: Int,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "life_balance_entries")
data class LifeBalanceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val dateIso: String,
    val health: Int,
    val career: Int,
    val finances: Int,
    val relationships: Int,
    val personalGrowth: Int,
    val mentalWellbeing: Int,
    val recreation: Int,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "future_capsules")
data class FutureCapsuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    val letterBody: String,
    val promise: String = "",
    val writtenDateIso: String,
    val unlockDateIso: String,
    val isOpened: Boolean = false,
    val openedDateIso: String? = null,
    val createdAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "quarterly_resets")
data class QuarterlyResetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val quarterKey: String,
    val winsNote: String,
    val letGoNote: String,
    val pillarTitlesCsv: String,
    val lockedAtMillis: Long = System.currentTimeMillis(),
)

@Serializable
@Entity(tableName = "day_notes")
data class DayNoteEntity(
    @PrimaryKey val dateIso: String,
    val quickNote: String = "",
    val dailyReflection: String = "",
    val isRestDay: Boolean = false,
)
