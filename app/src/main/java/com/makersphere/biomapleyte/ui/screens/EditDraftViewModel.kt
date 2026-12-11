package com.makersphere.biomapleyte.ui.screens

import android.util.Log
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.data.local.DraftMedia
import com.makersphere.biomapleyte.data.local.DraftObservation
import com.makersphere.biomapleyte.data.local.DraftRepository
import com.makersphere.biomapleyte.data.local.WildlifeCategory
import com.makersphere.biomapleyte.location.LocationFix
import com.makersphere.biomapleyte.location.LocationReader
import com.makersphere.biomapleyte.ui.images.decodeSampledPhoto
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "EditDraftViewModel"

// Big enough to look sharp across the screen, small enough to load quickly (about 1-3 MB).
private const val PREVIEW_PX = 720

/** Why "Use my current location" didn't work. */
enum class LocationProblem { NoPermission, NotFound }

/**
 * A one-time note for the user. SavedOnPhone confirms the automatic save right after a capture.
 * SavedClose: Save worked and nothing is left unsaved, so the editor closes and My Observations
 * says "Draft saved". Saved: Save worked but something was typed while it ran, so the editor
 * stays open and says "Draft saved" itself. SaveFailed keeps the editor open with an error.
 */
enum class EditorMessage { SavedOnPhone, Saved, SavedClose, SaveFailed, LocationUpdated }

/** Everything the Draft editor shows. */
sealed interface EditorUiState {
    data object Loading : EditorUiState

    /** The Draft isn't in the database (deleted, for example). */
    data object NotFound : EditorUiState

    /** The database couldn't be read. The Draft may well still be there; "Try again" reads again. */
    data object LoadFailed : EditorUiState

    data class Editing(
        val saved: DraftObservation, // the Draft as it is in the database
        val media: List<DraftMedia>,
        val form: DraftForm, // what the user has typed so far
        val savedForm: DraftForm, // the form as it was after loading or the last save
        val isSaving: Boolean = false,
        val isLocating: Boolean = false,
        val locationProblem: LocationProblem? = null,
        val message: EditorMessage? = null,
    ) : EditorUiState {
        val errors: DraftFormErrors get() = validate(form)
        val hasChanges: Boolean get() = form != savedForm
        val canSave: Boolean
            get() = !isSaving && !isLocating && errors.isValid &&
                saved.syncState != com.makersphere.biomapleyte.data.local.SyncState.SYNCING &&
                saved.syncState != com.makersphere.biomapleyte.data.local.SyncState.SYNCED
        val status: String get() = formStatusText(form, saved, media)
    }
}

/**
 * Holds the Draft editor's form. It lives in the Activity's ViewModel store, so it keeps the
 * typed text when the phone rotates; [open] starts it fresh each time the editor is opened.
 *
 * When Android destroys the screen for real ("Don't keep activities", or the app killed in the
 * background), this ViewModel is thrown away. So the opening's id, the unsaved form and a
 * pending "Draft saved on this phone" are also kept in [savedState], which Android keeps;
 * the next ViewModel picks them up. (Milestone 4, D1: the typing was lost and the message
 * repeated.)
 *
 * @param savedState Android's saved state for this ViewModel; a fresh one in tests.
 * @param scope what [viewModelScope] runs on: the main thread in the app, the test's own in tests.
 */
