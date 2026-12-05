package com.makersphere.biomapleyte.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.util.Log
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.viewModelScope
import com.makersphere.biomapleyte.SentinelApplication
import com.makersphere.biomapleyte.location.LocationFix
import com.makersphere.biomapleyte.location.LocationReader
import com.makersphere.biomapleyte.location.hasAnyLocation
import java.io.File
import java.io.IOException
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private const val TAG = "CaptureViewModel"
private const val THUMBNAIL_PX = 256

enum class FlashMode(val cameraXValue: Int) {
    Off(ImageCapture.FLASH_MODE_OFF),
    On(ImageCapture.FLASH_MODE_ON),
    Auto(ImageCapture.FLASH_MODE_AUTO);

    /** Off -> On -> Auto -> Off... */
    fun next(): FlashMode = entries[(ordinal + 1) % entries.size]
}

enum class CaptureError { CameraUnavailable, PhotoNotSaved }

/** What we know about the phone's location right now. */
sealed interface LocationStatus {
    data object Searching : LocationStatus
    data class Found(val fix: LocationFix) : LocationStatus
    data object NotFound : LocationStatus // failed, timed out, or location is turned off
    data object NoPermission : LocationStatus
}

/** A saved photo, and when and where it was taken. `location` is null if there was no fix. */
data class CapturedPhoto(val file: File, val takenAt: Instant, val location: LocationFix?)

/** Everything the camera screen needs to draw itself. */
data class CaptureUiState(
    val surfaceRequest: SurfaceRequest? = null, // where the live preview gets drawn
    val cameraReady: Boolean = false,
    val canSwitchCamera: Boolean = false,
    val hasFlash: Boolean = false,
    val flashMode: FlashMode = FlashMode.Off,
    val isSaving: Boolean = false,
    val thumbnail: ImageBitmap? = null,
    val capturedPhoto: CapturedPhoto? = null, // the newest photo, with its location
    // Set when a photo's Draft was just saved: the screen opens the editor for this uuid,
    // then calls onPhotoHandled().
    val savedDraftUuid: String? = null,
    val error: CaptureError? = null,
    val location: LocationStatus = LocationStatus.Searching,
)

