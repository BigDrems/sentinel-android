package com.makersphere.biomapleyte.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** The database commands for Drafts. Room writes the code behind these. Only DraftRepository uses it. */
@Dao
interface DraftDao {

    @Upsert
    suspend fun upsertObservation(observation: DraftObservation)

    @Upsert
    suspend fun upsertMedia(media: List<DraftMedia>)

    /** Both saves succeed, or neither does. */
    @Transaction
    suspend fun upsertDraft(observation: DraftObservation, media: List<DraftMedia>) {
        upsertObservation(observation)
        upsertMedia(media)
    }

    /** How many Drafts there are. Sends a new number whenever the table changes. */
    @Query("SELECT COUNT(*) FROM observation WHERE sync_state != 'SYNCED'")
    fun observeCount(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM observation WHERE uuid = :uuid)")
    suspend fun exists(uuid: String): Boolean

    /**
     * Upserts, but only if the Draft is still there. Without this check, saving a Draft
     * that was just deleted would bring back its row without its photo.
     */
    @Transaction
    suspend fun upsertIfExists(observation: DraftObservation): Boolean {
        val saved = getDraft(observation.uuid)?.observation ?: return false
        if (saved.syncState == SyncState.SYNCING || saved.syncState == SyncState.SYNCED) return false
        upsertObservation(observation)
        return true
    }

    @Transaction
    @Query("SELECT * FROM observation WHERE sync_state != 'SYNCED' ORDER BY observed_at DESC")
    fun observeDrafts(): Flow<List<DraftWithMedia>>

    @Transaction
    @Query("SELECT * FROM observation WHERE uuid = :uuid")
    suspend fun getDraft(uuid: String): DraftWithMedia?

    @Transaction
    @Query("SELECT * FROM observation WHERE sync_state IN ('LOCAL_DRAFT', 'PENDING', 'SYNCING') ORDER BY created_at")
    suspend fun syncCandidates(): List<DraftWithMedia>

    @Query(
        "UPDATE observation SET sync_state = :state, sync_error = :error, " +
            "sync_attempts = CASE WHEN :incrementAttempt THEN sync_attempts + 1 ELSE sync_attempts END " +
            "WHERE uuid = :uuid",
    )
    suspend fun setSyncState(uuid: String, state: SyncState, error: String?, incrementAttempt: Boolean = false): Int

    @Query("UPDATE observation SET sync_state = 'PENDING', sync_error = NULL WHERE sync_state IN ('AUTH_REQUIRED', 'CONSENT_REQUIRED', 'SYNCING')")
    suspend fun resumeBlockedSyncs()

    @Query("UPDATE observation SET sync_state = 'SYNCED', server_status = :serverStatus, sync_error = NULL WHERE uuid = :uuid")
    suspend fun setSyncedState(uuid: String, serverStatus: String): Int

    @Query("DELETE FROM observation_media WHERE observation_uuid = :uuid")
    suspend fun deleteMediaForObservation(uuid: String)

    @Transaction
    suspend fun completeSync(uuid: String, serverStatus: String): List<DraftMedia> {
        val media = getDraft(uuid)?.media.orEmpty()
        if (setSyncedState(uuid, serverStatus) == 0) return emptyList()
        deleteMediaForObservation(uuid)
        return media
    }

    /** Media rows go too, because of the foreign key cascade. */
    @Query("DELETE FROM observation WHERE uuid = :uuid")
    suspend fun deleteObservation(uuid: String)
}
