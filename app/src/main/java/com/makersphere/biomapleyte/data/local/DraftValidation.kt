package com.makersphere.biomapleyte.data.local

/** The server's limit for one photo: 10 MB. */
const val MAX_PHOTO_BYTES = 10L * 1024 * 1024

/** True when a Draft has everything the server requires. Not used for syncing yet. */
fun canSubmit(draft: DraftWithMedia): Boolean {
    val observation = draft.observation
    return observation.wildlifeCategory != null &&
        observation.latitude != null &&
        observation.longitude != null &&
        draft.media.any { it.fileSize in 1..MAX_PHOTO_BYTES }
}
