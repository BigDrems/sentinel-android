package com.makersphere.biomapleyte

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Where the app starts and what Android's back gesture/button does (LT8 step 16, fix 1),
 * through the real MainActivity:
 * - "Get started" is remembered, so later launches open My Observations; a fresh install shows Welcome.
 * - Back on Profile returns to My Observations; on My Observations the app doesn't handle it,
 *   so Android leaves the app.
 * - Back still closes the camera, the Draft editor and the sign-in screen.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36], qualifiers = "w411dp-h891dp")
class StartAndBackTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun close() {
        scenario?.close()
    }

    private fun launch() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    private fun systemBack() {
        scenario!!.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    /** True when the app handles back itself; false means Android's own back (leave the app) runs. */
    private fun appHandlesBack(): Boolean {
        var handled = false
        scenario!!.onActivity { handled = it.onBackPressedDispatcher.hasEnabledCallbacks() }
        return handled
    }

    private fun assertOnMyObservations() {
        compose.waitUntilAtLeastOneExists(hasText("My Observations") and isHeading(), timeoutMillis = 5_000)
        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
    }

    private fun getStarted() {
        compose.onNodeWithText("Get started", ignoreCase = true).performScrollTo().performClick()
        assertOnMyObservations()
    }

    @Test
    fun aFreshInstall_showsWelcome() {
        launch()
        compose.onNodeWithText("Get started", ignoreCase = true).assertExists()
        assertFalse("back on Welcome leaves the app", appHandlesBack())
    }

    @Test
    fun afterGetStarted_theNextLaunchOpensMyObservations() {
        launch()
        getStarted()
        scenario!!.close() // the app closed (or killed): no saved pages to come back to

        launch()

        assertOnMyObservations()
        compose.onNodeWithText("Get started", ignoreCase = true).assertDoesNotExist()
    }

    @Test
    fun backOnProfile_returnsToMyObservations_andBackThereLeavesTheApp() {
        launch()
        getStarted()
        compose.onNodeWithText("Profile").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Not signed in"), timeoutMillis = 5_000)
        assertTrue(appHandlesBack())

        systemBack()

        assertOnMyObservations()
        assertFalse("back on My Observations leaves the app", appHandlesBack())
    }

    @Test
    fun back_stillClosesTheCamera_andTheEditor() {
        launch()
        getStarted()
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000) // Room's first answer
        compose.onNodeWithText("Record a sighting", ignoreCase = true).performScrollTo().performClick()
        compose.onNodeWithText("Camera access needed").assertExists()
        systemBack()
        assertOnMyObservations()

        runBlocking {
            val app = RuntimeEnvironment.getApplication() as SentinelApplication
            val photo = File(app.filesDir, "observations/back.jpg").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(2_048))
            }
            app.draftRepository.createFromPhoto(photo, Instant.parse("2026-12-08T08:00:00Z"), location = null)
        }
        compose.waitUntilAtLeastOneExists(hasText("No category yet"), timeoutMillis = 5_000)
        compose.onNodeWithText("No category yet").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Edit draft"), timeoutMillis = 5_000)
        systemBack()
        assertOnMyObservations()
    }

    @Test
    fun back_stillClosesSignIn() {
        launch()
        compose.onNodeWithText("Sign in with Google").performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Sign in"), timeoutMillis = 5_000)
        systemBack()
        compose.onNodeWithText("Get started", ignoreCase = true).assertExists()
    }

    @Test
    fun afterGetStarted_profileOffersSignIn_andBackReturnsToProfile() {
        launch()
        getStarted()
        compose.onNodeWithText("Profile").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Not signed in"), timeoutMillis = 5_000)

        compose.onNodeWithText("Sign in with Google", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("Sign in") and isHeading(), timeoutMillis = 5_000)
        systemBack()

        compose.waitUntilAtLeastOneExists(hasText("Not signed in"), timeoutMillis = 5_000)
    }
}
