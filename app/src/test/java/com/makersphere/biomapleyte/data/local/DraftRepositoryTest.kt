package com.makersphere.biomapleyte.data.local

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import com.makersphere.biomapleyte.location.LocationFix
import com.makersphere.biomapleyte.ui.screens.DraftForm
import com.makersphere.biomapleyte.ui.screens.applyTo
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Uses a real Room database in memory. Robolectric lets it run on the computer, without a phone. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DraftRepositoryTest {

    @get:Rule
    val filesDir = TemporaryFolder()

    private lateinit var database: SentinelDatabase
    private lateinit var repository: DraftRepository

    private val observedAt = Instant.parse("2026-12-04T08:00:00Z")
    private val fix = LocationFix(latitude = 10.5, longitude = 124.5, accuracyMeters = 8f, timestampMillis = 0)

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), SentinelDatabase::class.java).build()
        repository = DraftRepository(database.draftDao(), filesDir.root)
    }

    @After
    fun tearDown() = database.close()

    private fun newPhoto(name: String): File =
        File(filesDir.root, "observations/$name.jpg").apply {
            parentFile?.mkdirs()
            writeBytes(ByteArray(1_234))
        }

    @Test
    fun createFromPhoto_savesDraftWithLocationAndPhoto() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, fix)

        val draft = repository.drafts.first().single()
        assertEquals(uuid, draft.observation.uuid)
        assertEquals(observedAt, draft.observation.observedAt)
        assertEquals(10.5, draft.observation.latitude)
        assertEquals(124.5, draft.observation.longitude)
        assertEquals(8f, draft.observation.locationAccuracyM)
        assertNull(draft.observation.wildlifeCategory)
        assertFalse(draft.observation.isSensitive)
        assertEquals(SyncState.LOCAL_DRAFT, draft.observation.syncState)

        val media = draft.media.single()
        assertEquals("observations/a.jpg", media.localPath)
        assertEquals("image/jpeg", media.fileType)
        assertEquals(1_234L, media.fileSize)
    }

    @Test
    fun createFromPhoto_worksWithoutLocation() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, location = null)

        val saved = repository.getDraft(uuid)!!.observation
        assertNull(saved.latitude)
        assertNull(saved.longitude)
        assertNull(saved.locationAccuracyM)
    }

    @Test
    fun savingSameUuidTwice_updatesAndKeepsPhotos() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        val original = repository.getDraft(uuid)!!

        val edited = original.observation.copy(wildlifeCategory = WildlifeCategory.Mammal, habitatNotes = "Forest edge")
        repository.save(edited, original.media)
        repository.save(edited)

        val draft = repository.drafts.first().single() // fails if there are two
        assertEquals(WildlifeCategory.Mammal, draft.observation.wildlifeCategory)
        assertEquals("Forest edge", draft.observation.habitatNotes)
        assertEquals(original.observation.createdAt, draft.observation.createdAt)
        assertEquals(original.media, draft.media)
    }

    @Test
    fun editorSavingTheSameDraftTwice_keepsOneRow() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        val original = repository.getDraft(uuid)!!

        // What the Draft editor does: change the form, apply it to the saved Draft, save.
        val first = DraftForm.from(original.observation).copy(category = WildlifeCategory.Bird, description = "Perched")
        val savedOnce = repository.update(first.applyTo(original.observation))!!
        val second = DraftForm.from(savedOnce).copy(behaviorNotes = "Calling")
        val savedTwice = repository.update(second.applyTo(savedOnce))!!

        val draft = repository.drafts.first().single() // fails if there are two
        assertEquals(WildlifeCategory.Bird, draft.observation.wildlifeCategory)
        assertEquals("Perched", draft.observation.description)
        assertEquals("Calling", draft.observation.behaviorNotes)
        assertEquals(original.media, draft.media) // the photo is kept
        assertEquals(original.observation.createdAt, draft.observation.createdAt)
        assertFalse(savedTwice.updatedAt.isBefore(original.observation.updatedAt))
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM observation").use {
            it.moveToFirst()
            assertEquals(1, it.getInt(0))
        }
    }

    @Test
    fun editorSavingADeletedDraft_doesNotBringItBack() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        val open = repository.getDraft(uuid)!!.observation
        repository.delete(uuid)

        assertNull(repository.update(open.copy(wildlifeCategory = WildlifeCategory.Bird)))
        assertTrue(repository.drafts.first().isEmpty())
    }

    @Test
    fun category_isStoredWithTheServersSpelling() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        repository.save(repository.getDraft(uuid)!!.observation.copy(wildlifeCategory = WildlifeCategory.Amphibian))

        database.openHelper.readableDatabase.query("SELECT wildlife_category, observed_at FROM observation").use {
            it.moveToFirst()
            assertEquals("amphibian", it.getString(0))
            assertEquals("2026-12-04T08:00:00.000Z", it.getString(1))
        }
    }

    @Test
    fun delete_removesRowsAndFilesOfThatDraftOnly() = runBlocking {
        val photoA = newPhoto("a")
        val photoB = newPhoto("b")
        val uuidA = repository.createFromPhoto(photoA, observedAt, fix)
        val uuidB = repository.createFromPhoto(photoB, observedAt, fix)

        repository.delete(uuidA)

        assertEquals(uuidB, repository.drafts.first().single().observation.uuid)
        assertFalse(photoA.exists())
        assertTrue(photoB.exists())
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM observation_media").use {
            it.moveToFirst()
            assertEquals("the cascade should remove A's media row", 1, it.getInt(0))
        }
    }

    @Test
    fun mediaWithoutADraft_isRejected() {
        val orphan = DraftMedia("m", observationUuid = "missing", localPath = "x.jpg", fileSize = 1, createdAt = observedAt)
        assertThrows(SQLiteConstraintException::class.java) {
            runBlocking { database.draftDao().upsertMedia(listOf(orphan)) }
        }
    }

    @Test
    fun drafts_areNewestFirst() = runBlocking {
        val older = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        val newer = repository.createFromPhoto(newPhoto("b"), observedAt.plusMillis(5), fix)

        assertEquals(listOf(newer, older), repository.drafts.first().map { it.observation.uuid })
    }

    @Test
    fun printingADraft_hidesCoordinatesAndNotes() = runBlocking {
        val uuid = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        val draft = repository.getDraft(uuid)!!
        val text = draft.copy(observation = draft.observation.copy(habitatNotes = "secret cave")).toString()

        assertFalse(text.contains("10.5") || text.contains("124.5") || text.contains("secret cave"))
    }

    @Test
    fun draftCount_followsCapturesAndDeletes() = runBlocking {
        assertEquals(0, repository.draftCount.first())
        val a = repository.createFromPhoto(newPhoto("a"), observedAt, fix)
        repository.createFromPhoto(newPhoto("b"), observedAt, fix)
        assertEquals(2, repository.draftCount.first())
        repository.delete(a)
        assertEquals(1, repository.draftCount.first())
    }
}