class EditDraftViewModel(
    private val repository: DraftRepository,
    private val readLocation: suspend () -> LocationFix?,
    private val savedState: SavedStateHandle = SavedStateHandle(),
    scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate),
) : ViewModel(scope) {

    private val _uiState = MutableStateFlow<EditorUiState>(EditorUiState.Loading)
    val uiState: StateFlow<EditorUiState> = _uiState.asStateFlow()

    private val _photo = MutableStateFlow<ImageBitmap?>(null)
    val photo: StateFlow<ImageBitmap?> = _photo.asStateFlow()

    // Which opening of the editor this state belongs to. The screen keeps the same id across
    // rotation and makes a new one each time the editor is opened.
    // The screen shows uiState only when this matches its own id, so it never flashes
    // the Draft from the last time the editor was open.
    private val _openSession = MutableStateFlow<String?>(null)
    val openSession: StateFlow<String?> = _openSession.asStateFlow()
    private var session: String?
        get() = _openSession.value
        set(value) {
            _openSession.value = value
        }
    private var loadJob: Job? = null
    private var locationJob: Job? = null

    // What the current opening asked for, so "Try again" after LoadFailed loads the same Draft.
    private var openedUuid: String? = null
    private var announceSaved = false
        set(value) {
            field = value
            savedState[KEY_ANNOUNCE] = value
        }

    // The unsaved form brought back from the saved state, put on top of the Draft once it loads.
    private var restoredForm: DraftForm? = null

    init {
        // Keeps the unsaved form in the saved state, and only while there is something unsaved.
        viewModelScope.launch {
            uiState.collect { state ->
                if (state is EditorUiState.Editing) {
                    if (state.hasChanges) savedState.writeForm(state.form) else savedState.clearForm()
                }
            }
        }
    }

    /**
     * Called by the screen. Loads the Draft, unless this is the same opening (a rotation).
     * [justSaved]: the Draft was saved by the camera a moment ago, so say "Draft saved on this
     * phone" once. A rotation keeps the same session, so the message isn't repeated.
     * The same session in a new ViewModel means Android destroyed the screen and brought it
     * back: the unsaved form comes back, and the message is said only if it wasn't yet.
     */
    fun open(draftUuid: String, sessionId: String, justSaved: Boolean = false) {
        if (sessionId == session) return
        loadJob?.cancel()
        locationJob?.cancel()
        // Clear first, then switch the session, so the old Draft is never shown under the new id.
        _uiState.value = EditorUiState.Loading
        _photo.value = null
        val broughtBack = sessionId == savedState.get<String>(KEY_SESSION)
        session = sessionId
        openedUuid = draftUuid
        if (broughtBack) {
            announceSaved = savedState.get<Boolean>(KEY_ANNOUNCE) ?: false
            restoredForm = savedState.readForm()
        } else {
            savedState[KEY_SESSION] = sessionId
            announceSaved = justSaved
            restoredForm = null
            savedState.clearForm()
        }
        load(draftUuid)
    }

    /** "Try again" after LoadFailed. */
    fun retryLoad() {
        val uuid = openedUuid ?: return
        if (_uiState.value != EditorUiState.LoadFailed) return
        _uiState.value = EditorUiState.Loading
        load(uuid)
    }

    private fun load(draftUuid: String) {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            val draft = try {
                repository.getDraft(draftUuid) // Room runs this off the main thread
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not load a draft", e)
                _uiState.value = EditorUiState.LoadFailed // not NotFound: the Draft may still be there
                return@launch
            }
            if (draft == null) {
                _uiState.value = EditorUiState.NotFound
                return@launch
            }
            val savedForm = DraftForm.from(draft.observation)
            val form = restoredForm ?: savedForm
            restoredForm = null
            val message = if (announceSaved) EditorMessage.SavedOnPhone else null
            announceSaved = false // once per opening
            _uiState.value = EditorUiState.Editing(draft.observation, draft.media, form, savedForm = savedForm, message = message)
            draft.media.firstOrNull()?.let { media ->
                _photo.value = withContext(Dispatchers.IO) { decodeSampledPhoto(repository.fileOf(media), PREVIEW_PX) }
            }
        }
    }

    // Changes the form only while a Draft is loaded.
    private fun editForm(change: (DraftForm) -> DraftForm) = _uiState.update { state ->
        if (state is EditorUiState.Editing) state.copy(form = change(state.form)) else state
    }

    private fun editState(change: (EditorUiState.Editing) -> EditorUiState.Editing) = _uiState.update { state ->
        if (state is EditorUiState.Editing) change(state) else state
    }

    fun setCategory(category: WildlifeCategory) = editForm { it.copy(category = category) }
    fun setCommonName(text: String) = editForm { it.copy(commonName = text) }
    fun setScientificName(text: String) = editForm { it.copy(scientificName = text) }
    fun setDescription(text: String) = editForm { it.copy(description = text) }
    fun setHabitatNotes(text: String) = editForm { it.copy(habitatNotes = text) }
    fun setBehaviorNotes(text: String) = editForm { it.copy(behaviorNotes = text) }
    fun setSensitive(sensitive: Boolean) = editForm { it.copy(isSensitive = sensitive) }

    fun startCoordinateEntry() {
        editForm { it.copy(coordinateEntry = CoordinateEntry()) }
        editState { it.copy(locationProblem = null) }
    }

    fun setLatitudeText(text: String) = editForm { it.copy(coordinateEntry = it.coordinateEntry?.copy(latitude = text)) }
    fun setLongitudeText(text: String) = editForm { it.copy(coordinateEntry = it.coordinateEntry?.copy(longitude = text)) }

    /** Closes the boxes and keeps the location from before. */
    fun cancelCoordinateEntry() = editForm { it.copy(coordinateEntry = null) }

    fun removeLocation() {
        editForm { it.copy(location = null, coordinateEntry = null) }
        editState { it.copy(locationProblem = null) }
    }

    /** The screen checked the permission first; call this only when location is allowed. */
    fun useCurrentLocation() {
        val state = _uiState.value as? EditorUiState.Editing ?: return
        if (state.isLocating) return
        editState { it.copy(isLocating = true, locationProblem = null) }
        val mySession = session
        locationJob = viewModelScope.launch {
            val fix = try {
                readLocation() // one reading, gives up after 15 seconds
            } finally {
                if (mySession == session) editState { it.copy(isLocating = false) }
            }
            if (mySession != session) return@launch // the editor was closed and opened again
            if (fix == null) {
                editState { it.copy(locationProblem = LocationProblem.NotFound) }
            } else {
                editForm {
                    it.copy(location = FormLocation(fix.latitude, fix.longitude, fix.accuracyMeters), coordinateEntry = null)
                }
                editState { it.copy(message = EditorMessage.LocationUpdated) }
            }
        }
    }

    fun onLocationPermissionDenied() = editState { it.copy(locationProblem = LocationProblem.NoPermission) }

    fun save() {
        val state = _uiState.value as? EditorUiState.Editing ?: return
        if (!state.canSave) return
        val submitted = state.form
        editState { it.copy(isSaving = true) }
        viewModelScope.launch {
            val saved = try {
                repository.update(submitted.applyTo(state.saved)) // the same uuid: an upsert
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Could not save a draft", e) // the exception never holds the notes
                editState { it.copy(isSaving = false, message = EditorMessage.SaveFailed) }
                return@launch
            }
            if (saved == null) {
                if (repository.getDraft(state.saved.uuid) == null) {
                    _uiState.value = EditorUiState.NotFound
                } else {
                    editState { it.copy(isSaving = false, message = EditorMessage.SaveFailed) }
                }
                return@launch
            }
            val savedForm = DraftForm.from(saved) // trimmed, typed coordinates applied
            editState {
                // Keep anything typed while saving; otherwise show the tidied values.
                val form = if (it.form == submitted) savedForm else it.form
                it.copy(
                    saved = saved,
                    savedForm = savedForm,
                    form = form,
                    isSaving = false,
                    // Close only when closing loses nothing.
                    message = if (form == savedForm) EditorMessage.SavedClose else EditorMessage.Saved,
                )
            }
        }
    }

    /** The screen calls this after showing the message. */
    fun onMessageShown() = editState { it.copy(message = null) }

    companion object {
        val Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as SentinelApplication
                val reader = LocationReader(app)
                EditDraftViewModel(app.draftRepository, readLocation = reader::readOnce, savedState = createSavedStateHandle())
            }
        }

        private const val KEY_SESSION = "editor.session"
        private const val KEY_ANNOUNCE = "editor.announceSaved"
    }
}

