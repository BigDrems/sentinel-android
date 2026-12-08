package com.makersphere.biomapleyte

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.makersphere.biomapleyte.ui.screens.DRAFT_SAVED_ON_PHONE_TEXT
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
 * The journey survives the Activity being recreated (rotation, dark mode, language, or
 * "Don't keep activities"): the same page comes back with what the user had done.
 * Process death is different (ViewModels are lost too); it is checked on the phone (D2).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36], qualifiers = "w411dp-h891dp")
class RecreationTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var scenario: ActivityScenario<MainActivity>

    @After
    fun close() = scenario.close()

    private fun start() {
        scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.onNodeWithText("Get started", ignoreCase = true).performClick()
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)
    }

    private fun addDraft(): String = runBlocking {
        val app = RuntimeEnvironment.getApplication() as SentinelApplication
        val photo = File(app.filesDir, "observations/recreate.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(2_048))
        }
        app.draftRepository.createFromPhoto(photo, Instant.parse("2026-12-08T08:00:00Z"), location = null)
    }

    @Test
    fun myObservations_comesBackWithItsDrafts() {
        start()
        addDraft()
        compose.waitUntilAtLeastOneExists(hasText("No category yet"), timeoutMillis = 5_000)

        scenario.recreate()

        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
        compose.waitUntilAtLeastOneExists(hasText("No category yet"), timeoutMillis = 5_000)
    }

    @Test
    fun cameraPermissionPage_comesBack() {
        start()
        compose.onNodeWithText("Record a sighting", ignoreCase = true).performClick()
        compose.onNodeWithText("Camera access needed").assertIsDisplayed()

        scenario.recreate()

        // Before the fix the app asked again after recreation, Android answered "no" at once,
        // and this page wrongly said "Camera is blocked".
        compose.onNodeWithText("Camera access needed").assertIsDisplayed()
        compose.onNodeWithText("Camera is blocked").assertDoesNotExist()
    }

    @Test
    fun editor_keepsUnsavedTyping_andDoesNotRepeatTheSavedMessage() {
        start()
        addDraft()
        compose.waitUntilAtLeastOneExists(hasText("No category yet"), timeoutMillis = 5_000)
        compose.onNodeWithText("No category yet").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        compose.onNodeWithText("Bird").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Description")).performScrollTo().performTextInput("Two on a branch")

        scenario.recreate()

        compose.waitUntilAtLeastOneExists(hasText("Two on a branch"), timeoutMillis = 5_000)
        compose.onNodeWithText("Status").assertIsDisplayed()
        compose.onNodeWithText(DRAFT_SAVED_ON_PHONE_TEXT).assertDoesNotExist()
        // Unsaved: going back asks first, so the typing is not lost silently.
        compose.onNodeWithText("Save", ignoreCase = true).assertIsDisplayed()
    }
}
