package io.github.alessiosiriano.scontrini.domain.receipt

import kotlinx.coroutines.flow.Flow

/** The saved receipts. Every change is written to the phone's storage before the call returns. */
@Suppress("TooManyFunctions") // The one way receipts are stored: a piece is part of its receipt, not a separate thing.
interface ReceiptRepository {
    /** All receipts, most recent purchase first ([byPurchaseDate]), updated whenever one changes. */
    fun observeReceipts(): Flow<List<Receipt>>

    /** One receipt, updated whenever it changes; null if it does not exist. */
    fun observeReceipt(id: Long): Flow<Receipt?>

    /**
     * Copies the photo at [sourceUri] into the app's private storage and creates a receipt waiting to be read.
     * Returns the new receipt's id, or null if the photo could not be copied (nothing is saved then).
     */
    suspend fun importPhoto(sourceUri: String): Long?

    /** Stores the outcome of a text reading. */
    suspend fun saveReading(
        id: Long,
        reading: ReceiptReading,
    )

    /** Saves how the photo is turned and cropped. The photo file is not changed. */
    suspend fun setPhotoFrame(
        id: Long,
        frame: PhotoFrame,
    )

    /**
     * Copies the photo at [sourceUri] as a further piece at the end of a long receipt, waiting to be read (scelta
     * L1), turned and cropped as [frame]. Returns the new piece's index (the first photo is 0), or null if the photo
     * could not be copied.
     */
    suspend fun addPiece(
        id: Long,
        sourceUri: String,
        frame: PhotoFrame = PhotoFrame.NONE,
    ): Int?

    /** Stores the reading of piece [index] (0 is the first photo, as [saveReading]). */
    suspend fun savePieceReading(
        id: Long,
        index: Int,
        reading: ReceiptReading,
    )

    /** Saves how the photo of piece [index] is turned and cropped (0 is the first photo, as [setPhotoFrame]). */
    suspend fun setPieceFrame(
        id: Long,
        index: Int,
        frame: PhotoFrame,
    )

    /** Swaps piece [index] with the one above it ([up]) or below it (scelta N2). Nothing happens at the ends. */
    suspend fun movePiece(
        id: Long,
        index: Int,
        up: Boolean,
    )

    /** Removes piece [index] with its photo; the pieces after it move up. The only piece is never removed. */
    suspend fun removePiece(
        id: Long,
        index: Int,
    )

    /** Deletes the photos of all pieces of a receipt and keeps everything read from them. */
    suspend fun deletePhoto(id: Long)

    /**
     * Deletes the receipt, its items and its photo. What was learned from its corrections (names and categories of
     * products) stays, as it also applies to other receipts.
     */
    suspend fun deleteReceipt(id: Long)

    /** Removes temporary files left behind by an interrupted save. Never deletes a photo. */
    suspend fun cleanUpPhotos()
}
