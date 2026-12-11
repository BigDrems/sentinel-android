package com.makersphere.biomapleyte.data.local

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SentinelDatabaseMigrationTest {

    @Test
    fun versionOneDraftsAndPhotosSurviveSyncMetadataMigration() {
        val context = RuntimeEnvironment.getApplication()
        val name = "draft-migration-test.db"
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()

        SQLiteDatabase.openOrCreateDatabase(file, null).use { legacy ->
            legacy.execSQL(
                "CREATE TABLE observation (" +
                    "uuid TEXT NOT NULL, wildlife_category TEXT, claimed_common_name TEXT, " +
                    "claimed_scientific_name TEXT, observed_at TEXT NOT NULL, description TEXT, " +
                    "habitat_notes TEXT, behavior_notes TEXT, latitude REAL, longitude REAL, " +
                    "location_accuracy_m REAL, is_sensitive INTEGER NOT NULL, sync_state TEXT NOT NULL, " +
                    "created_at TEXT NOT NULL, updated_at TEXT NOT NULL, PRIMARY KEY(uuid))",
            )
            legacy.execSQL(
                "CREATE TABLE observation_media (" +
                    "uuid TEXT NOT NULL, observation_uuid TEXT NOT NULL, local_path TEXT NOT NULL, " +
                    "file_type TEXT NOT NULL, file_size INTEGER NOT NULL, created_at TEXT NOT NULL, " +
                    "PRIMARY KEY(uuid), FOREIGN KEY(observation_uuid) REFERENCES observation(uuid) " +
                    "ON UPDATE NO ACTION ON DELETE CASCADE)",
            )
            legacy.execSQL(
                "CREATE INDEX index_observation_media_observation_uuid ON observation_media(observation_uuid)",
            )
            legacy.execSQL(
                "INSERT INTO observation VALUES (" +
                    "'draft-1', 'bird', 'Kingfisher', NULL, '2026-12-04T08:00:00.000Z', 'Near river', " +
                    "NULL, NULL, 10.5, 124.5, 8.0, 0, 'LOCAL_DRAFT', " +
                    "'2026-12-04T08:00:00.000Z', '2026-12-04T08:00:00.000Z')",
            )
            legacy.execSQL(
                "INSERT INTO observation_media VALUES (" +
                    "'media-1', 'draft-1', 'observations/a.jpg', 'image/jpeg', 1234, " +
                    "'2026-12-04T08:00:00.000Z')",
            )
            legacy.execSQL("CREATE TABLE room_master_table (id INTEGER PRIMARY KEY, identity_hash TEXT)")
            legacy.execSQL(
                "INSERT INTO room_master_table (id, identity_hash) VALUES (42, '1eba0042d639e4268ab75f480c37de9e')",
            )
            legacy.version = 1
        }

        val database = Room.databaseBuilder(context, SentinelDatabase::class.java, name)
            .addMigrations(SentinelDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()
        try {
            val saved = runBlocking { database.draftDao().getDraft("draft-1")!! }
            assertEquals(WildlifeCategory.Bird, saved.observation.wildlifeCategory)
            assertEquals("Kingfisher", saved.observation.claimedCommonName)
            assertEquals(10.5, saved.observation.latitude!!, 0.0)
            assertEquals(SyncState.LOCAL_DRAFT, saved.observation.syncState)
            assertNull(saved.observation.serverStatus)
            assertNull(saved.observation.syncError)
            assertEquals(0, saved.observation.syncAttempts)
            assertEquals("observations/a.jpg", saved.media.single().localPath)
            assertEquals(Instant.parse("2026-12-04T08:00:00Z"), saved.observation.observedAt)
        } finally {
            database.close()
            context.deleteDatabase(name)
        }
    }
}
