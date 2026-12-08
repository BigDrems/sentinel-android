package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Draws the Profile on the computer (Robolectric): real local data only, nothing invented. */
@RunWith(RobolectricTestRunner::class)
// A tall phone-sized screen, so the whole page fits without scrolling.
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class ProfileContentTest {

    @get:Rule
    val compose = createComposeRule()

    private fun show(draftCount: Int?, onFieldLog: () -> Unit = {}, onPrivacyNotice: () -> Unit = {}) =
        compose.setContent { ProfileContent(draftCount, onFieldLog, onPrivacyNotice) }

    @Test
    fun showsTheRealDraftCount() {
        show(draftCount = 3)

        compose.onNodeWithText("3 drafts").assertIsDisplayed()
    }

    @Test
    fun showsNoCountBeforeTheDatabaseAnswers() {
        show(draftCount = null)

        compose.onNodeWithText("My Observations").assertIsDisplayed()
        compose.onNode(hasText("draft", substring = true)).assertDoesNotExist()
    }

    @Test
    fun saysNobodyIsSignedIn() {
        show(draftCount = 0)

        compose.onNodeWithText(PROFILE_NOT_SIGNED_IN).assertIsDisplayed()
        compose.onNodeWithText("Your name").assertDoesNotExist()
        // No session exists, so there is nothing to log out of.
        compose.onNode(hasContentDescription("Log out")).assertDoesNotExist()
    }

    @Test
    fun hasNoGamification() {
        show(draftCount = 5)

        listOf("Level", "Badges", "Eagle Eye", "Weekly league", "IDs helped", "Sightings", "Species", "points")
            .forEach { compose.onNode(hasText(it, substring = true, ignoreCase = true)).assertDoesNotExist() }
    }

    @Test
    fun rowsOpenTheirPages() {
        var fieldLog = 0
        var privacy = 0
        show(draftCount = 1, onFieldLog = { fieldLog++ }, onPrivacyNotice = { privacy++ })

        compose.onNodeWithText("My Observations").performClick()
        compose.onNodeWithText("Privacy notice").performClick()

        assertEquals(1, fieldLog)
        assertEquals(1, privacy)
    }
}
