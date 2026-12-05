package com.makersphere.biomapleyte.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "FieldLogViewModel"

// A 56dp square is about 170px on most phones. Decoding a bit bigger keeps it sharp.
private const val THUMBNAIL_PX = 192

// Thumbnails kept in memory, so scrolling back doesn't load them again. About 25 of them.
private const val THUMBNAIL_CACHE_BYTES = 4 * 1024 * 1024

/** What the Field Log shows. */
sealed interface FieldLogUiState {
    /** The database hasn't answered yet. Shows nothing, so "No drafts" doesn't flash up. */
    data object Loading : FieldLogUiState

    /** All Drafts, newest first. May be empty. */
    data class Loaded(val drafts: List<DraftWithMedia>) : FieldLogUiState
}

/** Gives the Field Log its Drafts, deletes them, and loads their thumbnails. */
class FieldLogViewModel(private val repository: DraftRepository) : ViewModel() {

    /**
     * The Drafts as screen state. The database sends a new list after every capture or
     * delete, so the screen updates by itself. "WhileSubscribed(5_000)" stops listening
     * 5 seconds after the screen goes away (the delay skips a restart when the phone rotates).
     */
    val uiState: StateFlow<FieldLogUiState> = repository.drafts
        .map { FieldLogUiState.Loaded(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FieldLogUiState.Loading)

    private val thumbnails = object : LruCache<String, ImageBitmap>(THUMBNAIL_CACHE_BYTES) {
        override fun sizeOf(key: String, value: ImageBitmap) = value.asAndroidBitmap().byteCount
    }

    /** Deletes the Draft, its photo rows and its photo files. */
    fun delete(uuid: String) {
        viewModelScope.launch {
            try {
                repository.delete(uuid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not delete a draft", e) // the Draft stays in the list
            }
        }
    }

    /** A thumbnail already in memory, or null. Quick, so it is safe on the main thread. */
    fun cachedThumbnail(media: DraftMedia): ImageBitmap? = thumbnails.get(media.uuid)

    /** Loads a small, upright thumbnail on a background thread. Null if the file is missing or broken. */
    suspend fun thumbnail(media: DraftMedia): ImageBitmap? {
        thumbnails.get(media.uuid)?.let { return it }
        val file = repository.fileOf(media)
        val loaded = withContext(Dispatchers.IO) { decodeThumbnail(file) } ?: return null
        thumbnails.put(media.uuid, loaded)
        return loaded
    }

    companion object {
        /** Tells Compose's viewModel() how to build this ViewModel with the app's repository. */
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                FieldLogViewModel(app.draftRepository)
            }
        }
    }
}

/** Reads only a shrunk copy of the photo (never the full 12-megapixel image), turned upright. */
private fun decodeThumbnail(file: File): ImageBitmap? {
    if (!file.exists()) return null
    // First read only the size, then load a version shrunk by a power of two.
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    if (options.outWidth <= 0 || options.outHeight <= 0) return null
    var shrink = 1
    while (minOf(options.outWidth, options.outHeight) / (shrink * 2) >= THUMBNAIL_PX) shrink *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = shrink
    val bitmap = BitmapFactory.decodeFile(file.path, options) ?: return null

    // Cameras often save photos sideways plus a note (EXIF) saying how to turn them.
    val degrees = try {
        when (ExifInterface(file.path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } catch (e: IOException) {
        Log.w(TAG, "Could not read a photo's rotation", e)
        0f
    }
    if (degrees == 0f) return bitmap.asImageBitmap()
    val turn = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, turn, true).asImageBitmap()
}