// The unsaved form in Android's saved state, one plain value per key. It holds notes and
// coordinates, like the Draft itself; Android keeps it only for this app's task.
private const val FORM = "editor.form"

private fun SavedStateHandle.writeForm(form: DraftForm) {
    clearForm()
    set(FORM, true)
    form.category?.let { set("$FORM.category", it.name) }
    set("$FORM.commonName", form.commonName)
    set("$FORM.scientificName", form.scientificName)
    set("$FORM.description", form.description)
    set("$FORM.habitatNotes", form.habitatNotes)
    set("$FORM.behaviorNotes", form.behaviorNotes)
    set("$FORM.isSensitive", form.isSensitive)
    form.location?.let { location ->
        set("$FORM.latitude", location.latitude)
        set("$FORM.longitude", location.longitude)
        location.accuracyM?.let { set("$FORM.accuracyM", it) }
    }
    form.coordinateEntry?.let { entry ->
        set("$FORM.typedLatitude", entry.latitude)
        set("$FORM.typedLongitude", entry.longitude)
    }
}

private fun SavedStateHandle.readForm(): DraftForm? {
    if (get<Boolean>(FORM) != true) return null
    val latitude = get<Double>("$FORM.latitude")
    val longitude = get<Double>("$FORM.longitude")
    val typedLatitude = get<String>("$FORM.typedLatitude")
    val typedLongitude = get<String>("$FORM.typedLongitude")
    return DraftForm(
        category = get<String>("$FORM.category")?.let { name -> WildlifeCategory.entries.firstOrNull { it.name == name } },
        commonName = get<String>("$FORM.commonName").orEmpty(),
        scientificName = get<String>("$FORM.scientificName").orEmpty(),
        description = get<String>("$FORM.description").orEmpty(),
        habitatNotes = get<String>("$FORM.habitatNotes").orEmpty(),
        behaviorNotes = get<String>("$FORM.behaviorNotes").orEmpty(),
        isSensitive = get<Boolean>("$FORM.isSensitive") ?: false,
        location = if (latitude != null && longitude != null) FormLocation(latitude, longitude, get<Float>("$FORM.accuracyM")) else null,
        coordinateEntry = if (typedLatitude != null && typedLongitude != null) CoordinateEntry(typedLatitude, typedLongitude) else null,
    )
}

private fun SavedStateHandle.clearForm() {
    keys().filter { it == FORM || it.startsWith("$FORM.") }.forEach { remove<Any>(it) }
}
