package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The camera page's problem states, drawn without a camera (Robolectric): camera permission
 * asked vs blocked, the location help for each status, and the save-error card.
 * ignoreCase: buttons draw their text in capitals.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class CaptureStatesTest {

    @get:Rule
    val compose = createComposeRule()

    private val clicks = mutableListOf<String>()
    private fun click(name: String): () -> Unit = { clicks += name }

    // ---- Camera permission ----

    private fun showPermission(access: PermissionAccess) = compose.setContent {
        CameraPermissionNeeded(access, onAllow = click("allow"), onOpenSettings = click("settings"), onClose = click("close"))
    }

    @Test
    fun cameraCanAsk_offersAllowAndSettings() {
        showPermission(PermissionAccess.CanAsk)

        compose.onNodeWithText("Camera access needed", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Allow camera", ignoreCase = true).performClick()
        compose.onNodeWithText("Open Settings", ignoreCase = true).performClick()
        assertEquals(listOf("allow", "settings"), clicks)
    }

    @Test
    fun cameraBlocked_offersOnlySettings_withTheSteps() {
        showPermission(PermissionAccess.Blocked)

        compose.onNodeWithText("Camera is blocked", ignoreCase = true).assertIsDisplayed()
        compose.onNode(hasText("Android won't ask again", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Allow camera", ignoreCase = true).assertDoesNotExist() // it would do nothing
        compose.onNodeWithText("Open Settings", ignoreCase = true).performClick()
        assertEquals(listOf("settings"), clicks)
    }

    @Test
    fun closeButton_isAtLeast48dp() {
        showPermission(PermissionAccess.CanAsk)

        // The clickable box merges its icon's description, so this finds the touch area itself.
        compose.onNodeWithContentDescription("Close camera")
            .assertHeightIsAtLeast(48.dp)
            .assertWidthIsAtLeast(48.dp)
    }

    // ---- Location help ----

    private fun showLocation(status: LocationStatus, access: PermissionAccess = PermissionAccess.CanAsk) = compose.setContent {
        LocationHelp(
            status = status,
            access = access,
            onAllow = click("allow"),
            onOpenAppSettings = click("app-settings"),
            onOpenLocationSettings = click("location-settings"),
            onTryAgain = click("try-again"),
        )
    }

    @Test
    fun locationDenied_offersAllowAndSettings() {
        showLocation(LocationStatus.NoPermission, PermissionAccess.CanAsk)

        compose.onNodeWithText("No location", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Allow", ignoreCase = true).performClick()
        compose.onNodeWithText("Open Settings", ignoreCase = true).performClick()
        assertEquals(listOf("allow", "app-settings"), clicks)
    }

    @Test
    fun locationBlocked_offersOnlySettings() {
        showLocation(LocationStatus.NoPermission, PermissionAccess.Blocked)

        compose.onNodeWithText("Location is blocked", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Allow", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Open Settings", ignoreCase = true).performClick()
        assertEquals(listOf("app-settings"), clicks)
    }

    @Test
    fun locationTurnedOff_offersTurnOnAndTryAgain() {
        showLocation(LocationStatus.TurnedOff)

        compose.onNodeWithText("Location is off", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Turn on", ignoreCase = true).performClick()
        compose.onNodeWithText("Try again", ignoreCase = true).performClick()
        assertEquals(listOf("location-settings", "try-again"), clicks)
    }

    @Test
    fun noFix_offersTryAgain_andSaysPhotosStillWork() {
        showLocation(LocationStatus.NotFound)

        compose.onNodeWithText("No location fix yet", ignoreCase = true).assertIsDisplayed()
        compose.onNode(hasText("You can still take the photo now", substring = true)).assertIsDisplayed()
        compose.onNodeWithText("Try again", ignoreCase = true).performClick()
        assertEquals(listOf("try-again"), clicks)
    }

    @Test
    fun searching_showsNoHelp() {
        showLocation(LocationStatus.Searching)
        compose.onNodeWithText("Try again", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Open Settings", ignoreCase = true).assertDoesNotExist()
    }

    // ---- Save errors ----

    private fun showProblem(error: CaptureError) = compose.setContent {
        CaptureProblemCard(error, onRetry = click("retry"), onDiscardPhoto = click("discard"))
    }

    @Test
    fun draftNotSaved_offersTryAgainAndDiscard() {
        showProblem(CaptureError.DraftNotSaved)

        compose.onNodeWithText("Photo taken, but the draft wasn't saved", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Try again", ignoreCase = true).performClick()
        compose.onNodeWithText("Discard photo", ignoreCase = true).performClick()
        assertEquals(listOf("retry", "discard"), clicks)
    }

    @Test
    fun photoNotSaved_offersTryAgainOnly() {
        showProblem(CaptureError.PhotoNotSaved)

        compose.onNodeWithText("Photo not saved", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Discard photo", ignoreCase = true).assertDoesNotExist()
        compose.onNodeWithText("Try again", ignoreCase = true).performClick()
        assertEquals(listOf("retry"), clicks)
    }
}
