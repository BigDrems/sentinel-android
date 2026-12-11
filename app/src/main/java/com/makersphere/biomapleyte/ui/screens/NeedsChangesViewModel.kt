package com.makersphere.biomapleyte.ui.screens

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import com.makersphere.biomapleyte.data.observations.LocalPhoto
import com.makersphere.biomapleyte.data.observations.ObservationRepository
import com.makersphere.biomapleyte.data.observations.PhotoUploadResult
import com.makersphere.biomapleyte.data.remote.ApiResult
import com.makersphere.biomapleyte.data.remote.ContributorObservation
import com.makersphere.biomapleyte.data.remote.ExactLocation
import com.makersphere.biomapleyte.data.remote.ObservationUpdate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class ObservationEditForm(
    val category: WildlifeCategory,
    val claimedName: String,
    val claimedScientificName: String,
    val fieldNotes: String,
    val habitatNotes: String,
    val behaviorNotes: String,
    val latitude: String,
    val longitude: String,
    val isSensitive: Boolean,
    val locationAccuracyM: Double?,
) {
    override fun toString() = "ObservationEditForm(hidden)"
}

sealed interface NeedsChangesUiState {
    data object Loading : NeedsChangesUiState
    data object NotFound : NeedsChangesUiState
    data object NotEditable : NeedsChangesUiState
    data class Failed(val message: String) : NeedsChangesUiState
    data class Editing(
        val observation: ContributorObservation,
        val form: ObservationEditForm,
        val selectedPhotos: Int = 0,
        val isLoadingPhotos: Boolean = false,
        val isSaving: Boolean = false,
        val message: String? = null,
    ) : NeedsChangesUiState
}

class NeedsChangesViewModel(
    private val repository: ObservationRepository,
    private val context: Context,
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {
    private val _uiState = MutableStateFlow<NeedsChangesUiState>(NeedsChangesUiState.Loading)
    val uiState: StateFlow<NeedsChangesUiState> = _uiState.asStateFlow()
    private var observationId: String? = null
    private var replacementPhotos: List<LocalPhoto> = emptyList()

    fun open(id: String) {
        if (observationId == id && _uiState.value !is NeedsChangesUiState.Loading) return
        observationId = id
        _uiState.value = NeedsChangesUiState.Loading
        load()
    }

    fun retry() {
        if (_uiState.value is NeedsChangesUiState.Failed) load()
    }

    private fun load() {
        val id = observationId ?: return
        viewModelScope.launch {
            when (val result = repository.getMyObservation(id)) {
                is ApiResult.Success -> {
                    if (result.data.status != "needs_changes" || result.data.isClaimed) {
                        _uiState.value = NeedsChangesUiState.NotEditable
                        return@launch
                    }
                    _uiState.value = NeedsChangesUiState.Editing(result.data, result.data.toEditForm())
                }
                is ApiResult.Failure -> _uiState.value = when (result.httpStatus) {
                    404 -> NeedsChangesUiState.NotFound
                    else -> NeedsChangesUiState.Failed("Couldn't load this observation. Try again.")
                }
                is ApiResult.NetworkError, is ApiResult.Malformed ->
                    _uiState.value = NeedsChangesUiState.Failed("Couldn't load this observation. Check your connection and try again.")
            }
        }
    }

    fun setCategory(value: WildlifeCategory) = edit { copy(form = form.copy(category = value)) }
    fun setClaimedName(value: String) = edit { copy(form = form.copy(claimedName = value)) }
    fun setClaimedScientificName(value: String) = edit { copy(form = form.copy(claimedScientificName = value)) }
    fun setFieldNotes(value: String) = edit { copy(form = form.copy(fieldNotes = value)) }
    fun setHabitatNotes(value: String) = edit { copy(form = form.copy(habitatNotes = value)) }
    fun setBehaviorNotes(value: String) = edit { copy(form = form.copy(behaviorNotes = value)) }
    fun setLatitude(value: String) = edit { copy(form = form.copy(latitude = value)) }
    fun setLongitude(value: String) = edit { copy(form = form.copy(longitude = value)) }
    fun setSensitive(value: Boolean) = edit { copy(form = form.copy(isSensitive = value)) }

    private fun edit(change: NeedsChangesUiState.Editing.() -> NeedsChangesUiState.Editing) {
        _uiState.update { state -> if (state is NeedsChangesUiState.Editing) state.change() else state }
    }

    fun selectReplacementPhotos(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val current = _uiState.value as? NeedsChangesUiState.Editing ?: return
        if (current.isSaving || current.isLoadingPhotos) return
        edit { copy(isLoadingPhotos = true, message = null) }
        viewModelScope.launch {
            try {
                val photos = withContext(Dispatchers.IO) { copyPhotos(context, uris) }
                replacementPhotos.forEach { it.file.delete() }
                replacementPhotos = photos
                edit { copy(selectedPhotos = photos.size, isLoadingPhotos = false) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                edit {
                    copy(
                        isLoadingPhotos = false,
                        message = "A selected photo is unreadable, unsupported, or larger than 10 MB.",
                    )
                }
            }
        }
    }

    fun clearReplacementPhotos() {
        replacementPhotos.forEach { it.file.delete() }
        replacementPhotos = emptyList()
        edit { copy(selectedPhotos = 0, message = null) }
    }

    fun save() {
        val current = _uiState.value as? NeedsChangesUiState.Editing ?: return
        if (current.isSaving || current.isLoadingPhotos) return
        val latitude = (parseLatitude(current.form.latitude) as? CoordinateResult.Valid)?.value
        val longitude = (parseLongitude(current.form.longitude) as? CoordinateResult.Valid)?.value
        val form = current.form
        val textTooLong = charCount(form.claimedName) > MAX_NAME_CHARS ||
            charCount(form.claimedScientificName) > MAX_NAME_CHARS ||
            listOf(form.fieldNotes, form.habitatNotes, form.behaviorNotes).any { charCount(it) > MAX_NOTE_CHARS }
        if (latitude == null || longitude == null || textTooLong) {
            edit { copy(message = "Check the location and keep names and notes within their character limits.") }
            return
        }
        edit { copy(isSaving = true, message = null) }
        viewModelScope.launch {
            val newMediaIds = if (replacementPhotos.isNotEmpty()) {
                when (val uploaded = repository.uploadReplacementPhotos(replacementPhotos)) {
                    is PhotoUploadResult.Uploaded -> uploaded.mediaIds
                    PhotoUploadResult.AuthenticationRequired -> return@launch saveFailed("Sign in again to continue.")
                    PhotoUploadResult.ConsentRequired -> return@launch saveFailed("Current Contributor Consent is required.")
                    is PhotoUploadResult.Retryable -> return@launch saveFailed(uploaded.message)
                    is PhotoUploadResult.Rejected -> return@launch saveFailed(uploaded.message)
                }
            } else null

            val observation = current.observation
            val update = ObservationUpdate(
                wildlifeCategory = form.category.name.lowercase(),
                exactLocation = ExactLocation(latitude, longitude),
                locationAccuracyM = form.locationAccuracyM,
                isSensitive = form.isSensitive,
                fieldNotes = form.fieldNotes.trim().ifEmpty { null },
                habitatNotes = form.habitatNotes.trim().ifEmpty { null },
                behaviorNotes = form.behaviorNotes.trim().ifEmpty { null },
                taxonId = observation.taxon?.id,
                claimedName = if (observation.taxon == null) form.claimedName.trim().ifEmpty { null } else null,
                claimedScientificName = if (observation.taxon == null) form.claimedScientificName.trim().ifEmpty { null } else null,
                mediaIds = newMediaIds,
            )
            when (val result = repository.updateMyObservation(observation.id, update)) {
                is ApiResult.Success -> {
                    replacementPhotos.forEach { it.file.delete() }
                    replacementPhotos = emptyList()
                    _uiState.value = NeedsChangesUiState.Editing(result.data, result.data.toEditForm(), message = "Changes submitted.")
                }
                is ApiResult.Failure -> when {
                    result.httpStatus == 401 -> saveFailed("Sign in again to continue.")
                    result.httpStatus == 403 && result.opCode == "CONSENT_REQUIRED" ->
                        saveFailed("Current Contributor Consent is required.")
                    result.httpStatus == 409 -> saveFailed("This observation is no longer in Needs Changes.")
                    else -> saveFailed("The server couldn't save these changes. Try again.")
                }
                is ApiResult.NetworkError -> saveFailed("Couldn't reach the server. Your changes are still on this screen.")
                is ApiResult.Malformed -> saveFailed("The server response could not be read. Try again.")
            }
        }
    }

    private fun saveFailed(message: String) {
        edit { copy(isSaving = false, message = message) }
    }

    override fun onCleared() {
        replacementPhotos.forEach { it.file.delete() }
        super.onCleared()
    }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                NeedsChangesViewModel(app.observationRepository, app)
            }
        }
    }
}

