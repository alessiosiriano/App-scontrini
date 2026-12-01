package io.github.alessiosiriano.scontrini.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * A further photo of a long receipt (schema version 4, scelte L1, M1, N2 di Alessio). The first photo stays in
 * [ReceiptEntity]; the pieces after it are these rows, in [position] order from 1. Each one has its own photo, frame
 * and reading, as the receipt row has for the first piece.
 */
@Entity(
    tableName = "receipt_piece",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receipt_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("receipt_id")],
)
data class ReceiptPieceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "receipt_id")
    val receiptId: Long,
    /** 1 for the piece right after the first photo, then 2, 3... */
    val position: Int,
    /** File name inside the private photo folder, null after the photo was deleted. */
    @ColumnInfo(name = "photo_file_name")
    val photoFileName: String?,
    @ColumnInfo(name = "photo_quarter_turns", defaultValue = "0")
    val photoQuarterTurns: Int = 0,
    @ColumnInfo(name = "photo_crop")
    val photoCrop: String? = null,
    /** One of [ReadingStatus], by name. */
    @ColumnInfo(name = "reading_status")
    val readingStatus: String,
    @ColumnInfo(name = "ocr_text")
    val ocrText: String?,
    @ColumnInfo(name = "failure_reason")
    val failureReason: String?,
)
