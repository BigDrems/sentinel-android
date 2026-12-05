package com.makersphere.biomapleyte.ui.screens

import android.util.Log
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.DraftWithMedia
import com.makersphere.biomapleyte.ui.images.decodeSampledPhoto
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
        val loaded = withContext(Dispatchers.IO) { decodeSampledPhoto(file, THUMBNAIL_PX) } ?: return null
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
