package com.example

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainActivityStartupTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<MainActivity>()

    @Test(timeout = 60_000)
    fun mainActivityLaunchesAndDisplaysInPreviewWithoutStopping() {
        composeTestRule.waitForIdle()

        assertFalse("Activity should not finish during startup", composeTestRule.activity.isFinishing)
        assertFalse("Activity should not be destroyed during startup", composeTestRule.activity.isDestroyed)

        assertEquals(
            "Error boundary should not appear on normal startup",
            0,
            composeTestRule.onAllNodesWithTag("error_boundary_reload_button").fetchSemanticsNodes().size
        )

        composeTestRule.onNodeWithTag("celestra_main_scaffold").assertIsDisplayed()
        composeTestRule.onNodeWithText("CELESTRA AI").assertIsDisplayed()
        composeTestRule.onNodeWithText("Ask away, Celestra!").assertIsDisplayed()
        composeTestRule.onNodeWithText("Your Quantum AI Assistant").assertIsDisplayed()
        composeTestRule.onNodeWithTag("v6_chat_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("v6_live_wave_button").assertIsDisplayed()
    }
}
