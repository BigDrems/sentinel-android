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
    @Query("SELECT COUNT(*) FROM observation")
    fun observeCount(): Flow<Int>

    @Query("SELECT EXISTS(SELECT 1 FROM observation WHERE uuid = :uuid)")
    suspend fun exists(uuid: String): Boolean

    /**
     * Upserts, but only if the Draft is still there. Without this check, saving a Draft
     * that was just deleted would bring back its row without its photo.
     */
    @Transaction
    suspend fun upsertIfExists(observation: DraftObservation): Boolean {
        if (!exists(observation.uuid)) return false
        upsertObservation(observation)
        return true
    }

    @Transaction
    @Query("SELECT * FROM observation ORDER BY observed_at DESC")
    fun observeDrafts(): Flow<List<DraftWithMedia>>

    @Transaction
    @Query("SELECT * FROM observation WHERE uuid = :uuid")
    suspend fun getDraft(uuid: String): DraftWithMedia?

    /** Media rows go too, because of the foreign key cascade. */
    @Query("DELETE FROM observation WHERE uuid = :uuid")
    suspend fun deleteObservation(uuid: String)
}
