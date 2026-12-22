package io.github.alessiosiriano.scontrini.ui.camera

import android.net.Uri
import androidx.camera.core.ImageCapture
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.receipt.CaptureStorage
import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoSize
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import io.github.alessiosiriano.scontrini.domain.receipt.addPieceSafely
import io.github.alessiosiriano.scontrini.domain.receipt.importPhotoSafely
import io.github.alessiosiriano.scontrini.ui.common.ImportState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

/**
 * Takes a receipt photo with the in-app camera, or one from the gallery, and saves it as a new receipt or as a
 * further piece of the long receipt [pieceOf] (scelta L1).
 */
class CameraViewModel(
    private val repository: ReceiptRepository,
    private val captures: CaptureStorage,
    private val pieceOf: Long? = null,
    private val fileUriOf: (String) -> String = { path -> Uri.fromFile(File(path)).toString() },
) : ViewModel() {
    private val _state = MutableStateFlow<ImportState>(ImportState.Idle)

    private val _retryPath = MutableStateFlow<String?>(null)
    private var retriesLeft = 0
    private var retryRequest = 0

    /** The preview's current size: the frame drawn on it becomes the crop of the photo (scelta G1). */
    private var previewSize: PhotoSize? = null

    /** The preview's size when the shutter was pressed: the screen may turn before the photo is saved. */
    private var shotPreviewSize: PhotoSize? = null

    /** [ImportState.Importing] from the shutter press until the photo is saved. */
    val state: StateFlow<ImportState> = _state.asStateFlow()

    /**
     * Not null when the shot must be taken again into this file, after a temporary camera error. The screen takes
     * it with its current camera once that camera is open (it may be a new one, e.g. after a rotation), calls
     * [onRetryStarted] and then reports the result as for the first shot.
     */
    val retryPath: StateFlow<String?> = _retryPath.asStateFlow()

    /**
     * Starts a capture: [takePicture] receives the file to write and must call back [onCaptureSaved] or
     * [onCaptureFailed] with it.
     */
    fun capture(takePicture: (path: String) -> Unit) {
        if (_state.value == ImportState.Importing) return
        _state.value = ImportState.Importing
        shotPreviewSize = previewSize
        retriesLeft = MAX_RETRIES
        viewModelScope.launch {
            val path =
                try {
                    captures.newCaptureFile()
                } catch (_: IOException) {
                    null
                }
            if (path == null) _state.value = ImportState.Failed() else takePicture(path)
        }
    }

    /** Saves the photo the user picked from the gallery: whole, because no frame was drawn on it. */
    fun importFromGallery(uri: String) {
        if (_state.value == ImportState.Importing) return
        _state.value = ImportState.Importing
        viewModelScope.launch {
            val saved = save(uri, crop = null)
            _state.value = if (saved == null) ImportState.Failed() else ImportState.Imported(saved)
        }
    }

    /** The preview's size in pixels: the frame drawn on it becomes the crop of the next photo. */
    fun onPreviewSized(
        width: Int,
        height: Int,
    ) {
        previewSize = PhotoSize(width, height)
    }

    fun onCaptureSaved(path: String) {
        val preview = shotPreviewSize
        viewModelScope.launch {
            // Read before the capture is deleted: the photo may be turned a quarter from the preview.
            val crop =
                preview?.let {
                    ReceiptFrameGeometry.cropForPhoto(it.width, it.height, captures.shownSize(path))
                }
            val saved =
                try {
                    save(fileUriOf(path), crop)
                } finally {
                    // The photo is now with the other receipt photos (or could not be saved): drop the capture.
                    withContext(NonCancellable) { captures.delete(path) }
                }
            // Before the receipt opens, so that its first reading already uses the frame.
            if (pieceOf == null && saved != null && crop != null) cropToFrame(saved, crop)
            _state.value = if (saved == null) ImportState.Failed() else ImportState.Imported(saved)
        }
    }

    /**
     * Saves the photo as a new receipt, or as a piece of [pieceOf] already cropped to the frame (the receipt's
     * screen reads a new piece at once). Returns the receipt's id.
     */
    private suspend fun save(
        uri: String,
        crop: Crop?,
    ): Long? {
        val receiptId = pieceOf ?: return repository.importPhotoSafely(uri)
        val frame = crop?.let { PhotoFrame(crop = it) } ?: PhotoFrame.NONE
        return repository.addPieceSafely(receiptId, uri, frame)?.let { receiptId }
    }

    /** A crop that cannot be saved is no reason to lose the photo: it is then read whole, as before. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun cropToFrame(
        id: Long,
        crop: Crop,
    ) {
        try {
            repository.setPhotoFrame(id, PhotoFrame(crop = crop))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Nothing else to do: the whole photo is used.
        }
    }

    /**
     * The camera could not take the picture: [code] is its error code and [cause] the kind of underlying
     * error, if any (see [ImportState.Failed]). Errors that are usually temporary, such as the camera being
     * briefly closed while it reconfigures itself (some phones do this, e.g. right after opening), are retried a
     * few times before the user is told.
     */
    fun onCaptureFailed(
        path: String,
        code: Int,
        cause: String? = null,
    ) {
        viewModelScope.launch {
            if (code in TEMPORARY_ERRORS && retriesLeft > 0) {
                retriesLeft--
                delay(RETRY_DELAY_MS)
                val request = ++retryRequest
                _retryPath.value = path
                // If the camera does not come back in time (e.g. another app took it), tell the user instead of
                // leaving the screen waiting.
                delay(RETRY_WAIT_TIMEOUT_MS)
                if (request != retryRequest || _retryPath.value == null) return@launch
                _retryPath.value = null
            }
            captures.delete(path)
            _state.value = ImportState.Failed(cameraErrorCode = code, cameraErrorCause = cause)
        }
    }

    /**
     * Call when the screen is about to take the shot again into [retryPath]; false means the retry was given up
     * meanwhile (and already reported), so the shot must not be taken.
     */
    fun onRetryStarted(): Boolean {
        if (_retryPath.value == null) return false
        _retryPath.value = null
        // The retry is shot with the preview as it is now, which may have turned since the first press.
        shotPreviewSize = previewSize
        return true
    }

    /** Call once the screen has reacted to [ImportState.Imported] or [ImportState.Failed]. */
    fun handled() {
        _state.value = ImportState.Idle
    }

    internal companion object {
        /** Camera errors worth trying again: the camera was closed meanwhile, or the shot itself failed. */
        val TEMPORARY_ERRORS = setOf(ImageCapture.ERROR_CAMERA_CLOSED, ImageCapture.ERROR_CAPTURE_FAILED)
        const val MAX_RETRIES = 2
        const val RETRY_DELAY_MS = 500L
        const val RETRY_WAIT_TIMEOUT_MS = 6_000L
    }
}
