package com.yearos.android.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        GoalEntity::class,
        MilestoneEntity::class,
        HabitEntity::class,
        HabitLogEntity::class,
        DailyTaskEntity::class,
        TaskLogEntity::class,
        FocusSessionEntity::class,
        JournalEntryEntity::class,
        VisionItemEntity::class,
        LifeBalanceEntity::class,
        FutureCapsuleEntity::class,
        QuarterlyResetEntity::class,
        DayNoteEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
abstract class YearOsDatabase : RoomDatabase() {
    abstract fun dao(): YearOsDao

    companion object {
        @Volatile
        private var INSTANCE: YearOsDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `task_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `taskId` INTEGER NOT NULL,
                        `dateIso` TEXT NOT NULL,
                        `completed` INTEGER NOT NULL,
                        `completedAtMillis` INTEGER NOT NULL,
                        FOREIGN KEY(`taskId`) REFERENCES `daily_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent(),
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_logs_taskId` ON `task_logs` (`taskId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_logs_dateIso` ON `task_logs` (`dateIso`)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_task_logs_taskId_dateIso` ON `task_logs` (`taskId`, `dateIso`)")
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO `task_logs` (`taskId`, `dateIso`, `completed`, `completedAtMillis`)
                    SELECT `id`, `dateIso`, 1, `createdAtMillis`
                    FROM `daily_tasks`
                    WHERE `isCompleted` = 1
                    """.trimIndent(),
                )
                db.execSQL("UPDATE `daily_tasks` SET `isCompleted` = 0 WHERE `recurrence` != 'None'")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `habits` ADD COLUMN `startDateIso` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `focus_sessions` ADD COLUMN `sessionId` TEXT")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_focus_sessions_sessionId` ON `focus_sessions` (`sessionId`)")
            }
        }

        fun getInstance(context: Context): YearOsDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    YearOsDatabase::class.java,
                    "yearos.db",
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
