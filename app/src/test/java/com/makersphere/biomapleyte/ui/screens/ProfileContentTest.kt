package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

    // ---- Account (A1) ----

    private fun showAccount(
        account: ProfileAccount,
        onSignIn: () -> Unit = {},
        onReviewConsent: () -> Unit = {},
        onSignOut: () -> Unit = {},
    ) = compose.setContent {
        ProfileContent(1, {}, {}, account = account, onSignIn = onSignIn, onReviewConsent = onReviewConsent, onSignOut = onSignOut)
    }

    @Test
    fun signedOut_withSignInSetUp_offersSignIn() {
        var taps = 0
        showAccount(ProfileAccount.NotSignedIn(signInAvailable = true), onSignIn = { taps++ })

        compose.onNodeWithText(PROFILE_SIGN_IN_DETAIL).assertIsDisplayed()
        compose.onNodeWithText(GOOGLE_SIGN_IN_LABEL, ignoreCase = true).performClick()
        assertEquals(1, taps)
        compose.onNodeWithText(PROFILE_SIGN_OUT).assertDoesNotExist()
    }

    @Test
    fun signedOut_afterTheSessionEnded_saysSignInAgain() {
        showAccount(ProfileAccount.NotSignedIn(signInAvailable = true, sessionEnded = true))
        compose.onNodeWithText(PROFILE_SESSION_ENDED_DETAIL).assertIsDisplayed()
    }

    @Test
    fun signedIn_showsTheServerName_andConsentNeeded() {
        var reviews = 0
        showAccount(ProfileAccount.SignedIn("Maria Clara", ConsentStatus.Needed), onReviewConsent = { reviews++ })

        compose.onNodeWithText("Maria Clara").assertIsDisplayed()
        compose.onNodeWithText(PROFILE_SIGNED_IN_DETAIL).assertIsDisplayed()
        compose.onNodeWithText(PROFILE_CONSENT_NEEDED).performClick()
        assertEquals(1, reviews)
        compose.onNodeWithText(GOOGLE_SIGN_IN_LABEL, ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun signOut_asksFirst_thenSignsOut() {
        var signOuts = 0
        showAccount(ProfileAccount.SignedIn("Maria", ConsentStatus.Current), onSignOut = { signOuts++ })

        compose.onNodeWithText(PROFILE_CONSENT_CURRENT).assertIsDisplayed()
        compose.onNodeWithText(PROFILE_SIGN_OUT).performClick()
        compose.onNodeWithText(PROFILE_SIGN_OUT_CONFIRM_TEXT).assertIsDisplayed()
        assertEquals("nothing happens before the confirm", 0, signOuts)
        compose.onNodeWithText("Cancel").performClick()
        assertEquals(0, signOuts)

        compose.onNodeWithText(PROFILE_SIGN_OUT).performClick()
        compose.onAllNodesWithText(PROFILE_SIGN_OUT)[1].performClick() // the dialog's button
        assertEquals(1, signOuts)
    }
}
