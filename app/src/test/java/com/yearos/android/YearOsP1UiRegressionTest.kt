package com.yearos.android

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
import com.yearos.android.data.local.GoalEntity
import com.yearos.android.data.local.HabitEntity
import com.yearos.android.data.local.LifeBalanceEntity
import com.yearos.android.data.local.MilestoneEntity
import com.yearos.android.ui.screens.GoalDetailsScreen
import com.yearos.android.ui.screens.HabitTrackerScreen
import com.yearos.android.ui.screens.LifeBalanceScreen
import com.yearos.android.ui.screens.OnboardingScreen
import com.yearos.android.ui.screens.ProfileSettingsScreen
import com.yearos.android.ui.theme.YearOsTheme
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
class YearOsP1UiRegressionTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun goalDetailsRetainsDirtyEditsOnSaveFailureAndTriggersMilestoneDelete() {
        val goal = GoalEntity(
            id = 10L,
            title = "Ship v1",
            category = "Career",
            targetYear = 2027,
            dueDateIso = "2027-12-31",
            whyNote = "Original reason",
        )
        val milestone = MilestoneEntity(id = 21L, goalId = 10L, title = "RC build", dueDateIso = "2027-10-01")
        var deletedMilestoneId = -1L
        var failSave = true

        composeRule.setContent {
            YearOsTheme {
                GoalDetailsScreen(
                    goalId = 10L,
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        allGoals = listOf(goal),
                        milestones = listOf(milestone),
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onSaveGoal = { _, _, _, _, _ -> },
                    onSaveGoalWithResult = { _, _, _, _, _, onResult ->
                        if (failSave) onResult(false, "Save error") else onResult(true, null)
                    },
                    onToggleGoalComplete = {},
                    onArchiveGoal = {},
                    onUnarchiveGoal = {},
                    onAddMilestone = { _, _, _ -> },
                    onToggleMilestone = {},
                    onDeleteMilestone = { deletedMilestoneId = it.id },
                    onOpenHabitEditor = {},
                )
            }
        }
        composeRule.waitForIdle()
        // Edit Why note and trigger failed save -> dirty value survives (UX-20)
        composeRule.onNodeWithTag("goal_why_input").performScrollTo().performTextReplacement("Updated durable why")
        composeRule.onNodeWithTag("goal_save_changes_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Save error").assertIsDisplayed()
        composeRule.onNodeWithTag("goal_why_input").assertTextContains("Updated durable why", substring = true)

        // Delete milestone invokes delete handler (Undo banner wired via ViewModel) (UX-16)
        composeRule.onNodeWithTag("milestone_delete_21").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertEquals(21L, deletedMilestoneId)
    }

    @Test
    fun habitTrackerSupportsPauseAndResumeSectionAndDateSwitching() {
        val activeHabit = HabitEntity(id = 1L, title = "Morning Stretch", timeOfDay = "Morning", isActive = true)
        var currentActive by mutableStateOf(true)
        var lastToggledDate = ""

        composeRule.setContent {
            val habit = activeHabit.copy(isActive = currentActive)
            YearOsTheme {
                HabitTrackerScreen(
                    state = YearOsMainState(
                        isLoading = false,
                        todayIso = "2027-03-10",
                        habits = if (currentActive) listOf(habit) else emptyList(),
                        allHabits = listOf(habit),
                    ),
                    onBack = {},
                    onToggleTheme = {},
                    onToggleHabitForDate = { _, dateIso -> lastToggledDate = dateIso },
                    onOpenHabitEditor = {},
                    onSetHabitActive = { _, active -> currentActive = active },
                )
            }
        }
        composeRule.waitForIdle()
        // Tap yesterday chip (2027-03-09) -> toggle logs against 2027-03-09 (NEW-03)
        composeRule.onNodeWithTag("habits_day_chip_2027-03-09").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("habit_toggle_1").performClick()
        composeRule.waitForIdle()
        assertEquals("2027-03-09", lastToggledDate)

        // Pause habit -> moves to collapsible Paused section -> Resume restores active (UX-17)
        composeRule.onNodeWithTag("habit_pause_1").performClick()
        composeRule.waitForIdle()
        assertFalse(currentActive)
        composeRule.onNodeWithTag("habits_paused_header").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("habit_resume_1").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(currentActive)
    }

    @Test
    fun lifeBalanceShowsUnsavedIndicatorOnEditAndOnboardingSkipCreatesNoData() {
        var stage by mutableStateOf(0)
        var skipped = false
        var completed = false

        composeRule.setContent {
            YearOsTheme {
                if (stage == 0) {
                    LifeBalanceScreen(
                        state = YearOsMainState(
                            isLoading = false,
                            todayIso = "2027-03-10",
                            lifeBalanceEntries = listOf(
                                LifeBalanceEntity(
                                    id = 1L,
                                    dateIso = "2027-03-01",
                                    health = 5,
                                    career = 5,
                                    finances = 5,
                                    relationships = 5,
                                    personalGrowth = 5,
                                    mentalWellbeing = 5,
                                    recreation = 5,
                                ),
                            ),
                        ),
                        onBack = {},
                        onToggleTheme = {},
                        onSaveCheckIn = { _, _, _, _, _, _, _ -> },
                    )
                } else {
                    OnboardingScreen(
                        onToggleTheme = {},
                        onComplete = { _, _, _, _ -> completed = true },
                        onSkip = { skipped = true },
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("balance_unsaved_badge").assertDoesNotExist()
        composeRule.onNodeWithTag("balance_slider_health")
            .performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(9f) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("balance_unsaved_badge").assertIsDisplayed()

        // Onboarding starts unselected and Skip produces no unintended completion payload (UX-07)
        stage = 1
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onboarding_skip_button").performClick()
        composeRule.waitForIdle()
        assertTrue(skipped)
        assertFalse(completed)
    }

    @Test
    fun profileSettingsExposesReplayQuickTourRow() {
        var replayed = false
        composeRule.setContent {
            YearOsTheme {
                ProfileSettingsScreen(
                    state = YearOsMainState(isLoading = false),
                    onToggleTheme = {},
                    onSelectThemeMode = {},
                    onUpdateProfile = { _, _ -> },
                    onOpenJournal = {},
                    onOpenVisionBoard = {},
                    onOpenFutureSelf = {},
                    onOpenNinetyDayReset = {},
                    onOpenComebackMode = {},
                    onOpenYearWrapped = {},
                    onOpenNotifications = {},
                    onOpenPrivacyData = {},
                    onReplayCoachMarks = { replayed = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_replay_tour").performScrollTo().performClick()
        composeRule.waitForIdle()
        assertTrue(replayed)
    }
}
