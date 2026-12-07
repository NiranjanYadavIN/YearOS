package com.yearos.android

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.VisionItemEntity
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.FocusTimerPersistedState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.repository.BackupUnsupportedVersionException
import com.yearos.android.data.repository.BackupValidationException
import com.yearos.android.data.repository.YearOsBackupBundle
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.ui.viewmodel.YearOsViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.robolectric.shadows.ShadowLooper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearOsDataSafetyTest {

    private lateinit var context: Context
    private lateinit var db: YearOsDatabase
    private lateinit var prefsRepo: UserPreferencesRepository
    private lateinit var repo: YearOsRepository

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, YearOsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        runCatching {
            if (!WorkManager.isInitialized()) {
                WorkManager.initialize(context, Configuration.Builder().build())
            }
        }
        prefsRepo = UserPreferencesRepository(context)
        repo = YearOsRepository(db, prefsRepo, context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun exportedSchemaV3JsonExistsInProjectSchemasDirectory() {
        val candidates = listOf(
            File("schemas/com.yearos.android.data.local.YearOsDatabase/3.json"),
            File("app/schemas/com.yearos.android.data.local.YearOsDatabase/3.json"),
        )
        assertTrue(
            "Expected exported Room v3 schema JSON to exist",
            candidates.any { it.exists() && it.length() > 100L },
        )
    }

    @Test
    fun roomMigration2To3PreservesExistingHabitsAndFocusSessions() = runBlocking {
        val dbName = "migration_v2_v3_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(2) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL("CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `targetYear` INTEGER NOT NULL, `dueDateIso` TEXT NOT NULL, `whyNote` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `completedDateIso` TEXT, `isArchived` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, `title` TEXT NOT NULL, `dueDateIso` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `completedDateIso` TEXT, `sortOrder` INTEGER NOT NULL, FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_milestones_goalId` ON `milestones` (`goalId`)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `timeOfDay` TEXT NOT NULL, `reminderTime` TEXT NOT NULL, `daysMask` TEXT NOT NULL, `linkedGoalId` INTEGER, `restDayProtection` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `habit_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `habitId` INTEGER NOT NULL, `dateIso` TEXT NOT NULL, `completed` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_logs_habitId` ON `habit_logs` (`habitId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_logs_dateIso` ON `habit_logs` (`dateIso`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_logs_habitId_dateIso` ON `habit_logs` (`habitId`, `dateIso`)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `daily_tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `startTime` TEXT NOT NULL, `durationMinutes` INTEGER NOT NULL, `isTopPriority` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `recurrence` TEXT NOT NULL, `linkedGoalId` INTEGER, `notes` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `task_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskId` INTEGER NOT NULL, `dateIso` TEXT NOT NULL, `completed` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, FOREIGN KEY(`taskId`) REFERENCES `daily_tasks`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_logs_taskId` ON `task_logs` (`taskId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_task_logs_dateIso` ON `task_logs` (`dateIso`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_task_logs_taskId_dateIso` ON `task_logs` (`taskId`, `dateIso`)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `focus_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskTitle` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `durationMinutes` INTEGER NOT NULL, `modeLabel` TEXT NOT NULL, `completedAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dateIso` TEXT NOT NULL, `mood` TEXT NOT NULL, `promptText` TEXT NOT NULL, `content` TEXT NOT NULL, `gratitudeNote` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `vision_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `subtitle` TEXT NOT NULL, `quoteText` TEXT NOT NULL, `imageUri` TEXT NOT NULL, `targetDateIso` TEXT NOT NULL, `linkedGoalId` INTEGER, `targetYear` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `life_balance_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dateIso` TEXT NOT NULL, `health` INTEGER NOT NULL, `career` INTEGER NOT NULL, `finances` INTEGER NOT NULL, `relationships` INTEGER NOT NULL, `personalGrowth` INTEGER NOT NULL, `mentalWellbeing` INTEGER NOT NULL, `recreation` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `future_capsules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `letterBody` TEXT NOT NULL, `promise` TEXT NOT NULL, `writtenDateIso` TEXT NOT NULL, `unlockDateIso` TEXT NOT NULL, `isOpened` INTEGER NOT NULL, `openedDateIso` TEXT, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `quarterly_resets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `quarterKey` TEXT NOT NULL, `winsNote` TEXT NOT NULL, `letGoNote` TEXT NOT NULL, `pillarTitlesCsv` TEXT NOT NULL, `lockedAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `day_notes` (`dateIso` TEXT NOT NULL, `quickNote` TEXT NOT NULL, `dailyReflection` TEXT NOT NULL, `isRestDay` INTEGER NOT NULL, PRIMARY KEY(`dateIso`))")

                            db.execSQL("INSERT INTO `habits` VALUES (1, 'Read 15m', 'Evening', '20:00', '1,2,3,4,5,6,7', NULL, 1, 1, 1700000000000)")
                            db.execSQL("INSERT INTO `focus_sessions` VALUES (1, 'Architecture', '2027-02-01', 50, 'Deep', 1700000100000)")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    },
                )
                .build(),
        )
        helper.writableDatabase.close()

        val migrated = Room.databaseBuilder(context, YearOsDatabase::class.java, dbName)
            .addMigrations(YearOsDatabase.MIGRATION_1_2, YearOsDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val habits = migrated.dao().getAllHabitsOnce()
            val sessions = migrated.dao().getAllFocusSessionsOnce()
            assertEquals(1, habits.size)
            assertEquals("", habits.first().startDateIso)
            assertEquals(1, sessions.size)
            assertEquals(null, sessions.first().sessionId)
        } finally {
            migrated.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun focusCompletionIgnoresBlankOrCancelledSessionsAndRecoversAfterCrash() = runBlocking {
        // Blank sessionId is always ignored (LOG-02)
        assertFalse(
            repo.completeFocusTimerSession(
                sessionId = "   ",
                taskTitle = "Design",
                durationMinutes = 25,
                modeLabel = "Pomodoro",
                totalSeconds = 1500,
                completedAtEpochMillis = System.currentTimeMillis(),
            ),
        )
        // Cancelled / non-matching sessionId is ignored
        prefsRepo.saveFocusTimerState(FocusTimerPersistedState(isRunning = false, sessionId = ""))
        assertFalse(
            repo.completeFocusTimerSession(
                sessionId = "stale-session",
                taskTitle = "Design",
                durationMinutes = 25,
                modeLabel = "Pomodoro",
                totalSeconds = 1500,
                completedAtEpochMillis = System.currentTimeMillis(),
            ),
        )

        // Break mode session completes once and keeps Break mode label distinct
        prefsRepo.saveFocusTimerState(
            FocusTimerPersistedState(
                modeLabel = "Break",
                totalSeconds = 300,
                remainingSeconds = 300,
                isRunning = true,
                targetEndEpochMillis = System.currentTimeMillis() - 1_000L,
                sessionId = "break-session-1",
            ),
        )
        assertTrue(
            repo.completeFocusTimerSession(
                sessionId = "break-session-1",
                taskTitle = "",
                durationMinutes = 5,
                modeLabel = "Break",
                totalSeconds = 300,
                completedAtEpochMillis = System.currentTimeMillis() - 1_000L,
            ),
        )
        // Second claim by worker/UI race returns false and inserts no duplicate
        assertFalse(
            repo.completeFocusTimerSession(
                sessionId = "break-session-1",
                taskTitle = "",
                durationMinutes = 5,
                modeLabel = "Break",
                totalSeconds = 300,
                completedAtEpochMillis = System.currentTimeMillis() - 1_000L,
            ),
        )
        val sessions = repo.focusSessions.first()
        assertEquals(1, sessions.size)
        assertEquals("Break", sessions.first().modeLabel)
    }

    @Test
    fun concurrentRecurringTaskAndHabitTogglesProduceDeterministicState() = runBlocking {
        val taskId = repo.saveTask(
            DailyTaskEntity(
                title = "Recurring Journal",
                dateIso = "2027-04-01",
                recurrence = "Daily",
            ),
        )
        val task = repo.getTaskOnce(taskId)!!
        val habitId = repo.saveHabit(HabitEntity(title = "Walk", timeOfDay = "Morning"))

        // Fire 5 serialized/concurrent toggles -> odd count => completed = true
        (1..5).map {
            async {
                repo.toggleTask(task, "2027-04-02")
                repo.toggleHabitForDate(habitId, "2027-04-02")
            }
        }.awaitAll()

        // Different date remains independent
        assertTrue(repo.taskLogs.first().any { it.taskId == taskId && it.dateIso == "2027-04-02" && it.completed })
        assertFalse(repo.taskLogs.first().any { it.taskId == taskId && it.dateIso == "2027-04-03" && it.completed })
        assertTrue(repo.habitLogs.first().any { it.habitId == habitId && it.dateIso == "2027-04-02" && it.completed })
    }

    @Test
    fun backupV2RestoresVisionImagesAcrossCleanInstallAndRollsBackOnCorruptPayload() = runBlocking {
        val visionDir = File(context.filesDir, "vision").apply { mkdirs() }
        val imgFile = File(visionDir, "original_board.jpg")
        val bmp = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
        val bos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 90, bos)
        imgFile.writeBytes(bos.toByteArray())

        val goalId = repo.saveGoal(GoalEntity(title = "Original Goal", category = "Career", targetYear = 2027, dueDateIso = "2027-12-31"))
        repo.saveVisionItem(
            VisionItemEntity(
                title = "Studio Desk",
                imageUri = Uri.fromFile(imgFile).toString(),
                linkedGoalId = goalId,
                targetYear = 2027,
            ),
        )

        val v2Bundle = repo.exportBackupBundle()
        assertEquals(YearOsBackupBundle.CURRENT_FORMAT_VERSION, v2Bundle.formatVersion)
        assertTrue(v2Bundle.embeddedVisionImages.isNotEmpty())

        // Simulate clean device wipe then restore
        repo.deleteAllLocalData()
        assertFalse(imgFile.exists())
        repo.restoreFromBackup(v2Bundle)
        val restoredVision = repo.visionItems.first()
        assertEquals(1, restoredVision.size)
        val restoredPath = Uri.parse(restoredVision.first().imageUri).path!!
        assertTrue("Restored vision file must exist on disk", File(restoredPath).exists())

        // Corrupt image rollback keeps live Original Goal intact
        val corruptBundle = v2Bundle.copy(
            goals = listOf(GoalEntity(id = 999L, title = "Should Not Replace", category = "Health", targetYear = 2027, dueDateIso = "2027-12-31")),
            embeddedVisionImages = mapOf("file:///bad.jpg" to "%%%not_base64%%%"),
        )
        var validationFailed = false
        try {
            repo.restoreFromBackup(corruptBundle)
        } catch (_: BackupValidationException) {
            validationFailed = true
        }
        assertTrue(validationFailed)
        assertEquals("Original Goal", repo.goals.first().first().title)

        // Unsupported version throws typed BackupUnsupportedVersionException (UX-26)
        var unsupportedFailed = false
        try {
            repo.validateBackupBundle(v2Bundle.copy(formatVersion = 99))
        } catch (_: BackupUnsupportedVersionException) {
            unsupportedFailed = true
        }
        assertTrue(unsupportedFailed)
    }

    @Test
    fun viewModelBackupPreviewDoesNotMutateLiveDatabaseAndSurfacesDistinctErrors() {
        val app = context as YearOsApplication
        val vm = YearOsViewModel(app, repo, prefsRepo)
        val unsupportedJson = runBlocking {
            repo.deleteAllLocalData()
            repo.saveGoal(GoalEntity(title = "Keep Existing Goal", category = "Growth", targetYear = 2027, dueDateIso = "2027-12-31"))
            Json.encodeToString(repo.exportBackupBundle().copy(formatVersion = 99))
        }
        val tmpUnsupported = File(context.cacheDir, "bad_version_backup.json").apply { writeText(unsupportedJson) }
        val tmpMalformed = File(context.cacheDir, "malformed_backup.json").apply { writeText("{not valid json") }

        val collectorScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val latestStateRef = AtomicReference(vm.uiState.value)
        collectorScope.launch {
            vm.uiState.collect { latestStateRef.set(it) }
        }
        try {
            fun awaitCondition(predicate: () -> Boolean) {
                val deadline = System.currentTimeMillis() + 5_000L
                while (!predicate() && System.currentTimeMillis() < deadline) {
                    ShadowLooper.idleMainLooper()
                    Thread.sleep(20)
                }
            }

            vm.inspectBackupFromUri(Uri.fromFile(tmpUnsupported))
            awaitCondition { !latestStateRef.get().isLoading && latestStateRef.get().statusBannerMessage != null }
            val unsupportedState = latestStateRef.get()
            assertEquals(null, unsupportedState.pendingBackupPreview)
            assertTrue(
                "Expected unsupported version banner, got: ${unsupportedState.statusBannerMessage}",
                unsupportedState.statusBannerMessage?.contains("version", ignoreCase = true) == true,
            )

            vm.inspectBackupFromUri(Uri.fromFile(tmpMalformed))
            awaitCondition {
                latestStateRef.get().statusBannerMessage?.contains("not a valid YearOS JSON backup", ignoreCase = true) == true
            }
            val malformedState = latestStateRef.get()
            assertEquals(null, malformedState.pendingBackupPreview)
            assertTrue(
                "Expected malformed JSON banner, got: ${malformedState.statusBannerMessage}",
                malformedState.statusBannerMessage?.contains("not a valid YearOS JSON backup", ignoreCase = true) == true,
            )
            val remainingGoalTitle = runBlocking { repo.goals.first().first().title }
            assertEquals("Keep Existing Goal", remainingGoalTitle)
        } finally {
            collectorScope.cancel()
            tmpUnsupported.delete()
            tmpMalformed.delete()
        }
    }
}
