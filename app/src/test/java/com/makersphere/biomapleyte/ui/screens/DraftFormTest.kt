package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftObservation
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DraftFormTest {

    private val now = Instant.parse("2026-12-04T08:00:00Z")
    private val saved = DraftObservation(
        uuid = "draft",
        observedAt = now,
        latitude = 11.2445,
        longitude = 125.0036,
        locationAccuracyM = 6f,
        createdAt = now,
        updatedAt = now,
    )
    private val photo = DraftMedia("photo", "draft", "observations/photo.jpg", fileSize = 1_000, createdAt = now)
    private val form = DraftForm.from(saved)

    private fun status(f: DraftForm) = formStatusText(f, saved, listOf(photo))

    // ---- Category is required for "Ready" ----

    @Test
    fun withoutCategory_needsCategory() = assertEquals("Needs: category", status(form))

    @Test
    fun withCategory_isReady() = assertEquals("Ready to submit", status(form.copy(category = WildlifeCategory.Reptile)))

    @Test
    fun missingCategory_doesNotBlockSaving() = assertTrue(validate(form).isValid) // a Draft may stay unfinished

    // ---- Name length limits (120) ----

    @Test
    fun names_upTo120Characters_areFine() {
        val errors = validate(form.copy(commonName = "a".repeat(120), scientificName = "b".repeat(120)))
        assertTrue(errors.isValid)
    }

    @Test
    fun names_over120Characters_areErrors() {
        val errors = validate(form.copy(commonName = "a".repeat(121), scientificName = "b".repeat(121)))
        assertEquals("Common name is too long: 121 of 120 characters.", errors.commonName)
        assertEquals("Scientific name is too long: 121 of 120 characters.", errors.scientificName)
        assertFalse(errors.isValid)
    }

    @Test
    fun spacesAtTheEnds_areTrimmed_andDontCount() {
        assertTrue(validate(form.copy(commonName = "   " + "a".repeat(120) + "   ")).isValid)
        val result = form.copy(commonName = "  Philippine eagle  ", scientificName = "   ").applyTo(saved)
        assertEquals("Philippine eagle", result.claimedCommonName)
        assertNull("blank becomes empty (null)", result.claimedScientificName)
    }

    @Test
    fun anEmoji_countsAsOneCharacter() = assertEquals(3, charCount("🦅🦅🦅"))

    // ---- Note length limits (2000) ----

    @Test
    fun notes_upTo2000Characters_areFine() {
        val text = "n".repeat(2000)
        assertTrue(validate(form.copy(description = text, habitatNotes = text, behaviorNotes = text)).isValid)
    }

    @Test
    fun eachNote_over2000Characters_isAnError() {
        val text = "n".repeat(2001)
        assertEquals("Description is too long: 2001 of 2000 characters.", validate(form.copy(description = text)).description)
        assertEquals("Habitat notes is too long: 2001 of 2000 characters.", validate(form.copy(habitatNotes = text)).habitatNotes)
        assertEquals("Behavior notes is too long: 2001 of 2000 characters.", validate(form.copy(behaviorNotes = text)).behaviorNotes)
    }

    @Test
    fun notes_areTrimmedOnSave() {
        val result = form.copy(description = "\n  Perched on a dead tree.  \n", habitatNotes = "  ").applyTo(saved)
        assertEquals("Perched on a dead tree.", result.description)
        assertNull(result.habitatNotes)
    }

    // ---- Latitude and longitude ----

    @Test
    fun latitude_range() {
        assertEquals(CoordinateResult.Valid(-90.0), parseLatitude("-90"))
        assertEquals(CoordinateResult.Valid(90.0), parseLatitude("90"))
        assertEquals(CoordinateResult.Valid(11.2445), parseLatitude(" 11.2445 "))
        assertEquals(CoordinateResult.Invalid("Latitude must be between -90 and 90."), parseLatitude("90.0001"))
        assertEquals(CoordinateResult.Invalid("Latitude must be between -90 and 90."), parseLatitude("-91"))
    }

    @Test
    fun longitude_range() {
        assertEquals(CoordinateResult.Valid(-180.0), parseLongitude("-180"))
        assertEquals(CoordinateResult.Valid(180.0), parseLongitude("180"))
        assertEquals(CoordinateResult.Invalid("Longitude must be between -180 and 180."), parseLongitude("180.5"))
        assertEquals(CoordinateResult.Invalid("Longitude must be between -180 and 180."), parseLongitude("-200"))
    }

    @Test
    fun coordinates_mustBePlainNumbers() {
        for (text in listOf("abc", "11.2N", "NaN", "Infinity", "1e2", "--1", "1.2.3", "-", ".")) {
            assertEquals(text, CoordinateResult.Invalid("Latitude must be a number, like 11.24."), parseLatitude(text))
        }
        assertEquals(CoordinateResult.Invalid("Longitude must be a number, like 125.00."), parseLongitude("east"))
    }

    @Test
    fun coordinates_emptyBox_asksForAValue() {
        assertEquals(CoordinateResult.Invalid("Enter the latitude."), parseLatitude(""))
        assertEquals(CoordinateResult.Invalid("Enter the longitude."), parseLongitude("   "))
    }

    @Test
    fun coordinates_acceptADecimalComma() = assertEquals(CoordinateResult.Valid(11.5), parseLatitude("11,5"))

    @Test
    fun typedCoordinates_replaceTheLocation_andAccuracyBecomesNull() {
        val typed = form.copy(coordinateEntry = CoordinateEntry(latitude = "10.5", longitude = "124.75"))
        assertTrue(validate(typed).isValid)
        val result = typed.applyTo(saved)
        assertEquals(10.5, result.latitude)
        assertEquals(124.75, result.longitude)
        assertNull(result.locationAccuracyM)
    }

    @Test
    fun invalidTypedCoordinates_blockSaving_andShowMessages() {
        val typed = form.copy(coordinateEntry = CoordinateEntry(latitude = "95", longitude = "abc"))
        val errors = validate(typed)
        assertEquals("Latitude must be between -90 and 90.", errors.latitude)
        assertEquals("Longitude must be a number, like 125.00.", errors.longitude)
        assertFalse(errors.isValid)
        assertEquals("Needs: location", status(typed.copy(category = WildlifeCategory.Bird)))
    }

    @Test
    fun closedCoordinateBoxes_areNotChecked() =
        assertNull(validate(form).latitude)

    // ---- Remove location ----

    @Test
    fun removeLocation_clearsAllThreeValues() {
        val removed = form.copy(category = WildlifeCategory.Bird, location = null).applyTo(saved)
        assertNull(removed.latitude)
        assertNull(removed.longitude)
        assertNull(removed.locationAccuracyM)
        assertEquals("Needs: location", status(form.copy(category = WildlifeCategory.Bird, location = null)))
    }

    // ---- Everything else ----

    @Test
    fun applyTo_keepsIdentityAndCaptureTime() {
        val result = form.copy(category = WildlifeCategory.Insect).applyTo(saved)
        assertEquals(saved.uuid, result.uuid)
        assertEquals(saved.observedAt, result.observedAt)
        assertEquals(saved.createdAt, result.createdAt)
        assertEquals(saved.syncState, result.syncState)
    }

    @Test
    fun sensitive_neverChangesTheStoredCoordinates() {
        val result = form.copy(isSensitive = true).applyTo(saved)
        assertTrue(result.isSensitive)
        assertEquals(saved.latitude, result.latitude)
        assertEquals(saved.longitude, result.longitude)
    }

    @Test
    fun loadingThenApplying_changesNothing() = assertEquals(saved, form.applyTo(saved))

    @Test
    fun printingTheForm_hidesNotesAndCoordinates() {
        val text = form.copy(habitatNotes = "secret cave", coordinateEntry = CoordinateEntry("10.5", "124.75")).toString()
        assertFalse(text, text.contains("secret") || text.contains("11.24") || text.contains("10.5") || text.contains("124.75"))
    }
}
