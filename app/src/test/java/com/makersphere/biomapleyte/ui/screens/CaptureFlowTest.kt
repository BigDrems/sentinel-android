package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.config.FeatureFlags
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

        assertEquals(Route.DraftEditor("new-uuid"), nav.current)
        assertEquals(listOf(Route.FieldLog, Route.DraftEditor("new-uuid")), nav.stack.toList())
        nav.back()
        assertEquals("back returns to where the camera was opened from", Route.FieldLog, nav.current)
    }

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
