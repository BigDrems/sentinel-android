package com.makersphere.biomapleyte

import android.Manifest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.makersphere.biomapleyte.ui.screens.DRAFT_SAVED_ON_PHONE_TEXT
import com.makersphere.biomapleyte.ui.screens.DRAFT_SAVED_TEXT
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The journey on the real phone with the Activity recreated at each step, as rotation or
 * "Don't keep activities" does (SM-A176B only). The camera must reopen and still work, and
 * the editor must keep unsaved typing without repeating "Draft saved on this phone".
 * Erases this app's Drafts first (approved: test data only).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DraftRecreationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val app = instrumentation.targetContext
    private lateinit var scenario: ActivityScenario<MainActivity>

    @Before
    fun cleanStart() {
        listOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            .forEach { instrumentation.uiAutomation.grantRuntimePermission(app.packageName, it) }
        clearDrafts(app)
        clearStartChoice(app) // start at Welcome, as on a fresh install
        scenario = ActivityScenario.launch(MainActivity::class.java)
    }

    @After
    fun close() = scenario.close()

    private fun waitForShutter() =
        compose.waitUntilAtLeastOneExists(hasContentDescription("Take photo") and isEnabled(), timeoutMillis = 15_000)

    @Test
    fun recreatedAtEachStep_theJourneyStillCompletes() {
        compose.onNodeWithText("Get started", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)
        compose.onNodeWithText("Record a sighting", ignoreCase = true).performScrollTo().performClick()
        waitForShutter()

        // Camera page recreated: the camera reopens and works
        scenario.recreate()
        waitForShutter()
        compose.onNodeWithContentDescription("Take photo").performClick()
        compose.waitUntilAtLeastOneExists(hasText(DRAFT_SAVED_ON_PHONE_TEXT), timeoutMillis = 20_000)

        // Editor with unsaved typing recreated: typing kept, saved message not repeated
        compose.waitUntil(timeoutMillis = 10_000) {
            compose.onAllNodes(hasText(DRAFT_SAVED_ON_PHONE_TEXT)).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText("Bird").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Description")).performScrollTo().performTextInput("Recreation check")
        scenario.recreate()
        compose.waitUntilAtLeastOneExists(hasText("Recreation check"), timeoutMillis = 5_000)
        compose.onNodeWithText(DRAFT_SAVED_ON_PHONE_TEXT).assertDoesNotExist()

        // Save (back to My Observations by itself), recreate My Observations, and the Draft is there
        compose.onNodeWithText("Save", ignoreCase = true).performClick()
        compose.waitUntilAtLeastOneExists(hasText(DRAFT_SAVED_TEXT), timeoutMillis = 15_000)
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        scenario.recreate()
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        compose.onNodeWithText("Bird").assertIsDisplayed()
    }
}
