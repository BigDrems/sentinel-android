package com.makersphere.biomapleyte.ui.screens

import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftObservation
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.data.local.WildlifeCategory

// The Draft editor's form: what the user typed, how it is checked, and how it becomes
// a DraftObservation again. Plain Kotlin with no Android code, so unit tests can run it.

const val MAX_NAME_CHARS = 120
const val MAX_NOTE_CHARS = 2000

/** A place to save. accuracyM is null when the phone didn't report it or it was typed in. */
data class FormLocation(val latitude: Double, val longitude: Double, val accuracyM: Float?) {
    override fun toString() = "FormLocation(hidden)" // never print coordinates, even in a log
}

/** The two coordinate boxes, as typed. Kept as text so "11." or "-" can be typed on the way. */
data class CoordinateEntry(val latitude: String = "", val longitude: String = "") {
    override fun toString() = "CoordinateEntry(hidden)"
}

/**
 * Everything the user can edit. Strings are kept exactly as typed; they are trimmed on save.
 * [coordinateEntry] is non-null while the "Enter coordinates" boxes are open: then the typed
 * coordinates replace [location] when saving.
 */
data class DraftForm(
    val category: WildlifeCategory? = null,
    val commonName: String = "",
    val scientificName: String = "",
    val description: String = "",
    val habitatNotes: String = "",
    val behaviorNotes: String = "",
    val isSensitive: Boolean = false,
    val location: FormLocation? = null,
    val coordinateEntry: CoordinateEntry? = null,
) {
    override fun toString() = "DraftForm(hidden)" // holds notes and coordinates

    companion object {
        fun from(observation: DraftObservation) = DraftForm(
            category = observation.wildlifeCategory,
            commonName = observation.claimedCommonName.orEmpty(),
            scientificName = observation.claimedScientificName.orEmpty(),
            description = observation.description.orEmpty(),
            habitatNotes = observation.habitatNotes.orEmpty(),
            behaviorNotes = observation.behaviorNotes.orEmpty(),
            isSensitive = observation.isSensitive,
            location = if (observation.latitude != null && observation.longitude != null) {
                FormLocation(observation.latitude, observation.longitude, observation.locationAccuracyM)
            } else {
                null
            },
        )
    }
}

/** One message per field, or null when the field is fine. */
data class DraftFormErrors(
    val commonName: String? = null,
    val scientificName: String? = null,
    val description: String? = null,
    val habitatNotes: String? = null,
    val behaviorNotes: String? = null,
    val latitude: String? = null,
    val longitude: String? = null,
) {
    val isValid: Boolean
        get() = listOf(commonName, scientificName, description, habitatNotes, behaviorNotes, latitude, longitude)
            .all { it == null }
}

/**
 * Length as a person counts it: an emoji is 1, not 2. Spaces at the ends don't count,
 * because they are trimmed when saving.
 */
fun charCount(text: String): Int {
    val trimmed = text.trim()
    return trimmed.codePointCount(0, trimmed.length)
}

private fun lengthError(label: String, text: String, max: Int): String? {
    val count = charCount(text)
    return if (count > max) "$label is too long: $count of $max characters." else null
}

/** The result of reading one coordinate box. */
sealed interface CoordinateResult {
    data class Valid(val value: Double) : CoordinateResult
    data class Invalid(val message: String) : CoordinateResult
}

fun parseLatitude(text: String): CoordinateResult = parseCoordinate(text, "Latitude", -90.0, 90.0, "11.24")

fun parseLongitude(text: String): CoordinateResult = parseCoordinate(text, "Longitude", -180.0, 180.0, "125.00")

private fun parseCoordinate(text: String, label: String, min: Double, max: Double, example: String): CoordinateResult {
    val cleaned = text.trim().replace(',', '.') // some keyboards type a decimal comma
    if (cleaned.isEmpty()) return CoordinateResult.Invalid("Enter the ${label.lowercase()}.")
    // Only plain decimal numbers: no "NaN", "Infinity" or "1e2".
    if (!cleaned.matches(Regex("""[+-]?(\d+\.?\d*|\.\d+)"""))) {
        return CoordinateResult.Invalid("$label must be a number, like $example.")
    }
    val value = cleaned.toDouble()
    if (value < min || value > max) {
        return CoordinateResult.Invalid("$label must be between ${min.toInt()} and ${max.toInt()}.")
    }
    return CoordinateResult.Valid(value)
}

fun validate(form: DraftForm): DraftFormErrors {
    val entry = form.coordinateEntry
    return DraftFormErrors(
        commonName = lengthError("Common name", form.commonName, MAX_NAME_CHARS),
        scientificName = lengthError("Scientific name", form.scientificName, MAX_NAME_CHARS),
        description = lengthError("Description", form.description, MAX_NOTE_CHARS),
        habitatNotes = lengthError("Habitat notes", form.habitatNotes, MAX_NOTE_CHARS),
        behaviorNotes = lengthError("Behavior notes", form.behaviorNotes, MAX_NOTE_CHARS),
        latitude = entry?.let { (parseLatitude(it.latitude) as? CoordinateResult.Invalid)?.message },
        longitude = entry?.let { (parseLongitude(it.longitude) as? CoordinateResult.Invalid)?.message },
    )
}

/** The location that saving would store: the typed one while the boxes are open (null if invalid). */
fun DraftForm.locationToSave(): FormLocation? {
    val entry = coordinateEntry ?: return location
    val latitude = (parseLatitude(entry.latitude) as? CoordinateResult.Valid)?.value ?: return null
    val longitude = (parseLongitude(entry.longitude) as? CoordinateResult.Valid)?.value ?: return null
    return FormLocation(latitude, longitude, accuracyM = null) // typed in: accuracy unknown
}

private fun String.trimmedOrNull(): String? = trim().ifEmpty { null }

/**
 * The saved Draft with this form's values. Keeps uuid, observedAt, createdAt and syncState.
 * The coordinates are stored exactly as given: the app never blurs them, even for sensitive
 * species (the server makes the public, generalized location).
 */
fun DraftForm.applyTo(observation: DraftObservation): DraftObservation {
    val place = locationToSave()
    return observation.copy(
        wildlifeCategory = category,
        claimedCommonName = commonName.trimmedOrNull(),
        claimedScientificName = scientificName.trimmedOrNull(),
        description = description.trimmedOrNull(),
        habitatNotes = habitatNotes.trimmedOrNull(),
        behaviorNotes = behaviorNotes.trimmedOrNull(),
        isSensitive = isSensitive,
        latitude = place?.latitude,
        longitude = place?.longitude,
        locationAccuracyM = place?.accuracyM,
    )
}

/** "Ready to submit" or "Needs: ..." for the Draft as it would be saved now. */
fun formStatusText(form: DraftForm, observation: DraftObservation, media: List<DraftMedia>): String =
    statusText(DraftWithMedia(form.applyTo(observation), media))
