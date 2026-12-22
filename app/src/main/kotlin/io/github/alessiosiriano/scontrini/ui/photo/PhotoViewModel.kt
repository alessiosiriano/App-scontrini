package io.github.alessiosiriano.scontrini.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.photo.PhotoGallery
import io.github.alessiosiriano.scontrini.domain.photo.galleryName
import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.ZoneId

/** The photo of one receipt, with how the user turned and cropped it. */
sealed interface PhotoState {
    data object Loading : PhotoState

    /** The receipt or its photo no longer exists. */
    data object Missing : PhotoState

    data class Ready(
        val photoUri: String,
        val frame: PhotoFrame,
    ) : PhotoState
}

/** Copying the photo into the gallery: null when nothing is going on or the outcome was already shown. */
enum class GallerySave { RUNNING, SAVED, FAILED }

/**
 * Full-screen photo of piece [pieceIndex] of a receipt (0 is the first photo): turning and cropping are saved at
 * once and never change the photo file.
 */
class PhotoViewModel(
    private val receiptId: Long,
    private val repository: ReceiptRepository,
    private val gallery: PhotoGallery,
    private val pieceIndex: Int = 0,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    val photo: StateFlow<PhotoState> =
        repository
            .observeReceipt(receiptId)
            .map { receipt ->
                val piece = receipt?.pieces?.getOrNull(pieceIndex)
                val uri = piece?.photoUri
                if (uri == null) PhotoState.Missing else PhotoState.Ready(uri, piece.frame)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PhotoState.Loading)

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private val _gallerySave = MutableStateFlow<GallerySave?>(null)
    val gallerySave: StateFlow<GallerySave?> = _gallerySave.asStateFlow()

    // One change at a time, each starting from the frame as stored: two quick taps on "Ruota" turn twice.
    private val lock = Mutex()

    fun turnClockwise() = update { it.turnedClockwise() }

    /** Keeps only [crop] of the turned photo, or all of it when null. */
    fun setCrop(crop: Crop?) = update { it.copy(crop = crop?.takeUnless(Crop::isWhole)) }

    fun saveFailedShown() {
        _saveFailed.value = false
    }

    /** Copies the photo into the gallery as it is shown, turned and cropped (scelta E1). */
    @Suppress("TooGenericExceptionCaught") // A failure becomes a message, never a crash.
    fun saveToGallery() {
        if (_gallerySave.value == GallerySave.RUNNING) return
        _gallerySave.value = GallerySave.RUNNING
        viewModelScope.launch {
            _gallerySave.value =
                try {
                    if (copyToGallery()) GallerySave.SAVED else GallerySave.FAILED
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    GallerySave.FAILED
                }
        }
    }

    fun gallerySaveShown() {
        _gallerySave.value = null
    }

    private suspend fun copyToGallery(): Boolean {
        // After any turn or crop still being saved.
        val receipt = lock.withLock { repository.observeReceipt(receiptId).first() }
        val piece = receipt?.pieces?.getOrNull(pieceIndex)
        val uri = piece?.photoUri ?: return false
        return gallery.save(uri, piece.frame, receipt.galleryName(pieceIndex, zone()))
    }

    @Suppress("TooGenericExceptionCaught") // A failed save (e.g. a full phone) becomes a message, never a crash.
    private fun update(change: (PhotoFrame) -> PhotoFrame) {
        viewModelScope.launch {
            lock.withLock {
                try {
                    val receipt = repository.observeReceipt(receiptId).first() ?: return@withLock
                    val piece = receipt.pieces.getOrNull(pieceIndex) ?: return@withLock
                    repository.setPieceFrame(receiptId, pieceIndex, change(piece.frame))
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _saveFailed.value = true
                }
            }
        }
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
