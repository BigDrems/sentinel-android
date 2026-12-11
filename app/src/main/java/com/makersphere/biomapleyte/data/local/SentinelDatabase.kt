package com.makersphere.biomapleyte.data.local

import android.util.Log
import androidx.room.migration.Migration
import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The app's local database file. Raise `version` and add a migration whenever a table changes. */
@Database(entities = [DraftObservation::class, DraftMedia::class], version = 2)
@TypeConverters(Converters::class)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun draftDao(): DraftDao

    companion object {
        /** Add sync metadata without changing or discarding any existing offline Drafts. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE observation ADD COLUMN server_status TEXT")
                db.execSQL("ALTER TABLE observation ADD COLUMN sync_error TEXT")
                db.execSQL("ALTER TABLE observation ADD COLUMN sync_attempts INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}

// Always UTC with exactly 3 decimals, so sorting the text also sorts by time.
private val IsoUtc = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).withZone(ZoneOffset.UTC)

/** SQLite only knows text and numbers. These translate our types to text and back. */
class Converters {
    @TypeConverter
    fun instantToText(value: Instant?): String? = value?.let(IsoUtc::format)

    @TypeConverter
    fun textToInstant(value: String?): Instant? = value?.let(Instant::parse)

    @TypeConverter
    fun categoryToText(value: WildlifeCategory?): String? = value?.name?.lowercase(Locale.US)

    @TypeConverter
    fun syncStateToText(value: SyncState?): String? = value?.name

    @TypeConverter
    fun textToSyncState(value: String?): SyncState =
        SyncState.entries.firstOrNull { it.name == value } ?: SyncState.LOCAL_DRAFT

    /**
     * A value this build doesn't know (written by a newer build, kept after a downgrade, or
     * damaged) reads as "no category" instead of throwing: `.first {}` here once crashed every
     * list that contained such a row (audit L-1, acceptance A5-6). The Draft then asks for a
     * category again, which is the safe way to recover.
     */
    @TypeConverter
    fun textToCategory(value: String?): WildlifeCategory? {
        if (value == null) return null
        val category = WildlifeCategory.entries.firstOrNull { it.name.equals(value, ignoreCase = true) }
        if (category == null) Log.w("Converters", "Unknown wildlife_category value; read as no category")
        return category
    }
}
