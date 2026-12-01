package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure
import io.github.alessiosiriano.scontrini.domain.ocr.OcrResult
import io.github.alessiosiriano.scontrini.domain.ocr.ReceiptTextRecognizer
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptPiece
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import io.github.alessiosiriano.scontrini.domain.receipt.addPieceSafely
import io.github.alessiosiriano.scontrini.domain.receipt.toReading
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * One saved receipt. Reads its text from the photo when that has not been done yet (for example after a new
 * import, or if the app was closed while reading) and lets the user read it again or delete the photo.
 * Saved text is never replaced by a worse reading, and a storage error is shown instead of crashing.
 */
@Suppress("TooManyFunctions") // One function for each button of the receipt screen, plus the reading steps.
class ReceiptViewModel(
    private val id: Long,
    private val repository: ReceiptRepository,
    private val recognizer: ReceiptTextRecognizer,
) : ViewModel() {
    /** True while the text is being read again; the saved text stays visible meanwhile. */
    private val rereading = MutableStateFlow(false)

    /** True when a reading finished but could not be saved: the receipt is still "to read" in storage. */
    private val unsavedReading = MutableStateFlow(false)

    val uiState: StateFlow<ReceiptUiState> =
        combine(repository.observeReceipt(id), rereading, unsavedReading) { receipt, rereading, unsaved ->
            if (receipt == null) ReceiptUiState.Missing else ReceiptUiState.Loaded(receipt, rereading, unsaved)
        }.stateIn(viewModelScope, SharingStarted.Eagerly, ReceiptUiState.Loading)

    private val _notice = MutableStateFlow<ReceiptNotice?>(null)

    /** A one-off message for the user; call [noticeShown] once it has been displayed. */
    val notice: StateFlow<ReceiptNotice?> = _notice.asStateFlow()

    /** Serialises readings and photo deletion, so that a photo is never deleted while it is being read. */
    private val lock = Mutex()

    init {
        // Reads every piece still waiting: the first photo after an import, and each piece added later (scelta L1).
        viewModelScope.launch {
            var pieceCount = -1
            repository.observeReceipt(id).collect { receipt ->
                // A piece added or removed is a new attempt, even after a reading that could not be saved.
                if (receipt != null && receipt.pieces.size != pieceCount) {
                    if (pieceCount != -1) unsavedReading.value = false
                    pieceCount = receipt.pieces.size
                }
                if (receipt != null && receipt.hasPendingPiece && !unsavedReading.value) {
                    lock.withLock { readPieces(onlyPending = true) }
                }
            }
        }
    }

    /** Reads the text of every piece again. The current text of a piece is kept if the new reading is not better. */
    fun reread() {
        val state = uiState.value as? ReceiptUiState.Loaded ?: return
        if (!state.canReread || rereading.value) return
        rereading.value = true
        viewModelScope.launch {
            try {
                lock.withLock { readPieces(onlyPending = false) }
            } finally {
                rereading.value = false
            }
        }
    }

    /** Moves piece [index] one place up or down (scelta N2); waits for a reading in progress to finish first. */
    fun movePiece(
        index: Int,
        up: Boolean,
    ) = changePieces { repository.movePiece(id, index, up) }

    /** Adds the photo at [sourceUri] (from the gallery) as a further piece at the end; it is then read at once. */
    fun addPiece(sourceUri: String) {
        viewModelScope.launch {
            val added = lock.withLock { repository.addPieceSafely(id, sourceUri) }
            if (added == null) _notice.value = ReceiptNotice.PIECE_NOT_SAVED
        }
    }

    /** Removes piece [index] with its photo, so that it can be taken again. */
    fun removePiece(index: Int) = changePieces { repository.removePiece(id, index) }

    /** True while a move or removal waits to be saved: the indexes on screen are not up to date yet. */
    private var pieceChangeQueued = false

    /** One change of the pieces at a time: a quick second tap on "Su" must not move the piece back down. */
    private fun changePieces(change: suspend () -> Unit) {
        if (pieceChangeQueued) return
        pieceChangeQueued = true
        viewModelScope.launch {
            try {
                lock.withLock { safely(change) }
            } finally {
                pieceChangeQueued = false
            }
        }
    }

    private val _deleted = MutableStateFlow(false)

    /** True once the receipt was deleted: the screen closes. */
    val deleted: StateFlow<Boolean> = _deleted.asStateFlow()

    /** Deletes the whole receipt with its photo; waits for a reading in progress to finish first. */
    fun deleteReceipt() {
        viewModelScope.launch {
            lock.withLock { if (safely { repository.deleteReceipt(id) }) _deleted.value = true }
        }
    }

    /** Deletes the photos of all pieces and keeps the text. */
    fun deletePhoto() {
        viewModelScope.launch {
            lock.withLock { safely { repository.deletePhoto(id) } }
        }
    }

    fun noticeShown() {
        _notice.value = null
    }

    /**
     * Must be called with [lock] held. Works on the receipt as stored now, not on an old copy. Reads only the pieces
     * waiting to be read, or ([onlyPending] false) every piece that still has its photo.
     */
    private suspend fun readPieces(onlyPending: Boolean) {
        // Straight from storage: the screen state may lag behind a change that was just made.
        val receipt = repository.observeReceipt(id).first() ?: return
        var allSaved = true
        receipt.pieces.forEachIndexed { index, piece ->
            val wanted = piece.reading == ReceiptReading.Pending || (!onlyPending && piece.photoUri != null)
            if (wanted && !readAndSave(index, piece)) allSaved = false
        }
        unsavedReading.value = !allSaved
    }

    /** Reads one piece and saves its text; false if it could not be saved. */
    private suspend fun readAndSave(
        index: Int,
        piece: ReceiptPiece,
    ): Boolean {
        val photoUri = piece.photoUri
        // Without a photo (not possible through the screen, which waits for the reading before deleting) the
        // piece must still never stay "reading" forever.
        val reading =
            if (photoUri == null) {
                ReceiptReading.Failed(OcrFailure.IMAGE_UNREADABLE)
            } else {
                recognizer.recognizeSafely(photoUri, piece.frame).toReading()
            }
        return when {
            photoUri == null && piece.reading != ReceiptReading.Pending -> {
                // Nothing was read and nothing needs fixing: keep the piece as it is.
                true
            }

            piece.reading is ReceiptReading.Read && reading !is ReceiptReading.Read -> {
                _notice.value = ReceiptNotice.REREAD_KEPT_PREVIOUS_TEXT
                true
            }

            else -> {
                safely { repository.savePieceReading(id, index, reading) }
            }
        }
    }

    /** Runs a storage operation; a failure (e.g. a full phone) becomes a message instead of a crash. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun safely(write: suspend () -> Unit): Boolean =
        try {
            write()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            _notice.value = ReceiptNotice.SAVE_FAILED
            false
        }
}

sealed interface ReceiptUiState {
    data object Loading : ReceiptUiState

    /** The receipt does not exist (any more). */
    data object Missing : ReceiptUiState

    data class Loaded(
        val receipt: Receipt,
        val rereading: Boolean = false,
        /** The last reading could not be saved: the user can try again. */
        val unsavedReading: Boolean = false,
    ) : ReceiptUiState {
        /** A reading (first or repeated) is running. */
        val busy: Boolean get() = rereading || (receipt.hasPendingPiece && !unsavedReading)

        val canReread: Boolean get() = receipt.hasPhoto && !busy

        /** Not while a piece waits to be read: its photo is still needed. */
        val canDeletePhoto: Boolean get() = receipt.hasPhoto && !busy && !receipt.hasPendingPiece

        /** Pieces can be added, moved and removed only while nothing is being read. */
        val canChangePieces: Boolean get() = !busy
    }
}

enum class ReceiptNotice {
    /** Something could not be written to the phone's storage. */
    SAVE_FAILED,

    /** Reading again gave no text, so the text read before was kept. */
    REREAD_KEPT_PREVIOUS_TEXT,

    /** The photo of a further piece could not be copied. */
    PIECE_NOT_SAVED,
}

/** The recognizer reports problems as results; this also guards against an unexpected exception. */
@Suppress("TooGenericExceptionCaught") // A failed reading must show an error, never crash the app.
private suspend fun ReceiptTextRecognizer.recognizeSafely(
    photoUri: String,
    frame: PhotoFrame,
): OcrResult =
    try {
        recognize(photoUri, frame)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        OcrResult.Failed(OcrFailure.ENGINE_ERROR)
    }
