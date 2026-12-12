package com.makersphere.biomapleyte.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import java.time.Instant

// Table and column names match the server (sentinel-specs/development/migration/v1.0.0.sql),
// so syncing later can map them by name. Server-only columns are left out on purpose.

/** Same values as the server's wildlife_category, which are lowercase ("bird"). */
enum class WildlifeCategory { Bird, Mammal, Reptile, Amphibian, Insect, Other }

/** Durable progress for a local Draft and the reason automatic sync may be paused. */
enum class SyncState { LOCAL_DRAFT, PENDING, SYNCING, SYNCED, AUTH_REQUIRED, CONSENT_REQUIRED, FAILED }

/** One sighting that so far exists only on this phone. */
@Entity(tableName = "observation")
data class DraftObservation(
    @PrimaryKey val uuid: String, // made on this phone, and kept when it syncs
    @ColumnInfo(name = "wildlife_category") val wildlifeCategory: WildlifeCategory? = null,
    @ColumnInfo(name = "claimed_common_name") val claimedCommonName: String? = null,
    @ColumnInfo(name = "claimed_scientific_name") val claimedScientificName: String? = null,
    @ColumnInfo(name = "observed_at") val observedAt: Instant,
    val description: String? = null,
    @ColumnInfo(name = "habitat_notes") val habitatNotes: String? = null,
    @ColumnInfo(name = "behavior_notes") val behaviorNotes: String? = null,
    val latitude: Double? = null, // latitude + longitude become the server's exact_location
    val longitude: Double? = null,
    @ColumnInfo(name = "location_accuracy_m") val locationAccuracyM: Float? = null,
    @ColumnInfo(name = "is_sensitive") val isSensitive: Boolean = false,
    @ColumnInfo(name = "sync_state") val syncState: SyncState = SyncState.LOCAL_DRAFT,
    @ColumnInfo(name = "server_status") val serverStatus: String? = null,
    @ColumnInfo(name = "sync_error") val syncError: String? = null,
    @ColumnInfo(name = "sync_attempts") val syncAttempts: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: Instant,
    @ColumnInfo(name = "updated_at") val updatedAt: Instant,
) {
    // Keeps coordinates and notes out of logs, even by accident.
    override fun toString() = "DraftObservation(uuid=$uuid, other fields hidden)"
}

/** One photo that belongs to a DraftObservation. Only its path is stored here, not the image. */
@Entity(
    tableName = "observation_media",
    foreignKeys = [
        ForeignKey(
            entity = DraftObservation::class,
            parentColumns = ["uuid"],
            childColumns = ["observation_uuid"],
            onDelete = ForeignKey.CASCADE, // deleting the Draft also deletes its media rows
        ),
    ],
    indices = [Index("observation_uuid")],
)
data class DraftMedia(
    @PrimaryKey val uuid: String,
    @ColumnInfo(name = "observation_uuid") val observationUuid: String,
    // Relative to filesDir ("observations/<uuid>.jpg"), because filesDir can change between phones.
    @ColumnInfo(name = "local_path") val localPath: String,
    @ColumnInfo(name = "file_type") val fileType: String = "image/jpeg",
    @ColumnInfo(name = "file_size") val fileSize: Long, // bytes
    @ColumnInfo(name = "created_at") val createdAt: Instant,
)

/** A Draft together with its photos. Not a table: Room fills it from the two above. */
data class DraftWithMedia(
    @Embedded val observation: DraftObservation,
    @Relation(parentColumn = "uuid", entityColumn = "observation_uuid") val media: List<DraftMedia>,
)
