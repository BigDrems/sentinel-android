package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.FakeDraftDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Opening a Draft in the editor: a database error is LoadFailed (with a working "Try again"),
 * not "this draft is gone"; and "Draft saved on this phone" is said once after a capture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EditDraftViewModelTest {

    @get:Rule
    val filesDir = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val dao = FakeDraftDao()
    // Lazy: the temporary folder exists only once the test starts.
    private val viewModel by lazy { EditDraftViewModel(DraftRepository(dao, filesDir.root), readLocation = { null }, scope = scope) }

    @After
    fun tearDown() = scope.cancel()

    private val editing get() = viewModel.uiState.value as EditorUiState.Editing

    @Test
    fun aReadError_isLoadFailed_notGone() {
        dao.addDraft("a")
        dao.failGets = true

        viewModel.open("a", sessionId = "s1")

        assertEquals(EditorUiState.LoadFailed, viewModel.uiState.value)
    }

    @Test
    fun tryAgain_afterLoadFailed_opensTheDraft() {
        dao.addDraft("a")
        dao.failGets = true
        viewModel.open("a", sessionId = "s1")

        dao.failGets = false
        viewModel.retryLoad()

        assertEquals("a", editing.saved.uuid)
    }

    @Test
    fun aMissingDraft_isNotFound() {
        viewModel.open("missing", sessionId = "s1")
        assertEquals(EditorUiState.NotFound, viewModel.uiState.value)
    }

    @Test
    fun justSaved_saysDraftSavedOnThisPhone() {
        dao.addDraft("a")
        viewModel.open("a", sessionId = "s1", justSaved = true)
        assertEquals(EditorMessage.SavedOnPhone, editing.message)
    }

    @Test
    fun justSaved_isSaidOnce_notAgainAfterRotation() {
        dao.addDraft("a")
        viewModel.open("a", sessionId = "s1", justSaved = true)
        viewModel.onMessageShown()

        viewModel.open("a", sessionId = "s1", justSaved = true) // rotation: same session

        assertNull(editing.message)
    }

    @Test
    fun openedFromTheList_saysNothing() {
        dao.addDraft("a")
        viewModel.open("a", sessionId = "s1")
        assertNull(editing.message)
    }

    @Test
    fun justSaved_survivesALoadFailure_andIsSaidAfterTryAgain() {
        dao.addDraft("a")
        dao.failGets = true
        viewModel.open("a", sessionId = "s1", justSaved = true)
        assertTrue(viewModel.uiState.value is EditorUiState.LoadFailed)

        dao.failGets = false
        viewModel.retryLoad()

        assertEquals(EditorMessage.SavedOnPhone, editing.message)
    }
}
