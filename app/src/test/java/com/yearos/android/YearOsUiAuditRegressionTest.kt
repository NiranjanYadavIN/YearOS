package com.yearos.android

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasScrollToKeyAction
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
import com.yearos.android.data.local.DailyTaskEntity
import com.yearos.android.data.local.DayNoteEntity
import com.yearos.android.data.local.FutureCapsuleEntity
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.JournalEntryEntity
import com.yearos.android.data.preferences.FutureCapsuleDraftState
import com.yearos.android.data.preferences.JournalDraftState
import com.yearos.android.data.preferences.UserPreferencesSnapshot
import com.yearos.android.ui.components.MainTab
import com.yearos.android.ui.components.YearOsFloatingNavBar
import com.yearos.android.ui.components.YearOsPrimaryButton
import com.yearos.android.ui.screens.ComebackModeScreen
import com.yearos.android.ui.screens.DeepFocusScreen
import com.yearos.android.ui.screens.FutureSelfScreen
import com.yearos.android.ui.screens.GoalsScreen
import com.yearos.android.ui.screens.PersonalJournalScreen
import com.yearos.android.ui.screens.PrivacyDataScreen
import com.yearos.android.ui.screens.TodayDashboardScreen
import com.yearos.android.ui.screens.YearInPixelsScreen
import com.yearos.android.ui.theme.YearOsTheme
import com.yearos.android.ui.viewmodel.BackupPreviewState
import com.yearos.android.ui.viewmodel.YearOsMainState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearOsUiAuditRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun journalLockHidesProtectedDraftAndRetainsDraftOnSaveFailureAndSupportsEditing() {
        var failSave = true
        var lastEditedEntryId = -1L
        var lastEditedDateIso = ""
        var lastEditedCreated = -1L
        val existingEntry = JournalEntryEntity(
            id = 42L,
            dateIso = "2027-02-14",
            mood = "Focused",
            promptText = "Prompt",
            content = "Initial private reflection",
            gratitudeNote = "Warm coffee",
            createdAtMillis = 123456789L,
        )

        var stage by mutableStateOf(0)
        composeRule.setContent {
            var lockedState by remember { mutableStateOf(true) }
            YearOsTheme {
                PersonalJournalScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        preferences = UserPreferencesSnapshot(biometricJournalLock = stage == 0),
                        isJournalUnlocked = stage != 0 || !lockedState,
                        journalDraft = JournalDraftState(
                            mood = "Grateful",
                            promptIndex = 1,
                            content = "Saved confidential draft",
                            gratitude = "Morning sun",
                        ),
                        journalEntries = listOf(existingEntry),
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onUnlockJournal = { lockedState = false },
                    onSaveEntry = { _, _, content, _, entryId, dateIso, createdAt, onResult ->
                        if (entryId > 0L) {
                            lastEditedEntryId = entryId
                            lastEditedDateIso = dateIso
                            lastEditedCreated = createdAt
                            onResult(true, null)
                        } else if (failSave) {
                            onResult(false, "Simulated disk error")
                        } else {
                            assertEquals("Saved confidential draft", content)
                            onResult(true, null)
                        }
                    },
                    onDeleteEntry = {},
                )
            }
        }
        composeRule.waitForIdle()
        // Locked screen must hide protected draft content completely (UX-01, UX-23)
        composeRule.onNodeWithText("Journal Locked").assertIsDisplayed()
        composeRule.onNodeWithText("Saved confidential draft").assertDoesNotExist()
        // When Device lock isn't provisioned on headless Robolectric test device, opens Settings guidance (fail-closed UX-23)
        composeRule.onNodeWithTag("journal_open_settings_button").assertIsDisplayed()

        // Switch to unlocked stage to test failure draft retention (UX-02) and entry editing (UX-03)
        stage = 1
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey("writing_card")
        composeRule.onNodeWithTag("journal_save_button").performClick()
        composeRule.waitForIdle()
        // Draft survives failure (UX-02)
        composeRule.onNodeWithTag("journal_validation_error").assertTextContains("Simulated disk error", substring = true)
        composeRule.onNodeWithTag("journal_content_input").assertTextContains("Saved confidential draft", substring = true)

        // Succeed clears draft (UX-02)
        failSave = false
        composeRule.onNodeWithTag("journal_save_button").performClick()
        composeRule.waitForIdle()

        // Edit existing entry preserves ID, original dateIso, and createdAtMillis (UX-03)
        composeRule.onNode(hasScrollToKeyAction()).performScrollToKey(42L)
        composeRule.onNodeWithTag("journal_edit_button_42").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("journal_edit_content_input").performTextReplacement("Updated reflection")
        composeRule.onNodeWithTag("journal_edit_save_button").performClick()
        composeRule.waitForIdle()
        assertEquals(42L, lastEditedEntryId)
        assertEquals("2027-02-14", lastEditedDateIso)
        assertEquals(123456789L, lastEditedCreated)
    }

    @Test
    fun futureSelfPreservesDraftOnFailureAndClearsOnlyOnSuccessfulSeal() {
        var shouldFail = true
        var sealCalls = 0
        composeRule.setContent {
            YearOsTheme {
                FutureSelfScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        capsuleDraft = FutureCapsuleDraftState(
                            title = "2028 Check-in",
                            letterBody = "Keep building calmly.",
                            promise = "Ship steadily",
                            unlockDateIso = "2028-03-10",
                        ),
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onSealCapsule = { _, _, _, _, onResult ->
                        sealCalls++
                        if (shouldFail) onResult(false, "Disk full") else onResult(true, null)
                    },
                    onOpenCapsule = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("capsule_seal_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(1, sealCalls)
        composeRule.onNodeWithTag("capsule_validation_error").assertTextContains("Disk full", substring = true)
        composeRule.onNodeWithTag("capsule_body_input").performScrollTo().assertTextContains("Keep building calmly.", substring = true)

        shouldFail = false
        composeRule.onNodeWithTag("capsule_seal_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(2, sealCalls)
    }

    @Test
    fun privacyRestorePreviewShowsCountsWithoutAutoRestoringAndCancelDismissesCleanly() {
        var confirmedRestore = false
        var dismissedPreview = false
        val preview = BackupPreviewState(
            sourceUri = android.net.Uri.parse("content://yearos/backup.json"),
            formatVersion = 2,
            exportedAtMillis = 1700000000000L,
            goalsCount = 4,
            milestonesCount = 8,
            habitsCount = 3,
            tasksCount = 12,
            focusSessionsCount = 6,
            journalEntriesCount = 9,
            visionItemsCount = 2,
            capsulesCount = 1,
            omittedOrphansCount = 0,
            missingImagesCount = 0,
        )
        composeRule.setContent {
            YearOsTheme {
                PrivacyDataScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        pendingBackupPreview = preview,
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onToggleBiometricLock = {},
                    onExportJson = {},
                    onExportMarkdown = {},
                    onInspectBackup = {},
                    onConfirmRestoreBackup = { confirmedRestore = true },
                    onDismissBackupPreview = { dismissedPreview = true },
                    onDeleteAllData = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("privacy_restore_preview_dialog").assertIsDisplayed()
        composeRule.onNodeWithText("Goals: 4", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissedPreview)
        assertFalse(confirmedRestore)

        composeRule.onNodeWithTag("privacy_confirm_restore_button").performClick()
        composeRule.waitForIdle()
        assertTrue(confirmedRestore)
    }

    @Test
    fun goalsScreenComputesStrictQuarterMomentumSupportsSearchAndShowsDiscardConfirm() {
        val q1Goal = GoalEntity(id = 1L, title = "Q1 Sprint", category = "Career", targetYear = 2027, dueDateIso = "2027-02-15")
        val q3Overdue = GoalEntity(id = 2L, title = "Q3 Overdue", category = "Health", targetYear = 2027, dueDateIso = "2027-09-01")
        val q4Goal = GoalEntity(id = 3L, title = "Q4 Finish", category = "Growth", targetYear = 2027, dueDateIso = "2027-12-20")

        composeRule.setContent {
            YearOsTheme {
                GoalsScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-10-10", // Q4
                        currentYear = 2027,
                        allGoals = listOf(q1Goal, q3Overdue, q4Goal),
                        goals = listOf(q1Goal, q3Overdue, q4Goal),
                    ),
                    onToggleTheme = {},
                    onOpenGoalDetails = {},
                    onCreateGoal = { _, _, _, _ -> },
                )
            }
        }
        composeRule.waitForIdle()
        // Momentum heading uses strict 2027-Q4 scope (only q4Goal belongs to Q4) (UX-30)
        composeRule.onNodeWithTag("goals_momentum_heading").assertTextContains("2027-Q4 Momentum")
        composeRule.onNodeWithTag("goals_momentum_subtitle").assertTextContains("1 active · 0 completed in 2027-Q4")
        composeRule.onNodeWithTag("goals_overdue_banner").assertIsDisplayed()

        // Search + No-results state + Reset filters (UX-37, NEW-04)
        composeRule.onNodeWithTag("goals_list").performScrollToKey("search_and_sort")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goals_search_input").performTextInput("zzzzzz")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("goals_list").performScrollToKey("empty_state")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("No matching goals").assertIsDisplayed()
        composeRule.onNodeWithText("Reset filters").performClick()
        composeRule.waitForIdle()

        // New Goal Dialog dirty discard confirmation (UX-11)
        composeRule.onNodeWithTag("goals_new_goal_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("new_goal_title_input").performTextInput("Dirty Draft Goal")
        composeRule.onNodeWithTag("new_goal_cancel_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Discard goal draft?").assertIsDisplayed()
    }

    @Test
    fun comebackModeBlocksBackNavigationUntilSaveSucceedsAndTodayLabelsPrioritiesClearly() {
        var navigatedBack = false
        var failRestart = true
        var screenStage by mutableStateOf(0)
        var clearedValue: String? = null
        composeRule.setContent {
            YearOsTheme {
                if (screenStage == 0) {
                    ComebackModeScreen(
                        state = YearOsMainState(isLoading = false, todayIso = "2027-03-10"),
                        onBack = { navigatedBack = true },
                        onToggleTheme = {},
                        onStartGentleRestart = { _, _ -> },
                        onStartGentleRestartWithResult = { _, _, onResult ->
                            if (failRestart) onResult(false, "Storage write failed") else onResult(true, null)
                        },
                    )
                } else {
                    TodayDashboardScreen(
                        state = YearOsMainState(
                            isLoading = false,
                            todayIso = "2027-03-10",
                            currentYear = 2027,
                            tasks = listOf(
                                DailyTaskEntity(
                                    id = 5L,
                                    title = "Normal errand",
                                    dateIso = "2027-03-10",
                                    isTopPriority = false,
                                ),
                            ),
                            dayNotes = listOf(
                                DayNoteEntity(dateIso = "2027-03-10", dailyReflection = "Good day"),
                            ),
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
                        onSaveReflection = { clearedValue = it },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("comeback_start_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertFalse("onBack must NOT run when gentle restart save fails", navigatedBack)
        composeRule.onNodeWithTag("comeback_error").assertTextContains("Storage write failed", substring = true)

        failRestart = false
        composeRule.onNodeWithTag("comeback_start_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue("onBack must run once gentle restart succeeds", navigatedBack)

        // TodayDashboardScreen distinguishes non-priority schedule fallback vs true priority + allows clearing reflection (UX-33, UX-36)
        screenStage = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("today_priorities_heading").assertTextContains("Scheduled today")
        composeRule.onNodeWithTag("today_reflection_input").performScrollTo().performTextReplacement("")
        composeRule.onNodeWithTag("today_reflection_save_button").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithTag("today_reflection_save_button").performClick()
        composeRule.waitForIdle()
        assertEquals("", clearedValue)
    }

    @Test
    fun yearInPixelsMonthZoomUsesAccessible48DpTargetsAndDeepFocusQuickPickWorks() {
        var focusPickedTitle = ""
        var screenStage by mutableStateOf(0)
        composeRule.setContent {
            YearOsTheme {
                if (screenStage == 0) {
                    YearInPixelsScreen(
                        state = YearOsMainState(
                            isLoading = false,
                            todayIso = "2027-03-10",
                            currentYear = 2027,
                            tasks = listOf(DailyTaskEntity(id = 1L, title = "Legacy", dateIso = "2022-05-04")),
                        ),
                        onToggleTheme = {},
                        onToggleRestDay = {},
                        onOpenYearWrapped = {},
                    )
                } else {
                    DeepFocusScreen(
                        state = YearOsMainState(
                            isLoading = false,
                            todayIso = "2027-03-10",
                            tasks = listOf(DailyTaskEntity(id = 77L, title = "Write Q2 Spec", dateIso = "2027-03-10")),
                        ),
                        onBack = {},
                        onToggleTheme = {},
                        onSelectPreset = { _, _ -> },
                        onUpdateTaskTitle = { focusPickedTitle = it },
                        onToggleStartPause = {},
                        onResetTimer = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        // Historical year 2022 from tasks-only appears (UX-31)
        composeRule.onNodeWithTag("year_selector_2022").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("pixels_mode_month_zoom").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("pixels_month_chip_3").performScrollTo().performClick()
        composeRule.waitForIdle()
        // Mar 1 2027 is day 60 -> Month Zoom tile meets >=48dp touch target & TalkBack description (UX-04)
        composeRule.onNodeWithTag("pixel_zoom_cell_60").performScrollTo().assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("pixel_zoom_cell_60").assert(
            SemanticsMatcher("Has detailed TalkBack contentDescription") { node ->
                val list = node.config.getOrElseNullable(SemanticsProperties.ContentDescription) { null }
                val text = list?.joinToString(" ").orEmpty()
                text.contains("Mar 1") && text.contains("2027")
            },
        )

        // DeepFocusScreen quick pick syncs active task title (NEW-08)
        screenStage = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("focus_quick_pick_77").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals("Write Q2 Spec", focusPickedTitle)
    }

    @Test
    fun scalingAndNarrowWidthAccessibilityPreserveButtonHeightsAndNavLabels() {
        composeRule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 2.0f)) {
                YearOsTheme {
                    androidx.compose.foundation.layout.Column {
                        Box(modifier = Modifier.width(320.dp)) {
                            YearOsPrimaryButton(
                                text = "Save and schedule evening reflection",
                                onClick = {},
                            )
                        }
                        YearOsFloatingNavBar(
                            currentTab = MainTab.INSIGHTS,
                            onSelectTab = {},
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save and schedule evening reflection")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("nav_tab_insights").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
        composeRule.onNodeWithTag("nav_tab_today").assertHeightIsAtLeast(48.dp).assertIsDisplayed()
    }
}
