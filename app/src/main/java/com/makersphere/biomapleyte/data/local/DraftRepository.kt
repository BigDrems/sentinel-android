package com.makersphere.biomapleyte.data.local

import android.util.Log
import com.makersphere.biomapleyte.location.LocationFix
import java.io.File
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

private const val TAG = "DraftRepository"

/**
 * The one place the app goes to save, read and delete Drafts. It keeps the database rows
 * and the photo files in step, so the screens don't have to know about either.
 *
 * @param filesDir the app's private folder; photos are in filesDir/observations/
 */
class DraftRepository(private val dao: DraftDao, private val filesDir: File) {

    /** All Drafts, newest first. Sends a new list whenever something changes. */
    val drafts: Flow<List<DraftWithMedia>> = dao.observeDrafts()

    /** How many Drafts there are, updated by itself. Counts in the database, without loading them. */
    val draftCount: Flow<Int> = dao.observeCount()

    suspend fun getDraft(uuid: String): DraftWithMedia? = dao.getDraft(uuid)

    suspend fun syncCandidates(): List<DraftWithMedia> = dao.syncCandidates()

    suspend fun setSyncState(
        uuid: String,
        state: SyncState,
        error: String? = null,
        incrementAttempt: Boolean = false,
    ) {
        dao.setSyncState(uuid, state, error, incrementAttempt)
    }

    suspend fun resumeBlockedSyncs() = dao.resumeBlockedSyncs()

    /** Called only after the API confirms submission or an idempotent replay. */
    suspend fun markSynced(uuid: String, serverStatus: String) {
        val media = dao.completeSync(uuid, serverStatus)
        withContext(Dispatchers.IO) {
            media.forEach { item ->
                val file = fileOf(item)
                if (file.exists() && !file.delete()) Log.w(TAG, "Could not delete the synced photo for media ${item.uuid}")
            }
        }
    }

    /** The photo file on this phone. The database stores only its path inside filesDir. */
    fun fileOf(media: DraftMedia): File = File(filesDir, media.localPath)

    /** Makes a new Draft from one photo, and returns the Draft's uuid. */
    suspend fun createFromPhoto(photo: File, observedAt: Instant, location: LocationFix?): String {
        val now = Instant.now()
        val observation = DraftObservation(
            uuid = UUID.randomUUID().toString(),
            observedAt = observedAt,
            latitude = location?.latitude,
            longitude = location?.longitude,
            locationAccuracyM = location?.accuracyMeters,
            createdAt = now,
            updatedAt = now,
        )
        val media = DraftMedia(
            uuid = UUID.randomUUID().toString(),
            observationUuid = observation.uuid,
            localPath = photo.relativeTo(filesDir).invariantSeparatorsPath,
            fileSize = withContext(Dispatchers.IO) { photo.length() },
            createdAt = now,
        )
        dao.upsertDraft(observation, listOf(media))
        return observation.uuid
    }

    /** Adds the Draft, or updates it if its uuid is already saved. Photos not listed are kept. */
    suspend fun save(observation: DraftObservation, media: List<DraftMedia> = emptyList()) {
        dao.upsertDraft(observation.copy(updatedAt = Instant.now()), media)
    }

    /**
     * Saves edits to a Draft that is already saved (an upsert on the same uuid), and stamps
     * updatedAt. Returns the saved Draft, or null if it was deleted in the meantime.
     */
    suspend fun update(observation: DraftObservation): DraftObservation? {
        val resumableState = when (observation.syncState) {
            SyncState.AUTH_REQUIRED, SyncState.CONSENT_REQUIRED, SyncState.FAILED -> SyncState.LOCAL_DRAFT
            else -> observation.syncState
        }
        val stamped = observation.copy(
            updatedAt = Instant.now(),
            syncState = resumableState,
            syncError = null,
        )
        return if (dao.upsertIfExists(stamped)) stamped else null
    }

    /** Deletes the Draft and its photo files. */
    suspend fun delete(uuid: String) {
        val draft = dao.getDraft(uuid) ?: return
        check(draft.observation.syncState != SyncState.SYNCING) { "A draft cannot be deleted while it is syncing." }
        // Rows first: if the app dies in between, a spare file is better than a Draft with no photo.
        dao.deleteObservation(uuid)
        withContext(Dispatchers.IO) {
            draft.media.forEach { media ->
                val file = fileOf(media)
                if (file.exists() && !file.delete()) Log.w(TAG, "Could not delete the photo of media ${media.uuid}")
            }
        }
    }
}
