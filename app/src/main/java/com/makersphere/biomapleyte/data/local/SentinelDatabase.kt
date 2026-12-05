package com.makersphere.biomapleyte.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The app's local database file. Raise `version` and add a migration whenever a table changes. */
@Database(entities = [DraftObservation::class, DraftMedia::class], version = 1)
@TypeConverters(Converters::class)
abstract class SentinelDatabase : RoomDatabase() {
    abstract fun draftDao(): DraftDao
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
    fun textToCategory(value: String?): WildlifeCategory? =
        value?.let { text -> WildlifeCategory.entries.first { it.name.equals(text, ignoreCase = true) } }
}
