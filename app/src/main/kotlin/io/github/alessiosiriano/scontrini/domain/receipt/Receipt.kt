package io.github.alessiosiriano.scontrini.domain.receipt

import io.github.alessiosiriano.scontrini.core.receipt.JoinedPieces
import io.github.alessiosiriano.scontrini.core.receipt.PieceMerger
import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure
import io.github.alessiosiriano.scontrini.domain.ocr.OcrResult
import java.time.Instant

/** A receipt saved on the phone: its photo (until the user deletes it) and the text read from it. */
data class Receipt(
    val id: Long,
    val createdAt: Instant,
    /** Location of the photo in the app's private storage, or null once the user deleted it. */
    val photoUri: String?,
    val reading: ReceiptReading,
    /**
     * Store, date, total and items with their categories, or null while there is no text and no correction. Built
     * again from the text whenever it is loaded, so that every improvement of the parser and every new correction
     * also applies to receipts saved earlier.
     */
    val details: ReceiptDetails? = null,
    /** How the user turned and cropped the photo; applied when it is shown and read. */
    val photoFrame: PhotoFrame = PhotoFrame.NONE,
    /** Further photos of a long receipt, from the top down, after the first one (scelta L1). */
    val morePieces: List<ReceiptPiece> = emptyList(),
) {
    /** Every piece in order: the first photo (the fields above), then [morePieces]. */
    val pieces: List<ReceiptPiece>
        get() = listOf(ReceiptPiece(photoUri, photoFrame, reading)) + morePieces

    /** True while any piece still waits for its text to be read. */
    val hasPendingPiece: Boolean get() = pieces.any { it.reading == ReceiptReading.Pending }

    /** True when at least one piece still has its photo. */
    val hasPhoto: Boolean get() = pieces.any { it.photoUri != null }

    /** The text of all pieces joined, without the rows repeated where two pieces meet (scelta M1). */
    val textLines: List<String> get() = joined.lines

    /** Set when some rows may be there twice and the user should say so: the text without them. */
    val textWithoutRepeats: List<String>? get() = joined.withoutRepeats

    private val joined: JoinedPieces by lazy {
        // Joining tries several seams and reads the receipt for each: done once, not at every redraw.
        if (morePieces.isEmpty()) {
            JoinedPieces((reading as? ReceiptReading.Read)?.lines.orEmpty())
        } else {
            PieceMerger.join(pieces.mapNotNull { (it.reading as? ReceiptReading.Read)?.lines })
        }
    }
}

/** One photo of a receipt, with how it is turned and cropped and the text read from it. */
data class ReceiptPiece(
    /** null once the user deleted the photo. */
    val photoUri: String?,
    val frame: PhotoFrame,
    val reading: ReceiptReading,
)

/** Where the text reading of a receipt stands. */
sealed interface ReceiptReading {
    /** The photo was saved but its text has not been read yet (or must be read again). */
    data object Pending : ReceiptReading

    data class Read(
        val lines: List<String>,
    ) : ReceiptReading {
        val text: String get() = lines.joinToString("\n")
    }

    data object NothingFound : ReceiptReading

    data class Failed(
        val reason: OcrFailure,
    ) : ReceiptReading
}

fun OcrResult.toReading(): ReceiptReading =
    when (this) {
        is OcrResult.Success -> ReceiptReading.Read(lines)
        OcrResult.NothingFound -> ReceiptReading.NothingFound
        is OcrResult.Failed -> ReceiptReading.Failed(reason)
    }
