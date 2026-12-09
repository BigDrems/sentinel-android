package com.makersphere.biomapleyte.data.local

import android.database.sqlite.SQLiteDiskIOException
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * A DraftDao in memory that can be told to fail, for the error states a real database rarely
 * shows on demand (disk errors, a full phone). Keeps rows in the order they were added; the
 * real query sorts newest first (checked against Room in DraftRepositoryTest).
 */
class FakeDraftDao : DraftDao {
    val rows = MutableStateFlow<List<DraftWithMedia>>(emptyList())

    var failReads = false
    var failGets = false
    var failDeletes = false
    var failSaves = false

    private fun diskError() = SQLiteDiskIOException("disk I/O error (test)")

    override suspend fun upsertObservation(observation: DraftObservation) {
        if (failSaves) throw diskError()
        val media = rows.value.find { it.observation.uuid == observation.uuid }?.media.orEmpty()
        rows.value = rows.value.filterNot { it.observation.uuid == observation.uuid } + DraftWithMedia(observation, media)
    }

    override suspend fun upsertMedia(media: List<DraftMedia>) {
        rows.value = rows.value.map { draft ->
            val mine = media.filter { it.observationUuid == draft.observation.uuid }
            if (mine.isEmpty()) draft else draft.copy(media = draft.media.filterNot { m -> mine.any { it.uuid == m.uuid } } + mine)
        }
    }

    override fun observeCount(): Flow<Int> = rows.map { it.size }

    override suspend fun exists(uuid: String): Boolean = rows.value.any { it.observation.uuid == uuid }

    override fun observeDrafts(): Flow<List<DraftWithMedia>> = flow {
        if (failReads) throw diskError()
        rows.collect { emit(it) }
    }

    override suspend fun getDraft(uuid: String): DraftWithMedia? {
        if (failGets) throw diskError()
        return rows.value.find { it.observation.uuid == uuid }
    }

    override suspend fun deleteObservation(uuid: String) {
        if (failDeletes) throw diskError()
        rows.value = rows.value.filterNot { it.observation.uuid == uuid }
    }

    /** Adds a Draft with no category, no location and one 1 kB photo. */
    fun addDraft(uuid: String, observedAt: Instant = Instant.parse("2026-12-08T08:00:00Z")): DraftWithMedia {
        val observation = DraftObservation(uuid = uuid, observedAt = observedAt, createdAt = observedAt, updatedAt = observedAt)
        val media = DraftMedia(
            uuid = "$uuid-photo",
            observationUuid = uuid,
            localPath = "observations/$uuid.jpg",
            fileSize = 1_000,
            createdAt = observedAt,
        )
        val draft = DraftWithMedia(observation, listOf(media))
        rows.value = rows.value + draft
        return draft
    }
}
