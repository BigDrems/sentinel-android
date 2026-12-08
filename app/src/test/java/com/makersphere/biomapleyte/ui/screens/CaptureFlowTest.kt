package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.config.FeatureFlags
import com.makersphere.biomapleyte.location.LocationFix
import com.makersphere.biomapleyte.navigation.Navigator
import com.makersphere.biomapleyte.navigation.Route
import com.makersphere.biomapleyte.navigation.isEnabled
import java.io.File
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Test

/** The capture success path: Draft saved -> camera state carries its uuid -> editor opens for it. */
class CaptureFlowTest {

    private val photo = CapturedPhoto(File("observations/a.jpg"), Instant.parse("2026-12-04T08:00:00Z"), location = null)

    @Test
    fun savedDraft_whileCameraOpen_carriesTheNewUuid() {
        val state = CaptureUiState(isSaving = true).afterDraftSaved("new-uuid", photo, thumbnail = null, stillOpen = true)
        assertEquals("new-uuid", state.savedDraftUuid)
        assertFalse(state.isSaving)
        assertEquals(photo, state.capturedPhoto)
    }

    @Test
    fun savedDraft_afterTheUserLeftTheCamera_doesNotChangePages() {
        val state = CaptureUiState(isSaving = true).afterDraftSaved("new-uuid", photo, thumbnail = null, stillOpen = false)
        assertNull(state.savedDraftUuid) // the Draft is still saved; the app just doesn't jump
        assertFalse(state.isSaving)
    }

    @Test
    fun captureSuccess_opensTheEditorForTheNewDraft_inPlaceOfTheCamera() {
        val nav = Navigator(Route.FieldLog)
        nav.go(Route.Capture)
        val state = CaptureUiState().afterDraftSaved("new-uuid", photo, thumbnail = null, stillOpen = true)

        nav.openNewDraft(state.savedDraftUuid!!) // what MainActivity's onPhotoTaken does

        val editor = Route.DraftEditor("new-uuid", justSaved = true)
        assertEquals(editor, nav.current)
        assertEquals(listOf(Route.FieldLog, editor), nav.stack.toList())
        nav.back()
        assertEquals("back returns to where the camera was opened from", Route.FieldLog, nav.current)
    }

    // ---- Failures while saving (rule R3) ----

    @Test
    fun cameraCouldNotWriteThePhoto_retryTakesANewPhoto() {
        val state = CaptureUiState(cameraReady = true, isSaving = true).afterPhotoNotSaved()
        assertEquals(CaptureError.PhotoNotSaved, state.error)
        assertNull("the half-written file is deleted, nothing is kept", state.unsavedPhoto)
        assertEquals(RetryAction.TakeNewPhoto, state.retryAction())
        assertTrue(state.canTakePhoto)
    }

    @Test
    fun databaseCouldNotSaveTheDraft_keepsThePhoto_andRetrySavesItAgain() {
        val state = CaptureUiState(cameraReady = true, isSaving = true).afterDraftNotSaved(photo)
        assertEquals(CaptureError.DraftNotSaved, state.error)
        assertEquals(photo, state.unsavedPhoto)
        assertEquals(RetryAction.SaveSamePhotoAgain, state.retryAction())
        assertFalse("no new photo while one is waiting to be saved", state.canTakePhoto)
    }

    @Test
    fun discardingTheUnsavedPhoto_clearsTheError_andFreesTheShutter() {
        val state = CaptureUiState(cameraReady = true).afterDraftNotSaved(photo).afterPhotoDiscarded()
        assertNull(state.unsavedPhoto)
        assertNull(state.error)
        assertTrue(state.canTakePhoto)
    }

    @Test
    fun retryThatSucceeds_clearsTheErrorAndTheUnsavedPhoto() {
        val state = CaptureUiState(cameraReady = true).afterDraftNotSaved(photo)
            .afterDraftSaved("new-uuid", photo, thumbnail = null, stillOpen = true)
        assertNull(state.error)
        assertNull(state.unsavedPhoto)
        assertEquals("new-uuid", state.savedDraftUuid)
    }

    @Test
    fun retryActions_forEveryError() {
        assertEquals(RetryAction.ReopenCamera, CaptureUiState(error = CaptureError.CameraUnavailable).retryAction())
        assertEquals(RetryAction.Nothing, CaptureUiState().retryAction())
        // Should never happen, but without the photo the only way forward is a new one.
        assertEquals(RetryAction.TakeNewPhoto, CaptureUiState(error = CaptureError.DraftNotSaved).retryAction())
    }

    @Test
    fun shutter_isOffWhileSavingOrBeforeTheCameraIsReady() {
        assertFalse(CaptureUiState(cameraReady = false).canTakePhoto)
        assertFalse(CaptureUiState(cameraReady = true, isSaving = true).canTakePhoto)
        assertFalse(CaptureUiState(cameraReady = true, savedDraftUuid = "x").canTakePhoto)
        assertTrue(CaptureUiState(cameraReady = true).canTakePhoto)
    }

    // ---- Location after one reading (rule R2) ----

    private val fix = LocationFix(latitude = 10.5, longitude = 124.5, accuracyMeters = 8f, timestampMillis = 0)

    @Test
    fun aFix_isFound() = assertEquals(LocationStatus.Found(fix), locationStatusAfterRead(fix, locationOn = true))

    @Test
    fun aFix_winsEvenIfLocationWasSwitchedOffJustAfter() =
        assertEquals(LocationStatus.Found(fix), locationStatusAfterRead(fix, locationOn = false))

    @Test
    fun noFix_withLocationOff_isTurnedOff() =
        assertEquals(LocationStatus.TurnedOff, locationStatusAfterRead(null, locationOn = false))

    @Test
    fun noFix_withLocationOn_isNotFound() =
        assertEquals(LocationStatus.NotFound, locationStatusAfterRead(null, locationOn = true))

    @Test
    fun analysisPrototype_isUnreachable() {
        assumeFalse(FeatureFlags.EXPLORE_ENABLED)
        assertFalse(Route.Analysis().isEnabled)
        val nav = Navigator(Route.Capture)
        nav.go(Route.Analysis(lowConfidence = false))
        assertEquals(Route.Capture, nav.current)
    }

    @Test
    fun privacyNotice_isReachable() {
        assertTrue(Route.PrivacyNotice.isEnabled)
        val nav = Navigator(Route.Profile)
        nav.go(Route.PrivacyNotice)
        assertEquals(Route.PrivacyNotice, nav.current)
    }
}
