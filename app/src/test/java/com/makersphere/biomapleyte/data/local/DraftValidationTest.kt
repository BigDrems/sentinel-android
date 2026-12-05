package com.makersphere.biomapleyte.data.local

import java.time.Instant
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftValidationTest {

    private val now = Instant.parse("2026-12-04T08:00:00Z")
    private val complete = DraftObservation(
        uuid = "draft",
        wildlifeCategory = WildlifeCategory.Bird,
        observedAt = now,
        latitude = 10.0,
        longitude = 124.0,
        createdAt = now,
        updatedAt = now,
    )

    private fun photo(bytes: Long) = DraftMedia(
        uuid = "photo-$bytes",
        observationUuid = "draft",
        localPath = "observations/photo-$bytes.jpg",
        fileSize = bytes,
        createdAt = now,
    )

    private fun check(observation: DraftObservation = complete, vararg photoBytes: Long = longArrayOf(1_000)) =
        canSubmit(DraftWithMedia(observation, photoBytes.map(::photo)))

    @Test
    fun completeDraft_canSubmit() = assertTrue(check())

    @Test
    fun missingCategory_cannotSubmit() = assertFalse(check(complete.copy(wildlifeCategory = null)))

    @Test
    fun missingLatitudeOrLongitude_cannotSubmit() {
        assertFalse(check(complete.copy(latitude = null)))
        assertFalse(check(complete.copy(longitude = null)))
    }

    @Test
    fun zeroCoordinates_countAsALocation() = assertTrue(check(complete.copy(latitude = 0.0, longitude = 0.0)))

    @Test
    fun noPhoto_cannotSubmit() = assertFalse(check(complete, *longArrayOf()))

    @Test
    fun photoSizeLimit_is10MB() {
        assertTrue(check(complete, MAX_PHOTO_BYTES))
        assertFalse(check(complete, MAX_PHOTO_BYTES + 1))
        assertFalse("an empty file is not a photo", check(complete, 0))
    }

    @Test
    fun oneGoodPhoto_isEnough() = assertTrue(check(complete, MAX_PHOTO_BYTES + 1, 1_000))
}
