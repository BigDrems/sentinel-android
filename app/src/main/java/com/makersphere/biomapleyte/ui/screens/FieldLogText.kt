package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.local.DraftObservation
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.local.MissingField
import com.makersphere.biomapleyte.data.local.SyncState
import com.makersphere.biomapleyte.data.local.canSubmit
import com.makersphere.biomapleyte.data.local.missingForSubmit
import kotlin.math.roundToInt

// The words the Field Log shows for a Draft. Plain functions with no Android code,
// so unit tests can check them on the computer.

/** "Bird", or "No category yet". */
fun categoryText(observation: DraftObservation): String =
    observation.wildlifeCategory?.name ?: "No category yet"

/**
 * How exact the saved location is ("±8 m"), or "No location".
 * Never shows the coordinates: they could point to a sensitive species.
 */
fun locationText(observation: DraftObservation): String =
    locationText(observation.latitude, observation.longitude, observation.locationAccuracyM)

/** Same as above, for a location that isn't saved yet (the Draft editor). */
fun locationText(latitude: Double?, longitude: Double?, accuracyM: Float?): String {
    if (latitude == null || longitude == null) return "No location"
    val accuracy = accuracyM ?: return "Location saved"
    return "±${accuracy.roundToInt()} m"
}

/** For the Profile's "My Observations" row: "No drafts yet", "1 draft", "3 drafts". */
fun draftCountText(count: Int): String = when (count) {
    0 -> "No drafts yet"
    1 -> "1 draft"
    else -> "$count drafts"
}

/** "Ready to submit", or what is missing: "Needs: category, location". */
fun statusText(draft: DraftWithMedia): String {
    when (draft.observation.syncState) {
        SyncState.PENDING -> return "Waiting to sync"
        SyncState.SYNCING -> return "Syncing…"
        SyncState.SYNCED -> return "Synced"
        SyncState.AUTH_REQUIRED -> return "Sign in to sync"
        SyncState.CONSENT_REQUIRED -> return "Consent required"
        SyncState.FAILED -> return "Sync failed. Edit to retry"
        SyncState.LOCAL_DRAFT -> Unit
    }
    if (canSubmit(draft)) return "Ready to submit"
    return missingForSubmit(draft).joinToString(prefix = "Needs: ") { field ->
        when (field) {
            MissingField.Category -> "category"
            MissingField.Location -> "location"
            MissingField.Photo -> "photo"
        }
    }
}
