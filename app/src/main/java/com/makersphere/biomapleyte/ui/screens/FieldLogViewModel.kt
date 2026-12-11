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
import com.makersphere.biomapleyte.data.observations.ObservationRepository
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.ContributorObservation
import com.makersphere.biomapleyte.ui.images.decodeSampledPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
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

    /** The database couldn't be read. The Drafts are still on the phone; "Try again" reads again. */
    data object Failed : FieldLogUiState
}

/** A one-time note for the user, shown as a snackbar. */
sealed interface FieldLogMessage {
    /** "Draft not deleted. Try again." Carries the uuid so "Retry" deletes the same Draft. */
    data class DeleteFailed(val uuid: String) : FieldLogMessage
    data class WithdrawalFailed(val uuid: String) : FieldLogMessage
    data object Withdrawn : FieldLogMessage
}

data class RemoteObservationsUiState(
    val observations: List<ContributorObservation> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null,
    val hasMore: Boolean = false,
    val signedIn: Boolean = false,
)

/**
 * Gives the Field Log its Drafts, deletes them, and loads their thumbnails.
 *
 * @param scope what [viewModelScope] runs on. The app uses the main thread, like a normal
 *   ViewModel; tests pass their own so they can run without one.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FieldLogViewModel(
    private val repository: DraftRepository,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
    private val observationRepository: ObservationRepository? = null,
) : ViewModel(scope) {

    // Raising this number reads the Drafts again after a failure.
    private val attempt = MutableStateFlow(0)

    /**
     * The Drafts as screen state. The database sends a new list after every capture or
     * delete, so the screen updates by itself. "WhileSubscribed(5_000)" stops listening
     * 5 seconds after the screen goes away (the delay skips a restart when the phone rotates).
     * A read error becomes Failed instead of crashing the app.
     */
    val uiState: StateFlow<FieldLogUiState> = attempt
        .flatMapLatest {
            repository.drafts
                .map<List<DraftWithMedia>, FieldLogUiState> { FieldLogUiState.Loaded(it) }
                .onStart { emit(FieldLogUiState.Loading) }
                .catch { e ->
                    if (e is CancellationException) throw e
                    Log.e(TAG, "Could not read the drafts", e) // database errors never hold Draft content
                    emit(FieldLogUiState.Failed)
                }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FieldLogUiState.Loading)

    private val _message = MutableStateFlow<FieldLogMessage?>(null)
    val message: StateFlow<FieldLogMessage?> = _message.asStateFlow()

    private val _remoteState = MutableStateFlow(RemoteObservationsUiState())
    val remoteState: StateFlow<RemoteObservationsUiState> = _remoteState.asStateFlow()
    private var remoteOffset = 0

    fun refreshObservations() {
        remoteOffset = 0
        _remoteState.value = RemoteObservationsUiState(
            isLoading = true,
            signedIn = observationRepository?.hasSession() == true,
        )
        loadObservations(offset = 0, append = false)
    }

    fun loadMoreObservations() {
        val state = _remoteState.value
        if (state.isLoading || !state.hasMore || !state.signedIn) return
        loadObservations(offset = remoteOffset, append = true)
    }

    private fun loadObservations(offset: Int, append: Boolean) {
        val service = observationRepository ?: return
        if (!service.hasSession()) {
            _remoteState.value = RemoteObservationsUiState()
            return
        }
        viewModelScope.launch {
            _remoteState.update { it.copy(isLoading = true, error = null, signedIn = true) }
            val result = service.listMyObservations(offset = offset)
            when (result) {
                is ApiResult.Success -> {
                    val previous = if (append) _remoteState.value.observations else emptyList()
                    val merged = (previous + result.data).distinctBy { it.id }
                    remoteOffset = merged.size
                    _remoteState.value = RemoteObservationsUiState(
                        observations = merged,
                        hasMore = result.data.size == ObservationRepository.PAGE_SIZE,
                        signedIn = true,
                    )
                }
                is ApiResult.Failure -> _remoteState.update {
                    it.copy(
                        isLoading = false,
                        error = if (result.httpStatus == 401) {
                            "Sign in again to view your submitted observations."
                        } else {
                            "Couldn't load your submitted observations. Try again."
                        },
                    )
                }
                is ApiResult.NetworkError, is ApiResult.Malformed -> _remoteState.update {
                    it.copy(isLoading = false, error = "Couldn't load your submitted observations. Try again.")
                }
            }
        }
    }

    fun withdraw(observationId: String) {
        val service = observationRepository ?: return
        viewModelScope.launch {
            when (val result = service.withdrawMyObservation(observationId)) {
                is ApiResult.Success -> {
                    _remoteState.update { state ->
                        state.copy(
                            observations = state.observations.map { observation ->
                                if (observation.id == observationId) observation.copy(status = result.data.status) else observation
                            },
                        )
                    }
                    _message.value = FieldLogMessage.Withdrawn
                }
                else -> _message.value = FieldLogMessage.WithdrawalFailed(observationId)
            }
        }
    }

    /** "Try again" after Failed. */
    fun retry() {
        attempt.update { it + 1 }
    }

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
                Log.e(TAG, "Could not delete a draft", e)
                _message.value = FieldLogMessage.DeleteFailed(uuid) // the Draft stays in the list
            }
        }
    }

    /** The screen calls this after showing the message. */
    fun onMessageShown() {
        _message.value = null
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
                FieldLogViewModel(app.draftRepository, observationRepository = app.observationRepository)
            }
        }
    }
}