private fun ContributorObservation.toEditForm() = ObservationEditForm(
    category = WildlifeCategory.entries.firstOrNull { it.name.equals(wildlifeCategory, ignoreCase = true) }
        ?: WildlifeCategory.Other,
    claimedName = claimedName.orEmpty(),
    claimedScientificName = claimedScientificName.orEmpty(),
    fieldNotes = fieldNotes,
    habitatNotes = habitatNotes.orEmpty(),
    behaviorNotes = behaviorNotes.orEmpty(),
    latitude = exactLocation.latitude.toString(),
    longitude = exactLocation.longitude.toString(),
    isSensitive = isSensitive,
    locationAccuracyM = locationAccuracyM,
)

private fun copyPhotos(context: Context, uris: List<Uri>): List<LocalPhoto> {
    require(uris.size in 1..5) { "Select between 1 and 5 photos." }
    val copied = mutableListOf<LocalPhoto>()
    try {
        for (uri in uris) {
            val type = context.contentResolver.getType(uri)
                ?: throw IOException("The selected photo has no readable media type.")
            if (type !in ObservationRepository.SUPPORTED_TYPES) {
                throw IOException("The selected photo type is not supported.")
            }
            val suffix = when (type) {
                "image/jpeg" -> "jpg"
                "image/png" -> "png"
                else -> "webp"
            }
            val file = File(context.cacheDir, "observation-edit-${UUID.randomUUID()}.$suffix")
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IOException("The selected photo could not be opened.")
            try {
                input.use { source ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                        var total = 0L
                        while (true) {
                            val read = source.read(buffer)
                            if (read < 0) break
                            total += read
                            if (total > ObservationRepository.MAX_PHOTO_BYTES) {
                                throw IOException("The selected photo is larger than 10 MB.")
                            }
                            output.write(buffer, 0, read)
                        }
                        if (total == 0L) throw IOException("The selected photo is empty.")
                    }
                }
            } catch (error: Exception) {
                file.delete()
                throw error
            }
            copied += LocalPhoto(file, type)
        }
        return copied
    } catch (error: Exception) {
        copied.forEach { it.file.delete() }
        if (error is IOException) throw error
        throw IOException("Could not copy the selected photos.", error)
    }
}