/** Owns the camera (opening it, switching lens, flash, saving photos) and the location for each photo. */
class CaptureViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(CaptureUiState())
    val uiState: StateFlow<CaptureUiState> = _uiState.asStateFlow()

    /** Which camera we want open. Raising `attempt` opens the same one again. */
    private data class CameraRequest(val lensFacing: Int, val attempt: Int = 0)

    private val cameraRequest = MutableStateFlow(CameraRequest(CameraSelector.LENS_FACING_BACK))

    // The use case that takes photos. Null while no camera is open.
    private var imageCapture: ImageCapture? = null

    private val draftRepository = (application as SentinelApplication).draftRepository
    private val locationReader = LocationReader(application)

    // Raising this number searches for the location again.
    private val locationAttempt = MutableStateFlow(0)

    /**
     * Finds the location once, then again only if the user taps "Try again".
     * The screen cancels this when it closes, which also stops a search in progress.
     */
    suspend fun runLocation() {
        if (!hasAnyLocation(getApplication<Application>())) {
            setLocation(LocationStatus.NoPermission)
            return
        }
        try {
            locationAttempt.collectLatest {
                setLocation(LocationStatus.Searching)
                val fix = locationReader.readOnce()
                setLocation(if (fix != null) LocationStatus.Found(fix) else LocationStatus.NotFound)
            }
        } finally {
            setLocation(LocationStatus.Searching) // forget the old fix: the user may move before coming back
        }
    }

    fun retryLocation() {
        locationAttempt.update { it + 1 }
    }

    private fun setLocation(status: LocationStatus) {
        _uiState.update { it.copy(location = status) }
    }

    /**
     * Keeps the camera open for as long as this function runs. The screen cancels it
     * when it closes. Choosing another lens closes the old camera, then opens the new one.
     */
    suspend fun runCamera(lifecycleOwner: LifecycleOwner) {
        cameraRequest.collectLatest { request -> openCamera(lifecycleOwner, request.lensFacing) }
    }

    private suspend fun openCamera(lifecycleOwner: LifecycleOwner, wantedLens: Int) {
        _uiState.update { it.copy(error = null) }
        var closeCamera: () -> Unit = {}
        try {
            val provider = ProcessCameraProvider.awaitInstance(getApplication<Application>())
            val hasBack = provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)
            val hasFront = provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)
            // Some devices have only one camera: use it whichever way it faces.
            val selector = when {
                wantedLens == CameraSelector.LENS_FACING_FRONT && hasFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                hasBack -> CameraSelector.DEFAULT_BACK_CAMERA
                else -> CameraSelector.DEFAULT_FRONT_CAMERA
            }

            val preview = Preview.Builder().build()
            preview.setSurfaceProvider { request -> _uiState.update { it.copy(surfaceRequest = request) } }
            val capture = ImageCapture.Builder().build()

            closeCamera = { provider.unbind(preview, capture) }
            val camera = provider.bindToLifecycle(lifecycleOwner, selector, preview, capture)

            val hasFlash = camera.cameraInfo.hasFlashUnit()
            if (hasFlash) capture.flashMode = _uiState.value.flashMode.cameraXValue
            imageCapture = capture
            _uiState.update {
                it.copy(cameraReady = true, canSwitchCamera = hasBack && hasFront, hasFlash = hasFlash)
            }

            awaitCancellation() // wait here, camera open, until the screen closes or the lens changes
        } catch (e: CancellationException) {
            throw e // normal: this is how we are told to stop
        } catch (e: Exception) {
            Log.e(TAG, "Could not open the camera", e)
            _uiState.update { it.copy(error = CaptureError.CameraUnavailable) }
        } finally {
            closeCamera()
            imageCapture = null
            _uiState.update {
                it.copy(surfaceRequest = null, cameraReady = false, hasFlash = false, savedDraftUuid = null)
            }
        }
    }

    fun switchCamera() {
        if (_uiState.value.isSaving) return
        cameraRequest.update {
            val other = if (it.lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }
            CameraRequest(other)
        }
    }

    fun cycleFlash() {
        val next = _uiState.value.flashMode.next()
        imageCapture?.flashMode = next.cameraXValue
        _uiState.update { it.copy(flashMode = next) }
    }

    fun takePhoto() {
        val capture = imageCapture ?: return
        if (_uiState.value.isSaving) return // ignore double taps
        // Remember the time and location of the tap. No fix = null, and the photo is still taken.
        val takenAt = Instant.now()
        val location = (_uiState.value.location as? LocationStatus.Found)?.fix
        _uiState.update { it.copy(isSaving = true, error = null) }

        viewModelScope.launch {
            val file = withContext(Dispatchers.IO) { newPhotoFile() }
            capture.takePicture(
                ImageCapture.OutputFileOptions.Builder(file).build(),
                ContextCompat.getMainExecutor(getApplication<Application>()), // run the callback on the main thread
                object : ImageCapture.OnImageSavedCallback {
                    override fun onImageSaved(output: ImageCapture.OutputFileResults) =
                        onSaved(CapturedPhoto(file, takenAt, location), capture)

                    override fun onError(exception: ImageCaptureException) = onSaveFailed(file, exception)
                },
            )
        }
    }

    private fun onSaved(photo: CapturedPhoto, capture: ImageCapture) {
        viewModelScope.launch {
            val draftUuid = try {
                draftRepository.createFromPhoto(photo.file, photo.takenAt, photo.location)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                onSaveFailed(photo.file, e) // for example, the phone's storage is full
                return@launch
            }
            val thumbnail = withContext(Dispatchers.IO) { loadThumbnail(photo.file) }
            // If the user already left the camera, keep the photo but don't change pages.
            val stillOpen = imageCapture === capture
            _uiState.update { it.afterDraftSaved(draftUuid, photo, thumbnail, stillOpen) }
        }
    }

    private fun onSaveFailed(file: File, exception: Exception) {
        Log.e(TAG, "Could not save the photo", exception)
        _uiState.update { it.copy(isSaving = false, error = CaptureError.PhotoNotSaved) }
        viewModelScope.launch(Dispatchers.IO) { file.delete() } // never leave half a photo behind
    }

    /** The screen calls this once it has reacted to `savedDraftUuid`. */
    fun onPhotoHandled() {
        _uiState.update { it.copy(savedDraftUuid = null) }
    }

    fun retry() {
        when (_uiState.value.error) {
            CaptureError.CameraUnavailable -> cameraRequest.update { it.copy(attempt = it.attempt + 1) }
            CaptureError.PhotoNotSaved -> takePhoto()
            null -> Unit
        }
    }

    /** App-private storage: other apps and the gallery can't see this folder. */
    private fun newPhotoFile(): File {
        val folder = File(getApplication<Application>().filesDir, "observations")
        folder.mkdirs() // does nothing if it already exists
        return File(folder, "${UUID.randomUUID()}.jpg")
    }
}

/**
 * The camera state once a photo's Draft is saved. When the camera is still open, it carries
 * the new Draft's uuid so the screen can open the editor for it. Pure, so tests can check it.
 */
internal fun CaptureUiState.afterDraftSaved(
    draftUuid: String,
    photo: CapturedPhoto,
    thumbnail: ImageBitmap?,
    stillOpen: Boolean,
): CaptureUiState = copy(
    isSaving = false,
    thumbnail = thumbnail ?: this.thumbnail,
    capturedPhoto = photo,
    savedDraftUuid = if (stillOpen) draftUuid else null,
)

/** Loads a small, upright copy of the photo. The full photo would waste memory on a 52dp square. */
private fun loadThumbnail(file: File): ImageBitmap? {
    // First read only the size, then load a version shrunk by a power of two.
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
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
        Log.w(TAG, "Could not read the photo's rotation", e)
        0f
    }
    val turn = Matrix().apply { postRotate(degrees) }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, turn, true).asImageBitmap()
}
