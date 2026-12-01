package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.data.db.ReadingStatus
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity
import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptPiece
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import java.time.Instant

/** Database columns for a reading: status, text and failure reason. */
internal data class StoredReading(
    val status: String,
    val text: String?,
    val failureReason: String?,
)

internal fun ReceiptReading.toStored(): StoredReading =
    when (this) {
        ReceiptReading.Pending -> StoredReading(ReadingStatus.PENDING.name, null, null)
        is ReceiptReading.Read -> StoredReading(ReadingStatus.READ.name, text, null)
        ReceiptReading.NothingFound -> StoredReading(ReadingStatus.NOTHING_FOUND.name, null, null)
        is ReceiptReading.Failed -> StoredReading(ReadingStatus.FAILED.name, null, reason.name)
    }

/**
 * Turns a row into a receipt. Unknown stored values (e.g. written by a newer version of the app) never crash:
 * the reading is shown as pending, so that the text can be read again from the photo.
 */
internal fun ReceiptEntity.toReceipt(
    pieces: List<ReceiptPieceEntity> = emptyList(),
    photoUriOf: (String) -> String,
): Receipt =
    Receipt(
        id = id,
        createdAt = Instant.ofEpochMilli(createdAtEpochMs),
        photoUri = photoFileName?.let(photoUriOf),
        reading = readingOf(readingStatus, ocrText, failureReason),
        photoFrame = StoredPhotoFrame.read(photoQuarterTurns, photoCrop),
        morePieces = pieces.sortedBy { it.position }.map { it.toPiece(photoUriOf) },
    )

private fun ReceiptPieceEntity.toPiece(photoUriOf: (String) -> String): ReceiptPiece =
    ReceiptPiece(
        photoUri = photoFileName?.let(photoUriOf),
        frame = StoredPhotoFrame.read(photoQuarterTurns, photoCrop),
        reading = readingOf(readingStatus, ocrText, failureReason),
    )

private fun readingOf(
    status: String,
    text: String?,
    failureReason: String?,
): ReceiptReading =
    when (ReadingStatus.entries.firstOrNull { it.name == status }) {
        ReadingStatus.READ -> {
            ReceiptReading.Read(text.orEmpty().lines())
        }

        ReadingStatus.NOTHING_FOUND -> {
            ReceiptReading.NothingFound
        }

        ReadingStatus.FAILED -> {
            ReceiptReading.Failed(
                OcrFailure.entries.firstOrNull { it.name == failureReason } ?: OcrFailure.ENGINE_ERROR,
            )
        }

        ReadingStatus.PENDING, null -> {
            ReceiptReading.Pending
        }
    }
