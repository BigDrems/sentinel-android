package com.makersphere.biomapleyte.ui.screens

import androidx.lifecycle.SavedStateHandle
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.FakeDraftDao
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    private fun newViewModel(savedState: SavedStateHandle) =
        EditDraftViewModel(DraftRepository(dao, filesDir.root), readLocation = { null }, savedState = savedState, scope = scope)

    /** What Android hands the next ViewModel after destroying the screen: a copy of the saved values. */
    private fun SavedStateHandle.afterDestroy() = SavedStateHandle(keys().associateWith { get<Any?>(it) })

    private fun EditDraftViewModel.editing() = uiState.value as EditorUiState.Editing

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

    // Android destroyed the screen ("Don't keep activities", or the app killed in the
    // background): a new ViewModel, the same opening. Found on the SM-A176B in Milestone 4 (D1).

    @Test
    fun screenDestroyed_theUnsavedFormComesBack_andTheMessageIsNotRepeated() {
        dao.addDraft("a")
        val saved = SavedStateHandle()
        val before = newViewModel(saved)
        before.open("a", sessionId = "s1", justSaved = true)
        before.onMessageShown()
        before.setCategory(WildlifeCategory.Bird)
        before.setDescription("Two on a branch")
        before.startCoordinateEntry()
        before.setLatitudeText("11.2")

        val after = newViewModel(saved.afterDestroy())
        after.open("a", sessionId = "s1", justSaved = true) // the route still says justSaved

        val state = after.editing()
        assertEquals(WildlifeCategory.Bird, state.form.category)
        assertEquals("Two on a branch", state.form.description)
        assertEquals("11.2", state.form.coordinateEntry?.latitude)
        assertTrue("still unsaved, so leaving asks first", state.hasChanges)
        assertNull(state.message)
    }

    @Test
    fun screenDestroyed_beforeTheMessageWasShown_itIsStillSaid() {
        dao.addDraft("a")
        dao.failGets = true
        val saved = SavedStateHandle()
        newViewModel(saved).open("a", sessionId = "s1", justSaved = true) // LoadFailed: not said yet

        dao.failGets = false
        val after = newViewModel(saved.afterDestroy())
        after.open("a", sessionId = "s1", justSaved = true)

        assertEquals(EditorMessage.SavedOnPhone, after.editing().message)
    }

    @Test
    fun screenDestroyed_afterSaving_showsTheSavedDraft_withNothingUnsaved() {
        dao.addDraft("a")
        val saved = SavedStateHandle()
        val before = newViewModel(saved)
        before.open("a", sessionId = "s1")
        before.setDescription("Saved text")
        before.save()

        val after = newViewModel(saved.afterDestroy())
        after.open("a", sessionId = "s1")

        assertEquals("Saved text", after.editing().form.description)
        assertFalse(after.editing().hasChanges)
    }

    @Test
    fun aNewOpening_startsFromTheDraft_notFromAnOldUnsavedForm() {
        dao.addDraft("a")
        val saved = SavedStateHandle()
        val before = newViewModel(saved)
        before.open("a", sessionId = "s1")
        before.setDescription("Abandoned")

        val after = newViewModel(saved.afterDestroy())
        after.open("a", sessionId = "s2") // opened again from the list: a new session

        assertEquals("", after.editing().form.description)
        assertFalse(after.editing().hasChanges)
    }

    // Save closes the editor (LT8 step 16, fix 2): only when it worked and nothing is left unsaved.

    @Test
    fun save_withNothingLeftUnsaved_closesTheEditor() {
        dao.addDraft("a")
        viewModel.open("a", sessionId = "s1")
        viewModel.setCategory(WildlifeCategory.Bird)

        viewModel.save()

        assertEquals(EditorMessage.SavedClose, editing.message)
        assertFalse(editing.hasChanges)
        assertEquals(WildlifeCategory.Bird, dao.rows.value.single().observation.wildlifeCategory)
    }

    @Test
    fun aFailedSave_keepsTheEditorOpen_withItsMessage_andTheTyping() {
        dao.addDraft("a")
        viewModel.open("a", sessionId = "s1")
        viewModel.setDescription("Two on a branch")
        dao.failSaves = true

        viewModel.save()

        assertEquals(EditorMessage.SaveFailed, editing.message)
        assertEquals("Two on a branch", editing.form.description)
        assertTrue(editing.hasChanges)
        assertTrue(editing.canSave) // Save can be tapped again
    }
}
