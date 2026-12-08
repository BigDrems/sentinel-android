package com.makersphere.biomapleyte

import android.os.Bundle
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import java.io.File
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config

/**
 * Android destroys the screen for real ("Don't keep activities", or the app killed in the
 * background): unlike a rotation, the ViewModels are thrown away and only the saved state
 * comes back. The page and what the user typed must come back with it.
 * Found on the SM-A176B in Milestone 4 (D1): the unsaved form was lost.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36], qualifiers = "w411dp-h891dp")
class ScreenDestroyedTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private var controller: ActivityController<MainActivity>? = null

    @After
    fun close() {
        controller?.pause()?.stop()?.destroy()
    }

    /** Saves the state, destroys the Activity (its ViewModels too), and builds a new one from the state. */
    private fun destroyAndRestore() {
        val old = controller!!
        val saved = Bundle()
        old.pause().saveInstanceState(saved).stop().destroy()
        controller = Robolectric.buildActivity(MainActivity::class.java).setup(saved)
    }

    @Test
    fun editor_keepsUnsavedTyping_whenTheScreenIsDestroyed() {
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.onNodeWithText("Get started", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)
        runBlocking {
            val app = RuntimeEnvironment.getApplication() as SentinelApplication
            val photo = File(app.filesDir, "observations/destroyed.jpg").apply {
                parentFile?.mkdirs()
                writeBytes(ByteArray(2_048))
            }
            app.draftRepository.createFromPhoto(photo, Instant.parse("2026-12-08T08:00:00Z"), location = null)
        }
        compose.waitUntilAtLeastOneExists(hasText("No category yet"), timeoutMillis = 5_000)
        compose.onNodeWithText("No category yet").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Bird"), timeoutMillis = 5_000)
        compose.onNodeWithText("Bird").performScrollTo().performClick()
        compose.onNode(hasSetTextAction() and hasText("Description")).performScrollTo().performTextInput("Two on a branch")

        destroyAndRestore()

        compose.onNodeWithText("Edit draft").assertIsDisplayed()
        compose.waitUntilAtLeastOneExists(hasText("Two on a branch"), timeoutMillis = 5_000)
        compose.onNodeWithText("Bird").assertIsSelected()
    }

    @Test
    fun myObservations_comesBack_whenTheScreenIsDestroyed() {
        controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        compose.onNodeWithText("Get started", ignoreCase = true).performScrollTo().performClick()
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)

        destroyAndRestore()

        compose.onNode(hasText("My Observations") and isHeading()).assertIsDisplayed()
        compose.waitUntilAtLeastOneExists(hasText("No drafts yet"), timeoutMillis = 5_000)
    }
}
