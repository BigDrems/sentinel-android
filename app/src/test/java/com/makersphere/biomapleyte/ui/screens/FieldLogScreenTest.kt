package com.makersphere.biomapleyte.ui.screens

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.local.FakeDraftDao
import com.makersphere.biomapleyte.ui.components.LOADING_INDICATOR_DELAY_MS
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Draws each My Observations state on the computer (Robolectric), with no database.
 * ignoreCase: buttons and status tags draw their text in capitals.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class FieldLogScreenTest {

    @get:Rule
    val compose = createComposeRule()

    private fun draft(uuid: String): DraftWithMedia = FakeDraftDao().addDraft(uuid)

    private var retries = 0
    private val deleted = mutableListOf<String>()
    private var messagesShown = 0

    private fun show(state: FieldLogUiState, message: FieldLogMessage? = null, onCapture: () -> Unit = {}) =
        compose.setContent {
            FieldLogContent(
                state = state,
                message = message,
                onCapture = onCapture,
                onOpenDraft = {},
                onDelete = { deleted += it },
                onRetry = { retries++ },
                onMessageShown = { messagesShown++ },
                cachedThumbnail = { null },
                loadThumbnail = { null },
            )
        }

    @Test
    fun loading_showsASpinnerOnlyAfterAMoment() {
        compose.mainClock.autoAdvance = false
        show(FieldLogUiState.Loading)
        compose.mainClock.advanceTimeBy(LOADING_INDICATOR_DELAY_MS / 2)
        compose.onNodeWithContentDescription("Loading your drafts").assertDoesNotExist()
        compose.onNodeWithText("No drafts yet", ignoreCase = true).assertDoesNotExist() // never flashes "empty"

        compose.mainClock.advanceTimeBy(LOADING_INDICATOR_DELAY_MS)
        compose.onNodeWithContentDescription("Loading your drafts").assertIsDisplayed()
    }

    @Test
    fun empty_explainsAndOffersTheCamera() {
        var captures = 0
        show(FieldLogUiState.Loaded(emptyList()), onCapture = { captures++ })

        compose.onNodeWithText("No drafts yet", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Record a sighting", ignoreCase = true).performClick()
        assertEquals(1, captures)
    }

    @Test
    fun loaded_showsTheDraftAndWhatItStillNeeds() {
        show(FieldLogUiState.Loaded(listOf(draft("a"))))

        compose.onNodeWithText("No category yet", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("No location", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Needs: category, location", ignoreCase = true).assertIsDisplayed()
        compose.onNode(hasContentDescription("Delete draft", substring = true)).assertIsDisplayed()
    }

    @Test
    fun failed_saysSo_andTryAgainRetries() {
        show(FieldLogUiState.Failed)

        compose.onNodeWithText("Couldn't load your drafts", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Try again", ignoreCase = true).performClick()
        assertEquals(1, retries)
    }

    @Test
    fun aFailedDelete_showsTheMessage_andRetryDeletesTheSameDraft() {
        show(FieldLogUiState.Loaded(listOf(draft("a"))), message = FieldLogMessage.DeleteFailed("a"))

        compose.onNodeWithText(DELETE_FAILED_TEXT, ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Retry", ignoreCase = true).performClick()
        compose.waitForIdle()

        assertEquals(listOf("a"), deleted)
        assertEquals(1, messagesShown)
    }

    @Test
    fun deleteAsksFirst_thenDeletes() {
        show(FieldLogUiState.Loaded(listOf(draft("a"))))

        compose.onNode(hasContentDescription("Delete draft", substring = true)).performClick()
        compose.onNodeWithText("Delete this draft?", ignoreCase = true).assertIsDisplayed()
        compose.onNodeWithText("Delete", ignoreCase = true).performClick()

        assertEquals(listOf("a"), deleted)
    }
}
