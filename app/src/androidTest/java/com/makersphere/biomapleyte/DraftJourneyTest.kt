package com.makersphere.biomapleyte

import android.Manifest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.makersphere.biomapleyte.ui.screens.DRAFT_SAVED_ON_PHONE_TEXT
import com.makersphere.biomapleyte.ui.screens.DRAFT_SAVED_TEXT
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The whole first journey on the real phone (SM-A176B only, never an emulator):
 * clean start → Welcome → Get started → camera → photo → Draft saved → editor → Save →
 * back in My Observations by itself, which says "Draft saved" and lists the Draft.
 *
 * Uses the real camera and Room database. The phone must be unlocked with the screen on.
 * It ERASES this app's Drafts and photos on the phone first (approved: test data only).
 * Permissions are granted up front, so Android's popups are not part of this test; they are
 * checked by hand (see the milestone record's manual checklist).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class DraftJourneyTest {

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

    @Test
    fun captureAPhoto_andSeeTheSavedDraftInMyObservations() {
        // 1. Welcome → Get started (local-only mode, no account)
        compose.onNodeWithText("Get started", ignoreCase = true).performScrollTo().performClick()

        // 2. My Observations, empty. (The tab below has the same label; the page title is the heading.)
        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
        // Room's first query on a fresh install runs on its own thread, which the Compose test
        // doesn't wait for; until it answers the page is in its Loading state.
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)
        compose.onNodeWithText("No drafts yet").assertIsDisplayed()

        // 3. Camera: wait for the real camera to open, then take a photo
        compose.onNodeWithText("Record a sighting", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Take photo") and isEnabled(), timeoutMillis = 15_000)
        compose.onNodeWithContentDescription("Take photo").performClick()

        // 4. The Draft is saved, and its editor opens in place of the camera
        compose.waitUntilAtLeastOneExists(hasText(DRAFT_SAVED_ON_PHONE_TEXT), timeoutMillis = 20_000)
        compose.onNodeWithText("Edit draft").assertIsDisplayed()

        // 5. Edit: choose a category and save
        compose.onNodeWithText("Bird").performScrollTo().performClick()
        compose.onNodeWithText("Save", ignoreCase = true).performClick()

        // 6. Save goes back to My Observations by itself and says "Draft saved" there;
        //    the outcome is the Draft in the list
        compose.waitUntilAtLeastOneExists(hasText(DRAFT_SAVED_TEXT), timeoutMillis = 15_000)
        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Edit draft").assertDoesNotExist()
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        compose.onNodeWithText("No drafts yet").assertDoesNotExist()
        assertEquals(1, compose.onAllNodes(hasContentDescription("Delete draft", substring = true)).fetchSemanticsNodes().size)

        // And underneath: one Draft row in the database, with its photo file on the phone.
        val repository = (app.applicationContext as SentinelApplication).draftRepository
        val drafts = runBlocking { repository.drafts.first() }
        assertEquals(1, drafts.size)
        val photo = repository.fileOf(drafts.single().media.single())
        assertTrue("photo file exists", photo.isFile && photo.length() > 0)
    }
}
