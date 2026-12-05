package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftObservation
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.local.MAX_PHOTO_BYTES
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class FieldLogTextTest {

    private val now = Instant.parse("2026-12-04T08:00:00Z")
    private val complete = DraftObservation(
        uuid = "draft",
        wildlifeCategory = WildlifeCategory.Bird,
        observedAt = now,
        latitude = 10.123456,
        longitude = 124.987654,
        locationAccuracyM = 8f,
        createdAt = now,
        updatedAt = now,
    )
    private val goodPhoto = DraftMedia("photo", "draft", "observations/photo.jpg", fileSize = 1_000, createdAt = now)

    private fun status(observation: DraftObservation = complete, media: List<DraftMedia> = listOf(goodPhoto)) =
        statusText(DraftWithMedia(observation, media))

    // ---- Status label: every combination of missing fields ----

    @Test
    fun nothingMissing_isReady() = assertEquals("Ready to submit", status())

    @Test
    fun missingCategory() = assertEquals("Needs: category", status(complete.copy(wildlifeCategory = null)))

    @Test
    fun missingLocation_whenEitherCoordinateIsMissing() {
        assertEquals("Needs: location", status(complete.copy(latitude = null, longitude = null)))
        assertEquals("Needs: location", status(complete.copy(latitude = null)))
        assertEquals("Needs: location", status(complete.copy(longitude = null)))
    }

    @Test
    fun missingPhoto_whenNoneOrTooBig() {
        assertEquals("Needs: photo", status(media = emptyList()))
        assertEquals("Needs: photo", status(media = listOf(goodPhoto.copy(fileSize = MAX_PHOTO_BYTES + 1))))
    }

    @Test
    fun missingCategoryAndLocation() = assertEquals(
        "Needs: category, location",
        status(complete.copy(wildlifeCategory = null, latitude = null, longitude = null)),
    )

    @Test
    fun missingCategoryAndPhoto() =
        assertEquals("Needs: category, photo", status(complete.copy(wildlifeCategory = null), emptyList()))

    @Test
    fun missingLocationAndPhoto() =
        assertEquals("Needs: location, photo", status(complete.copy(latitude = null, longitude = null), emptyList()))

    @Test
    fun missingEverything() = assertEquals(
        "Needs: category, location, photo",
        status(complete.copy(wildlifeCategory = null, latitude = null, longitude = null), emptyList()),
    )

    @Test
    fun aFreshCapture_withoutLocation_needsCategoryAndLocation() {
        // What one capture with no GPS fix looks like in the Field Log today.
        val fresh = complete.copy(wildlifeCategory = null, latitude = null, longitude = null, locationAccuracyM = null)
        assertEquals("Needs: category, location", status(fresh))
    }

    // ---- Location line ----

    @Test
    fun location_showsAccuracyInWholeMeters() {
        assertEquals("±8 m", locationText(complete))
        assertEquals("±13 m", locationText(complete.copy(locationAccuracyM = 12.6f)))
    }

    @Test
    fun location_missing_saysNoLocation() {
        assertEquals("No location", locationText(complete.copy(latitude = null, longitude = null, locationAccuracyM = null)))
        assertEquals("No location", locationText(complete.copy(latitude = null)))
        assertEquals("No location", locationText(complete.copy(longitude = null)))
    }

    @Test
    fun location_withoutAccuracy_saysSaved() =
        assertEquals("Location saved", locationText(complete.copy(locationAccuracyM = null)))

    @Test
    fun location_neverShowsCoordinates() {
        val cases = listOf(complete, complete.copy(locationAccuracyM = null), complete.copy(locationAccuracyM = 124f))
        for (observation in cases) {
            val text = locationText(observation)
            assertFalse(text, text.contains("10.1") || text.contains("124.9") || text.contains("123456") || text.contains("987654"))
        }
    }

    // ---- Profile draft count ----

    @Test
    fun draftCount_text() {
        assertEquals("No drafts yet", draftCountText(0))
        assertEquals("1 draft", draftCountText(1))
        assertEquals("3 drafts", draftCountText(3))
    }

    // ---- Category line ----

    @Test
    fun category_showsNameOrPlaceholder() {
        assertEquals("Bird", categoryText(complete))
        assertEquals("No category yet", categoryText(complete.copy(wildlifeCategory = null)))
    }
}
