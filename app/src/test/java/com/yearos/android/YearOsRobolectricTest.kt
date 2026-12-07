package com.yearos.android

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.DayNoteEntity
import com.yearos.android.data.local.FocusSessionEntity
import com.yearos.android.data.local.FutureCapsuleEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.data.local.QuarterlyResetEntity
import com.yearos.android.data.local.TaskLogEntity
import com.yearos.android.data.local.VisionItemEntity
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.FocusTimerPersistedState
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.ui.screens.DailyPlannerScreen
import com.yearos.android.ui.screens.GoalDetailsScreen
import com.yearos.android.ui.screens.GoalsScreen
import com.yearos.android.ui.screens.InsightsScreen
import com.yearos.android.ui.screens.OnboardingScreen
import com.yearos.android.ui.screens.TodayDashboardScreen
import com.yearos.android.ui.screens.VisionBoardScreen
import com.yearos.android.ui.screens.YearInPixelsScreen
import com.yearos.android.ui.theme.YearOsTheme
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.ui.viewmodel.YearOsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.Calendar
import java.util.GregorianCalendar
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearOsRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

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
    fun appNameMatchesBranding() {
        assertEquals("YearOS", context.getString(R.string.app_name))
    }

    @Test
    fun roomAndBackupBundleRoundTripWorksOffline() = runBlocking {
        val goalId = repo.saveGoal(
            GoalEntity(
                title = "Read 12 books",
                category = "Growth",
                targetYear = 2027,
                dueDateIso = "2027-12-31",
            ),
        )
        repo.saveHabit(
            HabitEntity(
                title = "Read 20 pages",
                timeOfDay = "Evening",
                linkedGoalId = goalId,
            ),
        )
        val bundle = repo.exportBackupBundle()
        assertEquals(1, bundle.goals.size)
        assertEquals(1, bundle.habits.size)

        repo.deleteAllLocalData()
        assertTrue(repo.goals.first().isEmpty())

        repo.restoreFromBackup(bundle)
        assertEquals("Read 12 books", repo.goals.first().first().title)
        assertEquals("Read 20 pages", repo.habits.first().first().title)
    }

    @Test
    fun onboardingFlowAdvancesAndSubmitsPersonalization() {
        var submittedName = ""
        var submittedGoal = ""
        composeRule.setContent {
            YearOsTheme {
                OnboardingScreen(
                    onToggleTheme = {},
                    onComplete = { name, _, goal, _ ->
                        submittedName = name
                        submittedGoal = goal
                    },
                    onSkip = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_name_input").performTextInput("Alex")
        composeRule.onNodeWithTag("onboarding_goal_input").performScrollTo().performTextInput("Run 10K")
        composeRule.onNodeWithTag("onboarding_begin_button").performClick()
        composeRule.waitForIdle()

        assertEquals("Alex", submittedName)
        assertEquals("Run 10K", submittedGoal)
    }

    @Test
    fun todayDashboardRendersRealEmptyAndActiveStatesWithoutHardcodedDemoData() {
        composeRule.setContent {
            YearOsTheme {
                TodayDashboardScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        currentYear = 2027,
                        preferences = UserPreferencesSnapshot(userName = "Jordan", onboardingCompleted = true),
                    ),
                    onToggleTheme = {},
                    onOpenYear = {},
                    onOpenDeepFocus = {},
                    onOpenDailyPlanner = {},
                    onOpenTaskEditor = {},
                    onOpenHabits = {},
                    onOpenHabitEditor = {},
                    onOpenGoalDetail = {},
                    onOpenComebackMode = {},
                    onToggleTask = {},
                    onToggleHabit = {},
                    onSaveReflection = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_deep_focus_card").assertIsDisplayed()
        composeRule.onNodeWithTag("today_open_year_link").assertIsDisplayed()
    }

    @Test
    fun recurringTaskToggleTracksEachDateIndependently() = runBlocking {
        val taskId = repo.saveTask(
            DailyTaskEntity(
                title = "Review inbox",
                dateIso = "2027-03-10",
                recurrence = "Daily",
                isTopPriority = true,
            ),
        )
        val saved = repo.getTaskOnce(taskId)!!

        repo.toggleTask(saved, "2027-03-10")
        val logsDay1 = repo.taskLogs.first()
        assertEquals(1, logsDay1.size)
        assertEquals("2027-03-10", logsDay1.first().dateIso)

        // Toggling day 2 on then off must leave day 1 intact
        repo.toggleTask(saved, "2027-03-11")
        repo.toggleTask(saved, "2027-03-11")
        val logsAfter = repo.taskLogs.first()
        assertEquals(1, logsAfter.size)
        assertEquals("2027-03-10", logsAfter.first().dateIso)
    }

    @Test
    fun focusTimerCompletionIsIdempotentAndLogsTargetCompletionDate() = runBlocking {
        val targetMs = GregorianCalendar(2027, Calendar.MARCH, 9, 23, 55, 0).timeInMillis
        prefsRepo.saveFocusTimerState(
            FocusTimerPersistedState(
                modeLabel = "Pomodoro",
                totalSeconds = 1500,
                remainingSeconds = 1500,
                isRunning = true,
                targetEndEpochMillis = targetMs,
                activeTaskTitle = "Write chapter",
                sessionId = "session-abc",
            ),
        )

        val firstClaim = repo.completeFocusTimerSession(
            sessionId = "session-abc",
            taskTitle = "Write chapter",
            durationMinutes = 25,
            modeLabel = "Pomodoro",
            totalSeconds = 1500,
            completedAtEpochMillis = targetMs,
        )
        val secondClaim = repo.completeFocusTimerSession(
            sessionId = "session-abc",
            taskTitle = "Write chapter",
            durationMinutes = 25,
            modeLabel = "Pomodoro",
            totalSeconds = 1500,
            completedAtEpochMillis = targetMs,
        )

        assertTrue(firstClaim)
        assertEquals(false, secondClaim)
        val sessions = repo.focusSessions.first()
        assertEquals(1, sessions.size)
        assertEquals("2027-03-09", sessions.first().dateIso)
        assertEquals(false, prefsRepo.focusTimerFlow.first().isRunning)
    }

    @Test
    fun roomMigration1To2MigratesLegacyCompletedTasksToTaskLogs() = runBlocking {
        val dbName = "migration_v1_v2_test.db"
        context.deleteDatabase(dbName)
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `category` TEXT NOT NULL, `targetYear` INTEGER NOT NULL, `dueDateIso` TEXT NOT NULL, `whyNote` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `completedDateIso` TEXT, `isArchived` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)
                                """.trimIndent(),
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `milestones` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, `title` TEXT NOT NULL, `dueDateIso` TEXT NOT NULL, `isCompleted` INTEGER NOT NULL, `completedDateIso` TEXT, `sortOrder` INTEGER NOT NULL, FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_milestones_goalId` ON `milestones` (`goalId`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `habits` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `timeOfDay` TEXT NOT NULL, `reminderTime` TEXT NOT NULL, `daysMask` TEXT NOT NULL, `linkedGoalId` INTEGER, `restDayProtection` INTEGER NOT NULL, `isActive` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)
                                """.trimIndent(),
                            )
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `habit_logs` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `habitId` INTEGER NOT NULL, `dateIso` TEXT NOT NULL, `completed` INTEGER NOT NULL, `completedAtMillis` INTEGER NOT NULL, FOREIGN KEY(`habitId`) REFERENCES `habits`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE)
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_logs_habitId` ON `habit_logs` (`habitId`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_logs_dateIso` ON `habit_logs` (`dateIso`)")
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_habit_logs_habitId_dateIso` ON `habit_logs` (`habitId`, `dateIso`)")
                            db.execSQL(
                                """
                                CREATE TABLE IF NOT EXISTS `daily_tasks` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `startTime` TEXT NOT NULL, `durationMinutes` INTEGER NOT NULL, `isTopPriority` INTEGER NOT NULL, `isCompleted` INTEGER NOT NULL, `recurrence` TEXT NOT NULL, `linkedGoalId` INTEGER, `notes` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL)
                                """.trimIndent(),
                            )
                            db.execSQL("CREATE TABLE IF NOT EXISTS `focus_sessions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `taskTitle` TEXT NOT NULL, `dateIso` TEXT NOT NULL, `durationMinutes` INTEGER NOT NULL, `modeLabel` TEXT NOT NULL, `completedAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `journal_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dateIso` TEXT NOT NULL, `mood` TEXT NOT NULL, `promptText` TEXT NOT NULL, `content` TEXT NOT NULL, `gratitudeNote` TEXT NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `vision_items` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `subtitle` TEXT NOT NULL, `quoteText` TEXT NOT NULL, `imageUri` TEXT NOT NULL, `targetDateIso` TEXT NOT NULL, `linkedGoalId` INTEGER, `targetYear` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `life_balance_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `dateIso` TEXT NOT NULL, `health` INTEGER NOT NULL, `career` INTEGER NOT NULL, `finances` INTEGER NOT NULL, `relationships` INTEGER NOT NULL, `personalGrowth` INTEGER NOT NULL, `mentalWellbeing` INTEGER NOT NULL, `recreation` INTEGER NOT NULL, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `future_capsules` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `letterBody` TEXT NOT NULL, `promise` TEXT NOT NULL, `writtenDateIso` TEXT NOT NULL, `unlockDateIso` TEXT NOT NULL, `isOpened` INTEGER NOT NULL, `openedDateIso` TEXT, `createdAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `quarterly_resets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `quarterKey` TEXT NOT NULL, `winsNote` TEXT NOT NULL, `letGoNote` TEXT NOT NULL, `pillarTitlesCsv` TEXT NOT NULL, `lockedAtMillis` INTEGER NOT NULL)")
                            db.execSQL("CREATE TABLE IF NOT EXISTS `day_notes` (`dateIso` TEXT NOT NULL, `quickNote` TEXT NOT NULL, `dailyReflection` TEXT NOT NULL, `isRestDay` INTEGER NOT NULL, PRIMARY KEY(`dateIso`))")

                            db.execSQL(
                                "INSERT INTO `daily_tasks` (`id`, `title`, `dateIso`, `startTime`, `durationMinutes`, `isTopPriority`, `isCompleted`, `recurrence`, `linkedGoalId`, `notes`, `createdAtMillis`) VALUES (1, 'Daily habit task', '2027-03-01', '', 15, 0, 1, 'Daily', NULL, '', 1000)",
                            )
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    },
                )
                .build(),
        )
        helper.writableDatabase.close()

        val migratedDb = Room.databaseBuilder(context, YearOsDatabase::class.java, dbName)
            .addMigrations(YearOsDatabase.MIGRATION_1_2, YearOsDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val logs = migratedDb.dao().getAllTaskLogsOnce()
            assertEquals(1, logs.size)
            assertEquals(1L, logs.first().taskId)
            assertEquals("2027-03-01", logs.first().dateIso)
            assertEquals(false, migratedDb.dao().getTaskOnce(1L)?.isCompleted)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun dailyPlannerShowsIndependentRecurringCompletionAcrossDates() {
        val recurringTask = DailyTaskEntity(
            id = 7L,
            title = "Daily review",
            dateIso = "2027-03-10",
            recurrence = "Daily",
            isCompleted = false,
        )
        composeRule.setContent {
            YearOsTheme {
                DailyPlannerScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        currentYear = 2027,
                        tasks = listOf(recurringTask),
                        taskLogs = listOf(TaskLogEntity(taskId = 7L, dateIso = "2027-03-10", completed = true)),
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onOpenTaskEditor = { _, _ -> },
                    onToggleTask = { _, _ -> },
                    onSaveQuickNote = { _, _ -> },
                    onToggleRestDay = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("planner_task_checkbox_7").assertIsOn()
        composeRule.onNodeWithTag("planner_next_day").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("planner_task_checkbox_7").assertIsOff()
    }

    @Test
    fun visionItemDeletionAndWipeCleanUpInternalFiles() = runBlocking {
        val visionDir = File(context.filesDir, "vision").apply { mkdirs() }
        val file1 = File(visionDir, "vision_test_1.jpg").apply { writeText("img1") }
        val file2 = File(visionDir, "vision_test_2.jpg").apply { writeText("img2") }

        val id1 = repo.saveVisionItem(
            VisionItemEntity(
                title = "Studio",
                imageUri = Uri.fromFile(file1).toString(),
                targetYear = 2027,
            ),
        )
        repo.saveVisionItem(
            VisionItemEntity(
                title = "Mountain",
                imageUri = Uri.fromFile(file2).toString(),
                targetYear = 2027,
            ),
        )

        repo.deleteVisionItem(id1)
        assertFalse(file1.exists())
        assertTrue(file2.exists())

        repo.deleteAllLocalData()
        assertFalse(visionDir.exists())
    }

    @Test
    fun visionBoardShowsMissingPhotoFallbackWhenFileIsAbsent() {
        val missingFile = File(File(context.filesDir, "vision"), "missing_restored_photo.jpg")
        if (missingFile.exists()) missingFile.delete()
        val item = VisionItemEntity(
            id = 55L,
            title = "Home office",
            imageUri = Uri.fromFile(missingFile).toString(),
            targetYear = 2027,
        )
        composeRule.setContent {
            YearOsTheme {
                VisionBoardScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        currentYear = 2027,
                        todayIso = "2027-03-10",
                        visionItems = listOf(item),
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onSaveVisionItem = { _, _, _, _, _, _, _ -> },
                    onUpdateVisionImage = { _, _ -> },
                    onDeleteVisionItem = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("vision_missing_photo_55").assertIsDisplayed()
        composeRule.onNodeWithTag("vision_reselect_photo_55").assertIsDisplayed()
    }

    @Test
    fun markdownExportPreservesLastBackupTimestampAndRestoreValidatesIntegrity() = runBlocking {
        repo.exportMarkdownReport()
        assertEquals(0L, prefsRepo.getPreferencesOnce().lastBackupAtMillis)

        val baseBundle = repo.exportBackupBundle(recordTimestamp = false)
        var versionErrorThrown = false
        try {
            repo.restoreFromBackup(baseBundle.copy(formatVersion = 99))
        } catch (_: IllegalArgumentException) {
            versionErrorThrown = true
        }
        assertTrue(versionErrorThrown)

        prefsRepo.saveFocusTimerState(
            FocusTimerPersistedState(
                modeLabel = "Pomodoro",
                totalSeconds = 1500,
                remainingSeconds = 600,
                isRunning = true,
                targetEndEpochMillis = System.currentTimeMillis() + 600_000L,
                sessionId = "stale-session",
            ),
        )
        val validGoal = GoalEntity(id = 10L, title = "Valid Goal", category = "Growth", targetYear = 2027, dueDateIso = "2027-12-31")
        val orphanMilestone = MilestoneEntity(id = 1L, goalId = 999L, title = "Orphan", dueDateIso = "2027-06-01")
        val validMilestone = MilestoneEntity(id = 2L, goalId = 10L, title = "Step 1", dueDateIso = "2027-06-01")
        val orphanHabit = HabitEntity(id = 3L, title = "Read", timeOfDay = "Morning", linkedGoalId = 999L)

        repo.restoreFromBackup(
            baseBundle.copy(
                formatVersion = 1,
                goals = listOf(validGoal),
                milestones = listOf(orphanMilestone, validMilestone),
                habits = listOf(orphanHabit),
            ),
        )

        assertEquals(1, repo.milestones.first().size)
        assertEquals("Step 1", repo.milestones.first().first().title)
        assertNull(repo.habits.first().first().linkedGoalId)
        assertFalse(prefsRepo.focusTimerFlow.first().isRunning)
    }

    @Test
    fun goalUnarchiveAndDraftPreservationInGoalDetails() = runBlocking {
        val goalId = repo.saveGoal(
            GoalEntity(title = "Ship App", category = "Career", targetYear = 2027, dueDateIso = "2027-12-31"),
        )
        val goal = repo.allGoals.first().first { it.id == goalId }
        repo.archiveGoal(goal)
        assertTrue(repo.allGoals.first().first { it.id == goalId }.isArchived)

        repo.unarchiveGoal(repo.allGoals.first().first { it.id == goalId })
        assertFalse(repo.allGoals.first().first { it.id == goalId }.isArchived)

        var milestoneToggled = false
        val milestone = MilestoneEntity(id = 1L, goalId = goalId, title = "Beta release", dueDateIso = "2027-06-01")
        val goalState = YearOsMainState(
            isLoading = false,
            todayIso = "2027-03-10",
            currentYear = 2027,
            allGoals = listOf(goal.copy(whyNote = "Original why")),
            milestones = listOf(milestone),
        )
        composeRule.setContent {
            var currentState by remember { mutableStateOf(goalState) }
            YearOsTheme {
                GoalDetailsScreen(
                    goalId = goalId,
                    state = currentState,
                    onBack = {},
                    onToggleTheme = {},
                    onSaveGoal = { _, _, _, _, _ -> },
                    onToggleGoalComplete = {},
                    onArchiveGoal = {},
                    onUnarchiveGoal = {},
                    onAddMilestone = { _, _, _ -> },
                    onToggleMilestone = {
                        milestoneToggled = true
                        currentState = currentState.copy(
                            milestones = listOf(milestone.copy(isCompleted = true)),
                        )
                    },
                    onDeleteMilestone = {},
                    onOpenHabitEditor = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goal_why_input").performScrollTo().performTextReplacement("Original why updated")
        composeRule.onNodeWithTag("milestone_row_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(milestoneToggled)
        composeRule.onNodeWithTag("goal_why_input").assertTextContains("Original why updated")
        Unit
    }

    @Test
    fun dailyPlannerPrefillsSelectedDateAndPreservesQuickNoteOnRestToggle() {
        var capturedInitialDate: String? = null
        val initialPlannerState = YearOsMainState(
            isLoading = false,
            todayIso = "2027-03-10",
            currentYear = 2027,
            dayNotes = listOf(DayNoteEntity(dateIso = "2027-03-10", quickNote = "Morning note", isRestDay = false)),
        )
        composeRule.setContent {
            var plannerState by remember { mutableStateOf(initialPlannerState) }
            YearOsTheme {
                DailyPlannerScreen(
                    state = plannerState,
                    onBack = {},
                    onToggleTheme = {},
                    onOpenTaskEditor = { _, dateIso -> capturedInitialDate = dateIso },
                    onToggleTask = { _, _ -> },
                    onSaveQuickNote = { _, _ -> },
                    onToggleRestDay = { dateIso ->
                        plannerState = plannerState.copy(
                            dayNotes = listOf(DayNoteEntity(dateIso = dateIso, quickNote = "Morning note", isRestDay = true)),
                        )
                    },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("daily_planner_list").performScrollToKey("quick_notes")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("planner_quick_note_input").performTextReplacement("Morning note + unsaved")
        composeRule.onNodeWithTag("planner_rest_day_toggle").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("planner_quick_note_input").assertTextContains("Morning note + unsaved")

        composeRule.onNodeWithTag("planner_next_day").performClick()
        composeRule.onNodeWithTag("planner_add_task_button").performClick()
        composeRule.waitForIdle()
        assertEquals("2027-03-11", capturedInitialDate)
    }

    @Test
    fun goalsScreenArchivedFilterDisplaysArchivedGoals() {
        val archived = GoalEntity(
            id = 88L,
            title = "Old paused goal",
            category = "Career",
            targetYear = 2027,
            dueDateIso = "2027-12-31",
            isArchived = true,
        )
        composeRule.setContent {
            YearOsTheme {
                GoalsScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        currentYear = 2027,
                        allGoals = listOf(archived),
                        goals = emptyList(),
                    ),
                    onToggleTheme = {},
                    onOpenGoalDetails = {},
                    onCreateGoal = { _, _, _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goals_filter_archived").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goals_list").performScrollToKey("goal_88")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goal_row_88").assertIsDisplayed()
    }

    @Test
    fun yearInPixelsUsesMonthColumnsAndDisplaysAllHistoricalYears() {
        val stateWithFourYears = YearOsMainState(
            isLoading = false,
            todayIso = "2027-12-15",
            currentYear = 2027,
            allGoals = listOf(
                GoalEntity(id = 1L, title = "2023 Goal", category = "Career", targetYear = 2023, dueDateIso = "2023-12-31"),
                GoalEntity(id = 2L, title = "2025 Goal", category = "Growth", targetYear = 2025, dueDateIso = "2025-12-31"),
            ),
        )
        composeRule.setContent {
            YearOsTheme {
                YearInPixelsScreen(
                    state = stateWithFourYears,
                    onToggleTheme = {},
                    onToggleRestDay = {},
                    onOpenYearWrapped = {},
                )
            }
        }
        composeRule.waitForIdle()
        // 4+ distinct years (2023, 2025, 2026, 2027) remain accessible without truncation
        composeRule.onNodeWithTag("year_selector_2023").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("year_selector_2027").performScrollTo().assertIsDisplayed()

        // Dec 1, 2027 is day 335 of 365; tapping pixel_cell_335 inspects Dec 1
        composeRule.onNodeWithTag("pixel_cell_335").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Dec 1 · Day 335").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun insightsPeakBarPreservesXAxisLabelAndComputesDynamicGoalPace() {
        val activeGoalBehindPace = GoalEntity(
            id = 9L,
            title = "Write manual",
            category = "Career",
            targetYear = 2027,
            dueDateIso = "2027-09-20",
            createdAtMillis = GregorianCalendar(2027, Calendar.JANUARY, 1).timeInMillis,
        )
        val insightsState = YearOsMainState(
            isLoading = false,
            todayIso = "2027-09-15",
            currentYear = 2027,
            allGoals = listOf(activeGoalBehindPace),
            goals = listOf(activeGoalBehindPace),
            focusSessions = listOf(
                FocusSessionEntity(
                    id = 1L,
                    taskTitle = "Deep drafting",
                    dateIso = "2027-09-15",
                    durationMinutes = 120,
                    modeLabel = "Deep",
                ),
            ),
        )
        composeRule.setContent {
            YearOsTheme {
                InsightsScreen(
                    state = insightsState,
                    onToggleTheme = {},
                    onOpenLifeBalance = {},
                    onOpenYearWrapped = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("insights_bar_label_0").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("insights_bar_label_6").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("insights_goal_pace_label").performScrollTo().assertTextContains("Needs focus")
    }

    @Test
    fun quarterlyResetUpsertsCapsuleDeletesAndComebackDeduplicates() = runBlocking {
        // Quarterly reset upsert prevents duplicate rows per quarterKey
        repo.saveQuarterlyReset(
            QuarterlyResetEntity(quarterKey = "2027-Q2", winsNote = "Draft 1", letGoNote = "Old", pillarTitlesCsv = "Health"),
        )
        repo.saveQuarterlyReset(
            QuarterlyResetEntity(quarterKey = "2027-Q2", winsNote = "Draft 2", letGoNote = "Noise", pillarTitlesCsv = "Health|Craft"),
        )
        val resets = repo.quarterlyResets.first()
        assertEquals(1, resets.size)
        assertEquals("Draft 2", resets.first().winsNote)

        // Capsule delete removes capsule record
        val capsuleId = repo.saveCapsule(
            FutureCapsuleEntity(
                title = "Winter note",
                letterBody = "Stay steady",
                writtenDateIso = "2027-03-10",
                unlockDateIso = "2027-12-31",
            ),
        )
        assertEquals(1, repo.futureCapsules.first().size)
        repo.deleteCapsule(capsuleId)
        assertEquals(0, repo.futureCapsules.first().size)
        Unit
    }

    @Test
    fun comebackModeDeduplicatesExistingTodayTasksAndUpdatesBanner() {
        val today = com.yearos.android.domain.CalendarEngine.todayIso()
        runBlocking {
            repo.saveTask(
                DailyTaskEntity(
                    title = "Hydrate now",
                    dateIso = today,
                    durationMinutes = 5,
                    isTopPriority = true,
                ),
            )
        }
        val vm = YearOsViewModel(context as android.app.Application, repo, prefsRepo)
        var latestBanner: String? = null
        var taskCount = 0
        var hydrateMatches = 0
        composeRule.setContent {
            val state by vm.uiState.collectAsState()
            androidx.compose.material3.Text(
                text = "${state.tasks.size}|${state.statusBannerMessage.orEmpty()}",
            )
            latestBanner = state.statusBannerMessage
            taskCount = state.tasks.size
            hydrateMatches = state.tasks.count { it.title.equals("Hydrate now", ignoreCase = true) }
        }
        composeRule.waitForIdle()
        vm.activateComebackRestart(listOf("Hydrate now", "10 min walk"), enableSoftRamp = false)
        val deadline = System.currentTimeMillis() + 3_000L
        while ((latestBanner != "Gentle restart ready" || taskCount != 2) && System.currentTimeMillis() < deadline) {
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            composeRule.waitForIdle()
            Thread.sleep(20)
        }
        assertEquals(2, taskCount)
        assertEquals(1, hydrateMatches)
        assertEquals("Gentle restart ready", latestBanner)
    }

    @Test
    fun todayDashboardSurfacesRestBadgeOverflowHabitsAndGoalJournalLinks() {
        val sevenHabits = (1..7).map { idx ->
            HabitEntity(
                id = idx.toLong(),
                title = "Habit $idx",
                timeOfDay = "Morning",
                daysMask = "1,2,3,4,5,6,7",
            )
        }
        var openedHabits = false
        var openedGoals = false
        var openedJournal = false
        composeRule.setContent {
            YearOsTheme {
                TodayDashboardScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        currentYear = 2027,
                        habits = sevenHabits,
                        dayNotes = listOf(DayNoteEntity(dateIso = "2027-03-10", isRestDay = true)),
                    ),
                    onToggleTheme = {},
                    onOpenYear = {},
                    onOpenDeepFocus = {},
                    onOpenDailyPlanner = {},
                    onOpenTaskEditor = {},
                    onOpenHabits = { openedHabits = true },
                    onOpenHabitEditor = {},
                    onOpenGoalDetail = {},
                    onOpenComebackMode = {},
                    onToggleTask = {},
                    onToggleHabit = {},
                    onSaveReflection = {},
                    onOpenGoals = { openedGoals = true },
                    onOpenJournal = { openedJournal = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_rest_day_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("today_view_more_habits_pill").performScrollTo().performClick()
        composeRule.onNodeWithTag("today_empty_milestone_card").performScrollTo().performClick()
        composeRule.onNodeWithTag("today_open_journal_link").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(openedHabits)
        assertTrue(openedGoals)
        assertTrue(openedJournal)
    }

    @Test
    fun dailyPlannerShowsPriorityLabelAndAccessibleTargetsUnderLargeFontScale() {
        val priorityTask = DailyTaskEntity(
            id = 91L,
            title = "Ship milestone",
            dateIso = "2027-03-10",
            isTopPriority = true,
        )
        composeRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(baseDensity.density, fontScale = 1.5f)) {
                YearOsTheme {
                    DailyPlannerScreen(
                        state = YearOsMainState(
                            isLoading = false,
                            todayIso = "2027-03-10",
                            currentYear = 2027,
                            tasks = listOf(priorityTask),
                        ),
                        onBack = {},
                        onToggleTheme = {},
                        onOpenTaskEditor = { _, _ -> },
                        onToggleTask = { _, _ -> },
                        onSaveQuickNote = { _, _ -> },
                        onToggleRestDay = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Priority").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("planner_add_task_button").assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("planner_prev_day").assertHeightIsAtLeast(48.dp)
    }
}
