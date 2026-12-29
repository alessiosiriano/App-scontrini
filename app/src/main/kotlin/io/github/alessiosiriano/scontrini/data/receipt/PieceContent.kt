package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading

/**
 * What one piece of a receipt holds: photo, frame and reading. The first piece lives in the receipt row, the others
 * in `receipt_piece`; moving or removing a piece rewrites these contents in their new order.
 */
internal data class PieceContent(
    val photoFileName: String?,
    val quarterTurns: Int,
    val crop: String?,
    val readingStatus: String,
    val ocrText: String?,
    val failureReason: String?,
) {
    fun toPieceRow(
        receiptId: Long,
        position: Int,
    ) = ReceiptPieceEntity(
        receiptId = receiptId,
        position = position,
        photoFileName = photoFileName,
        photoQuarterTurns = quarterTurns,
        photoCrop = crop,
        readingStatus = readingStatus,
        ocrText = ocrText,
        failureReason = failureReason,
    )
}

/**
 * The text of every piece read so far, joined from the top down without the rows repeated where two pieces meet
 * (scelta M1); null when no piece has been read.
 */
internal fun ReceiptEntity.joinedText(pieces: List<ReceiptPieceEntity>): String? = toReceipt(pieces) { it }.joinedText()

internal fun Receipt.joinedText(): String? =
    if (pieces.any { it.reading is ReceiptReading.Read }) textLines.joinToString("\n") else null

internal fun ReceiptEntity.firstPiece() =
    PieceContent(photoFileName, photoQuarterTurns, photoCrop, readingStatus, ocrText, failureReason)

internal fun ReceiptPieceEntity.content() =
    PieceContent(photoFileName, photoQuarterTurns, photoCrop, readingStatus, ocrText, failureReason)

/** The receipt row holding [first] as its first piece; everything else of the receipt stays as it is. */
internal fun ReceiptEntity.withFirstPiece(first: PieceContent) =
    copy(
        photoFileName = first.photoFileName,
        photoQuarterTurns = first.quarterTurns,
        photoCrop = first.crop,
        readingStatus = first.readingStatus,
        ocrText = first.ocrText,
        failureReason = first.failureReason,
    )
