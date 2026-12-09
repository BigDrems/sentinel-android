package com.makersphere.biomapleyte

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.makersphere.biomapleyte.ui.screens.DRAFT_SAVED_TEXT
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * The Milestone 3 journey on the computer, on the oldest and newest Android the app supports
 * (SDK 26 and 36) and on several screen profiles, because the only test phone is one
 * SM-A176B on Android 16 and no emulator is used.
 *
 * Robolectric can't run the camera, so the Draft that the camera would save is written
 * through the same repository call (`createFromPhoto`). Everything else is the real app:
 * MainActivity, navigation, Room on a file, the ViewModels and the screens.
 *
 * Each step checks that its main action is on screen (after scrolling, if the page scrolls)
 * and at least 48 dp tall, the minimum touch size.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36])
class JourneyCompatTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var scenario: ActivityScenario<MainActivity>? = null

    @After
    fun close() {
        scenario?.close()
    }

    @Test
    fun phone() = journey(qualifiers = "w411dp-h891dp")

    /** A small, old phone: 320 × 568 dp. */
    @Test
    fun smallPhone() = journey(qualifiers = "w320dp-h568dp")

    /** A large screen (tablet or unfolded foldable): 840 × 1200 dp. */
    @Test
    fun largeScreen() = journey(qualifiers = "w840dp-h1200dp")

    /**
     * The SM-A176B turned sideways: 832 × 384 dp, less the status and navigation bars, which
     * Robolectric doesn't draw. (A 411 dp tall profile passed here while the phone failed.)
     */
    @Test
    fun landscape() = journey(qualifiers = "w832dp-h340dp-land")

    /** The small phone turned sideways, less the bars: the least height the journey must fit. */
    @Test
    fun smallLandscape() = journey(qualifiers = "w568dp-h280dp-land")

    /** Text at 200 %, the largest Android offers. */
    @Test
    fun fontScale200() = journey(qualifiers = "w411dp-h891dp", fontScale = 2f)

    private fun journey(qualifiers: String, fontScale: Float = 1f) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(fontScale)
        scenario = ActivityScenario.launch(MainActivity::class.java)

        // 1. Welcome: both ways in are reachable (sign-in is shown, disabled for now); Get started
        compose.button("I already have an account")
        compose.button("Get started").performClick()

        // 2. My Observations, empty
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)
        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
        compose.button("Record a sighting").performClick()

        // 3. Camera page: Robolectric grants no camera, so the permission page shows
        compose.onNodeWithText("Camera access needed").scrollIfInScrollingPage().assertIsDisplayed()
        compose.button("Allow camera")
        compose.onNodeWithContentDescription("Close camera").assertIsDisplayed().assertTouchSize()
            .performClick()

        // 4. The Draft the camera would have saved
        runBlocking {
            val app = RuntimeEnvironment.getApplication() as SentinelApplication
            val photo = File(app.filesDir, "observations/journey.jpg").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(2_048))
            }
            app.draftRepository.createFromPhoto(photo, Instant.parse("2026-12-08T08:00:00Z"), location = null)
        }

        // 5. It is listed; open it
        compose.waitUntilAtLeastOneExists(hasText("No category yet"), timeoutMillis = 5_000)
        compose.onNodeWithText("No category yet").scrollIfInScrollingPage().assertIsDisplayed().performClick()

        // 6. Editor: choose a category and save. Save goes back to My Observations by itself.
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        compose.onNodeWithContentDescription("Back").assertIsDisplayed().assertTouchSize()
        compose.onNodeWithText("Bird").scrollIfInScrollingPage().performClick()
        compose.button("Save").performClick()

        // 7. Outcome: My Observations says "Draft saved" and lists the Draft with its category
        compose.waitUntilAtLeastOneExists(hasText(DRAFT_SAVED_TEXT), timeoutMillis = 5_000)
        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
        compose.onNodeWithText("Edit draft").assertDoesNotExist()
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        compose.onNodeWithText("Bird").scrollIfInScrollingPage().assertIsDisplayed()
    }

    /** A button found by its label (drawn in capitals), on screen and big enough to tap. */
    private fun ComposeTestRule.button(label: String): SemanticsNodeInteraction =
        onNodeWithText(label, ignoreCase = true).scrollIfInScrollingPage().assertIsDisplayed().assertTouchSize()

    /** Scrolls the node into view when its page scrolls; buttons in fixed bars need no scrolling. */
    private fun SemanticsNodeInteraction.scrollIfInScrollingPage(): SemanticsNodeInteraction {
        var parent = fetchSemanticsNode().parent
        while (parent != null) {
            if (parent.config.contains(SemanticsActions.ScrollBy)) return performScrollTo()
            parent = parent.parent
        }
        return this
    }

    private fun SemanticsNodeInteraction.assertTouchSize(): SemanticsNodeInteraction =
        assertHeightIsAtLeast(48.dp).assertWidthIsAtLeast(48.dp)
}
