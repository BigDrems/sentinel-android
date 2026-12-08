package com.makersphere.biomapleyte.data.local

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import com.makersphere.biomapleyte.ui.images.decodeSampledPhoto
import com.makersphere.biomapleyte.ui.screens.categoryText
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Data on the phone that isn't what the app wrote, the local stand-in for a malformed
 * server response until sync exists: an unknown category value (from a newer build, a
 * downgrade, or a damaged file) and missing or damaged photo files. None may crash the app.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26, 36])
@GraphicsMode(GraphicsMode.Mode.NATIVE) // real JPEG decoding, so a damaged file really fails
class MalformedDataTest {

    @get:Rule
    val folder = TemporaryFolder()

    @Test
    fun unknownCategoryText_readsAsNoCategory_insteadOfCrashing() {
        assertNull(Converters().textToCategory("fish"))
        assertNull(Converters().textToCategory(""))
        assertEquals(WildlifeCategory.Bird, Converters().textToCategory("bird"))
    }

    @Test
    fun aDraftWithAnUnknownCategory_isStillListed() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), SentinelDatabase::class.java).build()
        try {
            val repository = DraftRepository(database.draftDao(), folder.root)
            val photo = folder.newFile("p.jpg").apply { writeBytes(ByteArray(10)) }
            val uuid = repository.createFromPhoto(photo, Instant.parse("2026-12-08T08:00:00Z"), location = null)
            database.openHelper.writableDatabase.execSQL("UPDATE observation SET wildlife_category = 'fish' WHERE uuid = ?", arrayOf(uuid))

            val draft = repository.drafts.first().single()

            assertNull(draft.observation.wildlifeCategory)
            assertEquals("No category yet", categoryText(draft.observation))
        } finally {
            database.close()
        }
    }

    @Test
    fun aMissingPhotoFile_givesNoThumbnail() =
        assertNull(decodeSampledPhoto(File(folder.root, "gone.jpg"), 64))

    @Test
    fun aDamagedPhotoFile_givesNoThumbnail() {
        val damaged = folder.newFile("damaged.jpg").apply { writeBytes(ByteArray(4_096) { it.toByte() }) }
        assertNull(decodeSampledPhoto(damaged, 64))
    }

    @Test
    fun anEmptyPhotoFile_givesNoThumbnail() =
        assertNull(decodeSampledPhoto(folder.newFile("empty.jpg"), 64))

    @Test
    fun aSidewaysPhoto_isTurnedUpright() {
        // 80 × 40 pixels, with EXIF saying "turn 90°", as phone cameras often save them.
        val file = folder.newFile("sideways.jpg")
        file.outputStream().use { Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it) }
        ExifInterface(file.path).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        val upright = decodeSampledPhoto(file, minSidePx = 40) // 40 = the short side, so no shrinking
        assertNotNull(upright)
        upright!!

        assertEquals(40, upright.width)
        assertEquals(80, upright.height)
    }
}
