package com.yearos.android

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.yearos.android.ui.components.QuickAddKind
import com.yearos.android.ui.components.UniversalQuickAddSheet
import com.yearos.android.ui.components.YearOsSpotlightCoachOverlay
import com.yearos.android.ui.theme.YearOsTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class YearOsGuidanceUiTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun spotlightCoachOverlaySupportsBackNextFinishAndSkip() {
        var finished = false
        var dismissed = false
        composeRule.setContent {
            YearOsTheme {
                YearOsSpotlightCoachOverlay(
                    onFinish = { finished = true },
                    onDismiss = { dismissed = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Your Year Pulse").assertIsDisplayed()
        composeRule.onNodeWithTag("coach_step_next").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Universal Quick Add").assertIsDisplayed()
        composeRule.onNodeWithTag("coach_step_back").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Your Year Pulse").assertIsDisplayed()

        // Advance to step 4 and finish
        repeat(3) {
            composeRule.onNodeWithTag("coach_step_next").performClick()
            composeRule.waitForIdle()
        }
        composeRule.onNodeWithText("Private Journal & Backups").assertIsDisplayed()
        composeRule.onNodeWithTag("coach_step_next").performClick()
        composeRule.waitForIdle()
        assertTrue(finished)
    }

    @Test
    fun spotlightCoachOverlaySkipDismissesImmediately() {
        var dismissed = false
        composeRule.setContent {
            YearOsTheme {
                YearOsSpotlightCoachOverlay(
                    onFinish = {},
                    onDismiss = { dismissed = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("coach_step_skip").performClick()
        composeRule.waitForIdle()
        assertTrue(dismissed)
    }

    @Test
    fun universalQuickAddRespectsJournalLockAndCreatesTasksSafely() {
        var savedTaskTitle = ""
        var openedJournal = false
        composeRule.setContent {
            YearOsTheme {
                UniversalQuickAddSheet(
                    biometricJournalLock = true,
                    journalUnlocked = false,
                    onDismiss = {},
                    onCreateTask = { title, _, onResult ->
                        savedTaskTitle = title
                        onResult(true, null)
                    },
                    onCreateHabit = { _, _, onResult -> onResult(true, null) },
                    onCreateGoal = { _, _, _, onResult -> onResult(true, null) },
                    onCreateJournal = { _, _, onResult -> onResult(true, null) },
                    onOpenJournalScreen = { openedJournal = true },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_add_title_input").performTextInput("Call mentor")
        composeRule.onNodeWithTag("quick_add_save").performClick()
        composeRule.waitForIdle()
        assertEquals("Call mentor", savedTaskTitle)

        // Switch to Journal tab while locked -> prompts unlock navigation instead of bypassing lock
        composeRule.onNodeWithTag("quick_add_tab_${QuickAddKind.JOURNAL.name.lowercase()}").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("quick_add_open_journal").performClick()
        composeRule.waitForIdle()
        assertTrue(openedJournal)
    }
}
