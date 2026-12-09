package com.makersphere.biomapleyte.ui.screens

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.FakeDraftDao
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The editor's Save button (LT8 step 16, fix 2): when the Draft is saved, the editor hands over
 * to its caller (which goes back to My Observations and says "Draft saved") instead of waiting
 * for Back. When saving fails, it stays open with its error and the typing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DraftEditorSaveTest {

    @get:Rule
    val compose = createComposeRule()

    @get:Rule
    val filesDir = TemporaryFolder()

    private val dao = FakeDraftDao()
    private var saved = 0
    private var closed = 0

    private fun showEditor() {
        dao.addDraft("a")
        val viewModel = EditDraftViewModel(DraftRepository(dao, filesDir.root), readLocation = { null })
        compose.setContent {
            DraftEditorScreen(draftUuid = "a", onClose = { closed++ }, onSaved = { saved++ }, viewModel = viewModel)
        }
        compose.waitUntil(timeoutMillis = 5_000) { compose.onAllNodes(hasText("Bird")).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun save_handsOverOnce_withoutTappingBack() {
        showEditor()
        compose.onNodeWithText("Bird").performScrollTo().performClick()

        compose.onNodeWithText("Save", ignoreCase = true).performClick()

        compose.waitUntil(timeoutMillis = 5_000) { saved == 1 }
        compose.waitForIdle()
        assertEquals(1, saved)
        assertEquals(0, closed)
    }

    @Test
    fun aFailedSave_staysInTheEditor_withTheExistingMessage() {
        showEditor()
        compose.onNodeWithText("Bird").performScrollTo().performClick()
        dao.failSaves = true

        compose.onNodeWithText("Save", ignoreCase = true).performClick()

        compose.waitUntil(timeoutMillis = 5_000) {
            compose.onAllNodes(hasText("Couldn't save the draft. Try again.")).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("Edit draft").assertIsDisplayed()
        assertEquals(0, saved)
        assertEquals(0, closed)
    }
}
