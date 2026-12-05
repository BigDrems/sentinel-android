package com.makersphere.biomapleyte.data.local

/** The server's limit for one photo: 10 MB. */
const val MAX_PHOTO_BYTES = 10L * 1024 * 1024

/** Something a Draft still needs before the server will accept it. */
enum class MissingField { Category, Location, Photo }

/** What the Draft still needs, in a fixed order. Empty = ready. */
fun missingForSubmit(draft: DraftWithMedia): List<MissingField> {
    val observation = draft.observation
    return buildList {
        if (observation.wildlifeCategory == null) add(MissingField.Category)
        if (observation.latitude == null || observation.longitude == null) add(MissingField.Location)
        if (draft.media.none { it.fileSize in 1..MAX_PHOTO_BYTES }) add(MissingField.Photo)
    }
}

/** True when a Draft has everything the server requires. Not used for syncing yet. */
fun canSubmit(draft: DraftWithMedia): Boolean = missingForSubmit(draft).isEmpty()
