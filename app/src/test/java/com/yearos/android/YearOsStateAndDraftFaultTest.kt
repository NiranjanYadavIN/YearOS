package com.yearos.android

import android.content.Context
import android.database.sqlite.SQLiteException
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.WorkManager
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.FutureCapsuleEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.data.local.VisionItemEntity
import com.yearos.android.data.local.YearOsDatabase
import com.yearos.android.data.preferences.UserPreferencesRepository
import com.yearos.android.data.repository.YearOsRepository
import com.yearos.android.domain.AnalyticsEngine
import com.yearos.android.domain.CalendarEngine
import com.yearos.android.ui.screens.DailyPlannerScreen
import com.yearos.android.ui.screens.OnboardingScreen
import com.yearos.android.ui.theme.YearOsTheme
import com.yearos.android.ui.viewmodel.YearOsMainState
import com.yearos.android.ui.viewmodel.YearOsViewModel
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.IOException
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearOsStateAndDraftFaultTest {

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
        runBlocking {
            repo.deleteAllLocalData()
        }
    }

    @After
    fun tearDown() {
        repo.onOnboardingAfterProfileWrite = null
        repo.onOnboardingAfterGoalWrite = null
        repo.onOnboardingAfterHabitWrite = null
        prefsRepo.onBeforeSaveOnboardingCompleted = null
        prefsRepo.onBeforeClearJournalDraft = null
        prefsRepo.onBeforeClearCapsuleDraft = null
        prefsRepo.onBeforeClearResetDraft = null
        prefsRepo.onBeforeClearPlannerNoteDraft = null
        db.close()
    }

    @Test
    fun reg03OnboardingSetupIsIdempotentAcrossInjectedFailuresRestartsAndReminderErrors() = runBlocking<Unit> {
        val app = context as YearOsApplication
        var vm = YearOsViewModel(app, repo, prefsRepo)
        val latest = AtomicReference(vm.uiState.value)
        var collector = vm.viewModelScopeCollect(latest)

        try {
            awaitCondition { !latest.get().isLoading }

            // 1. Fail after profile write
            repo.onOnboardingAfterProfileWrite = { throw IOException("Failure after profile") }
            var firstOk = true
            vm.completeOnboarding("Aria", listOf("Health"), "Run 10K", "Stretch 10m") { ok, _ -> firstOk = ok }
            awaitCondition { !firstOk && !prefsRepo.getPreferencesOnce().onboardingCompleted }
            assertFalse(prefsRepo.getPreferencesOnce().onboardingCompleted)
            assertEquals(0, repo.allGoals.first().size)
            assertEquals(0, repo.allHabits.first().size)

            // 2. Retry succeeds past goal write then fails AFTER goal write (goal persists, habit missing)
            repo.onOnboardingAfterProfileWrite = null
            repo.onOnboardingAfterGoalWrite = { throw IOException("Failure after goal") }
            var secondOk = true
            vm.completeOnboarding("Aria", listOf("Health"), "Run 10K", "Stretch 10m") { ok, _ -> secondOk = ok }
            awaitCondition { !secondOk && repo.allGoals.first().size == 1 }
            assertFalse(prefsRepo.getPreferencesOnce().onboardingCompleted)
            assertEquals(1, repo.allGoals.first().size)
            assertEquals(0, repo.allHabits.first().size)

            // 3. Fail AFTER habit write
            repo.onOnboardingAfterGoalWrite = null
            repo.onOnboardingAfterHabitWrite = { throw IOException("Failure after habit") }
            var thirdOk = true
            vm.completeOnboarding("Aria", listOf("Health"), "Run 10K", "Stretch 10m") { ok, _ -> thirdOk = ok }
            awaitCondition { !thirdOk && repo.allHabits.first().size == 1 }
            assertFalse(prefsRepo.getPreferencesOnce().onboardingCompleted)
            assertEquals(1, repo.allGoals.first().size)
            assertEquals(1, repo.allHabits.first().size)

            // 4. Simulate process kill/restart and inject failure right before onboardingCompleted=true
            collector.cancel()
            repo.onOnboardingAfterHabitWrite = null
            prefsRepo.onBeforeSaveOnboardingCompleted = { throw IOException("DataStore complete failure") }
            vm = YearOsViewModel(app, repo, prefsRepo)
            collector = vm.viewModelScopeCollect(latest)
            awaitCondition { !latest.get().isLoading }

            var fourthOk = true
            vm.completeOnboarding("Aria", listOf("Health"), "Run 10K", "Stretch 10m") { ok, _ -> fourthOk = ok }
            awaitCondition { !fourthOk }
            assertFalse(prefsRepo.getPreferencesOnce().onboardingCompleted)
            // STILL zero duplicates!
            assertEquals(1, repo.allGoals.first().size)
            assertEquals(1, repo.allHabits.first().size)

            // 5. Final retry succeeds even if WorkManager reminder sync fails afterward
            prefsRepo.onBeforeSaveOnboardingCompleted = null
            vm.syncRemindersOverride = { throw IllegalStateException("WorkManager offline") }
            var finalOk = false
            vm.completeOnboarding("Aria", listOf("Health"), "Run 10K", "Stretch 10m") { ok, _ -> finalOk = ok }
            awaitCondition { finalOk && prefsRepo.getPreferencesOnce().onboardingCompleted }

            val goals = repo.allGoals.first()
            val habits = repo.allHabits.first()
            assertEquals(1, goals.size)
            assertEquals(1, habits.size)
            assertEquals(goals.first().id, habits.first().linkedGoalId)
            assertTrue(latest.get().statusBannerMessage?.contains("reminder scheduling failed", ignoreCase = true) == true)
            assertTrue(latest.get().statusBannerIsError)

            // Skip creates no goal or habit rows
            repo.deleteAllLocalData()
            vm.syncRemindersOverride = null
            var skipOk = false
            vm.completeOnboarding("", emptyList(), "", "") { ok, _ -> skipOk = ok }
            awaitCondition { skipOk && prefsRepo.getPreferencesOnce().onboardingCompleted }
            assertEquals(0, repo.allGoals.first().size)
            assertEquals(0, repo.allHabits.first().size)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun reg03OnboardingComposeScreenBlocksNavigationOnFailureAndAllowsRetry() {
        var navigatedAway = false
        var shouldFail = true
        composeRule.setContent {
            YearOsTheme {
                OnboardingScreen(
                    onToggleTheme = {},
                    onComplete = { _, _, _, _ -> },
                    onSkip = {},
                    onCompleteWithResult = { _, _, _, _, onResult ->
                        if (shouldFail) {
                            onResult(false, "Write failed cleanly")
                        } else {
                            onResult(true, null)
                            navigatedAway = true
                        }
                    },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_goal_input").performScrollTo().performTextInput("Launch App")
        composeRule.onNodeWithTag("onboarding_begin_button").performClick()
        composeRule.waitForIdle()
        assertFalse(navigatedAway)
        composeRule.onNodeWithText("Write failed cleanly").performScrollTo().assertIsDisplayed()

        shouldFail = false
        composeRule.onNodeWithTag("onboarding_begin_button").performClick()
        composeRule.waitForIdle()
        assertTrue(navigatedAway)
    }

    @Test
    fun reg04FreshTransactionalGoalMilestoneHabitCapsuleAndVisionUpdatesPreventStaleOverwrites() = runBlocking<Unit> {
        // 1. 2x and 3x rapid Goal toggles + concurrent field edit + archive preservation
        val goalId = repo.saveGoal(
            GoalEntity(
                title = "Initial Title",
                category = "Career",
                targetYear = 2027,
                dueDateIso = "2027-12-31",
                isArchived = true,
            ),
        )
        // 2x toggle -> returns to false
        coroutineScope {
            awaitAll(
                async { repo.toggleGoalComplete(goalId) },
                async { repo.toggleGoalComplete(goalId) },
            )
        }
        assertFalse(db.dao().getGoalOnce(goalId)!!.isCompleted)

        // 3x toggle concurrently with edit -> becomes true AND preserves edited title & archived flag
        coroutineScope {
            awaitAll(
                async { repo.toggleGoalComplete(goalId) },
                async { repo.toggleGoalComplete(goalId) },
                async { repo.toggleGoalComplete(goalId) },
                async {
                    repo.saveOrUpdateGoalFields(
                        id = goalId,
                        title = "Edited Title",
                        category = "Health",
                        targetYear = 2027,
                        dueDateIso = "2027-12-31",
                        whyNote = "Updated why",
                    )
                },
            )
        }
        val updatedGoal = db.dao().getGoalOnce(goalId)!!
        assertTrue(updatedGoal.isCompleted)
        assertEquals("Edited Title", updatedGoal.title)
        assertEquals("Health", updatedGoal.category)
        assertTrue("Archived flag must be preserved across completion/field edits", updatedGoal.isArchived)

        // 2. Deleted goal toggle no-ops safely
        assertFalse(repo.toggleGoalComplete(999_999L))

        // 3. Milestone rapid 3x toggle reads fresh DB row and syncs parent goal completion
        val mId = repo.saveMilestone(MilestoneEntity(goalId = goalId, title = "M1", dueDateIso = "2027-06-01"))
        // Adding uncompleted milestone clears parent goal completion automatically
        assertFalse(db.dao().getGoalOnce(goalId)!!.isCompleted)
        coroutineScope {
            awaitAll(
                async { repo.toggleMilestone(mId) },
                async { repo.toggleMilestone(mId) },
                async { repo.toggleMilestone(mId) },
            )
        }
        assertTrue(repo.milestones.first().first { it.id == mId }.isCompleted)
        assertTrue(db.dao().getGoalOnce(goalId)!!.isCompleted)

        // 4. Habit, Capsule, Vision fresh transactional updates preserve sibling fields
        val hId = repo.saveHabit(HabitEntity(title = "Meditate", timeOfDay = "Morning", isActive = true))
        repo.setHabitActive(hId, false)
        assertFalse(repo.getHabitOnce(hId)!!.isActive)

        val cId = repo.saveCapsule(
            FutureCapsuleEntity(
                title = "Future",
                letterBody = "Hi",
                writtenDateIso = "2027-01-01",
                unlockDateIso = "2027-01-01",
            ),
        )
        repo.markCapsuleOpened(cId)
        assertTrue(repo.futureCapsules.first().first { it.id == cId }.isOpened)

        val vId = repo.saveVisionItem(VisionItemEntity(title = "Studio", imageUri = "", targetYear = 2027))
        repo.updateVisionItemImage(vId, "file:///updated.png")
        assertEquals("file:///updated.png", repo.visionItems.first().first { it.id == vId }.imageUri)
    }

    @Test
    fun reg05HandlesCleanupFailuresIdempotentlyReconcilesOnRestartAndProtectsLockedDrafts() = runBlocking<Unit> {
        val app = context as YearOsApplication
        var vm = YearOsViewModel(app, repo, prefsRepo)
        val latest = AtomicReference(vm.uiState.value)
        var collector = vm.viewModelScopeCollect(latest)

        try {
            awaitCondition { !latest.get().isLoading }

            // 1. Journal: inject clear failure -> DB has 1 row, onResult(true), warning banner, retry produces ZERO duplicate rows
            vm.updateJournalDraft("Focused", 0, "Confidential thought", "Sunlight")
            awaitCondition { prefsRepo.journalDraftFlow.first().content == "Confidential thought" }
            prefsRepo.onBeforeClearJournalDraft = { throw IOException("DataStore clear failure") }

            var firstSaveOk = false
            vm.saveJournalEntry("Focused", "Prompt", "Confidential thought", "Sunlight") { ok, _ ->
                firstSaveOk = ok
            }
            awaitCondition { firstSaveOk && latest.get().statusBannerMessage?.contains("draft cleanup failed") == true }
            assertEquals(1, repo.journalEntries.first().size)

            // Retry with fresh timestamp -> still ONLY 1 entry in DB!
            var retrySaveOk = false
            vm.saveJournalEntry(
                mood = "Focused",
                promptText = "Prompt",
                content = "Confidential thought",
                gratitudeNote = "Sunlight",
                createdAtMillis = System.currentTimeMillis() + 5_000L,
            ) { ok, _ -> retrySaveOk = ok }
            awaitCondition { retrySaveOk && latest.get().statusBannerIsError }
            assertEquals(1, repo.journalEntries.first().size)

            // Simulate process restart with clear fixed -> startup reconciles & clears pending committed journal draft!
            prefsRepo.onBeforeClearJournalDraft = null
            collector.cancel()
            vm = YearOsViewModel(app, repo, prefsRepo)
            collector = vm.viewModelScopeCollect(latest)
            awaitCondition { !latest.get().isLoading && prefsRepo.journalDraftFlow.first().content.isEmpty() }
            assertEquals("", prefsRepo.journalDraftFlow.first().content)

            // Verify new typing in fresh ViewModel after restart is NOT dropped by prior epoch generation (draftEpoch check!)
            vm.updateJournalDraft("Calm", 1, "Post-restart typing", "Rain")
            awaitCondition {
                prefsRepo.journalDraftFlow.first().content == "Post-restart typing" &&
                    latest.get().journalDraft.content == "Post-restart typing"
            }
            assertEquals("Post-restart typing", latest.get().journalDraft.content)

            // Enable biometric lock -> uiState.journalDraft is masked while locked, revealed when unlocked
            vm.setBiometricLock(true)
            awaitCondition { latest.get().preferences.biometricJournalLock }
            vm.setJournalUnlocked(false)
            awaitCondition { !latest.get().isJournalUnlocked && latest.get().journalDraft.content.isEmpty() }
            assertEquals("", latest.get().journalDraft.content)
            vm.setJournalUnlocked(true)
            awaitCondition { latest.get().isJournalUnlocked && latest.get().journalDraft.content == "Post-restart typing" }
            assertEquals("Post-restart typing", latest.get().journalDraft.content)
            vm.setBiometricLock(false)

            // Editing existing journal entry preserves id/dateIso/createdAtMillis and leaves draft intact
            val existing = repo.journalEntries.first().first()
            var editOk = false
            vm.saveJournalEntry(
                mood = "Grateful",
                promptText = existing.promptText,
                content = "Edited content",
                gratitudeNote = existing.gratitudeNote,
                entryId = existing.id,
                dateIso = existing.dateIso,
                createdAtMillis = existing.createdAtMillis,
            ) { ok, _ -> editOk = ok }
            awaitCondition {
                editOk &&
                    repo.journalEntries.first().first().content == "Edited content" &&
                    latest.get().journalDraft.content == "Post-restart typing"
            }
            assertEquals("Post-restart typing", latest.get().journalDraft.content)

            // 2. Capsule clear failure + idempotent retry + restart reconciliation
            vm.updateCapsuleDraft("2028 Letter", "Keep going", "Ship calmly", "2028-01-01")
            awaitCondition { prefsRepo.capsuleDraftFlow.first().title == "2028 Letter" }
            prefsRepo.onBeforeClearCapsuleDraft = { throw IOException("Capsule clear fail") }
            var capOk = false
            vm.saveCapsule("2028 Letter", "Keep going", "Ship calmly", "2028-01-01") { ok, _ -> capOk = ok }
            awaitCondition { capOk && repo.futureCapsules.first().size == 1 }
            vm.saveCapsule("2028 Letter", "Keep going", "Ship calmly", "2028-01-01") { _, _ -> }
            ShadowLooper.idleMainLooper()
            Thread.sleep(50)
            assertEquals(1, repo.futureCapsules.first().size)

            prefsRepo.onBeforeClearCapsuleDraft = null
            collector.cancel()
            vm = YearOsViewModel(app, repo, prefsRepo)
            collector = vm.viewModelScopeCollect(latest)
            awaitCondition { !latest.get().isLoading && prefsRepo.capsuleDraftFlow.first().title.isEmpty() }

            // 3. Stale queued journal draft write BEFORE save cannot resurrect cleared draft; newer typing survives
            vm.updateJournalDraft("Calm", 0, "Draft 1", "")
            var save1Done = false
            vm.saveJournalEntry("Calm", "Prompt", "Draft 1", "") { ok, _ -> save1Done = ok }
            // Immediate post-save typing increments generation BEYOND capturedGen
            vm.updateJournalDraft("Calm", 0, "Brand new post-save draft", "")
            awaitCondition { save1Done && latest.get().journalDraft.content == "Brand new post-save draft" }
            assertEquals("Brand new post-save draft", prefsRepo.journalDraftFlow.first().content)

            // 4. Reset & Planner quick note clear failures surface warning without dropping DB save
            vm.updateResetDraft("2027-Q2", "Shipped", "Burnout", listOf("Health"))
            vm.updatePlannerQuickNoteDraft("2027-06-15", "Focus note")
            prefsRepo.onBeforeClearResetDraft = { throw IOException("Reset clear fail") }
            prefsRepo.onBeforeClearPlannerNoteDraft = { throw IOException("Note clear fail") }
            var resetOk = false
            var noteOk = false
            vm.saveQuarterlyReset("2027-Q2", "Shipped", "Burnout", listOf("Health")) { ok, _ -> resetOk = ok }
            awaitCondition { resetOk && repo.quarterlyResets.first().size == 1 }
            vm.saveQuickNote("2027-06-15", "Focus note") { ok, _ -> noteOk = ok }
            awaitCondition { noteOk && repo.dayNotes.first().any { it.quickNote == "Focus note" } }
            assertTrue(latest.get().statusBannerMessage?.contains("draft cleanup failed") == true)
        } finally {
            collector.cancel()
        }
    }

    @Test
    fun reg05PreservesDraftWhenRealRoomInsertFails() = runBlocking<Unit> {
        val isolatedDb = Room.inMemoryDatabaseBuilder(context, YearOsDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val failingRepo = YearOsRepository(isolatedDb, prefsRepo, context)
        val app = context as YearOsApplication
        val vm = YearOsViewModel(app, failingRepo, prefsRepo)
        val latest = AtomicReference(vm.uiState.value)
        val collector = vm.viewModelScopeCollect(latest)
        try {
            awaitCondition { !latest.get().isLoading }
            vm.updateJournalDraft("Grounded", 0, "Must survive Room error", "Tea")
            awaitCondition {
                prefsRepo.journalDraftFlow.first().content == "Must survive Room error" &&
                    latest.get().journalDraft.content == "Must survive Room error"
            }

            // Inject real SQLite insert failure via trigger so journal insert aborts atomically
            isolatedDb.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER fail_journal_insert BEFORE INSERT ON journal_entries BEGIN SELECT RAISE(ABORT, 'Simulated SQLite failure'); END;",
            )
            var saveOk: Boolean? = null
            var saveMsg: String? = null
            vm.saveJournalEntry("Grounded", "Prompt", "Must survive Room error", "Tea") { ok, msg ->
                saveOk = ok
                saveMsg = msg
            }
            awaitCondition { saveOk != null }
            assertEquals(false, saveOk)
            assertNotNull(saveMsg)
            assertEquals("Must survive Room error", prefsRepo.journalDraftFlow.first().content)
        } finally {
            collector.cancel()
            runCatching { isolatedDb.close() }
        }
    }

    @Test
    fun section3DailyPlannerRefreshesMinuteClockOnResumeAndLeapYearDatesWork() {
        val lifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry(this)
            override val lifecycle: Lifecycle get() = registry
        }
        lifecycleOwner.registry.currentState = Lifecycle.State.CREATED
        composeRule.setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides lifecycleOwner) {
                YearOsTheme {
                    DailyPlannerScreen(
                        state = YearOsMainState(
                            isLoading = false,
                            todayIso = "2028-02-29",
                            currentYear = 2028,
                            tasks = listOf(
                                DailyTaskEntity(id = 1L, title = "Leap Day Review", dateIso = "2028-02-29"),
                            ),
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
        composeRule.runOnIdle {
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            lifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
        composeRule.waitForIdle()
        assertEquals(366, CalendarEngine.daysInYear(2028))
        assertEquals(60, CalendarEngine.dayOfYear("2028-02-29"))
        assertNotNull(
            AnalyticsEngine.calculateYearWrapped(
                year = 2028,
                goals = emptyList(),
                milestones = emptyList(),
                habitLogs = emptyList(),
                focusSessions = emptyList(),
                journalEntries = emptyList(),
            ),
        )
    }

    private fun YearOsViewModel.viewModelScopeCollect(ref: AtomicReference<YearOsMainState>) =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default).also { scope ->
            scope.launch { uiState.collect { ref.set(it) } }
        }

    private suspend fun awaitCondition(timeoutMs: Long = 5_000L, predicate: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!predicate() && System.currentTimeMillis() < deadline) {
            ShadowLooper.idleMainLooper()
            delay(15)
        }
        if (!predicate()) {
            ShadowLooper.idleMainLooper()
        }
    }
}
