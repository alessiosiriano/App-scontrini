package io.github.alessiosiriano.scontrini.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Database row of a receipt. Columns are only ever added through tested migrations, never renamed or dropped
 * without one: see DECISIONI.md. Version 2 added the user's corrections: until [itemsEdited] is true the items are
 * read from [ocrText] every time, so that parser improvements also apply to old receipts.
 */
@Entity(tableName = "receipt")
data class ReceiptEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "created_at_epoch_ms")
    val createdAtEpochMs: Long,
    /** File name inside the private photo folder, null after the photo was deleted. */
    @ColumnInfo(name = "photo_file_name")
    val photoFileName: String?,
    /** One of [ReadingStatus], stored by name so the stored value never depends on declaration order. */
    @ColumnInfo(name = "reading_status")
    val readingStatus: String,
    /** The text read from the photo, one printed row per line. */
    @ColumnInfo(name = "ocr_text")
    val ocrText: String?,
    /** Name of an OcrFailure when the reading failed. */
    @ColumnInfo(name = "failure_reason")
    val failureReason: String?,
    /** Store name typed by the user, or null to use the one read from the text. */
    @ColumnInfo(name = "store_override")
    val storeOverride: String? = null,
    /** Purchase date typed by the user (ISO yyyy-MM-dd), or null to use the one read from the text. */
    @ColumnInfo(name = "date_override")
    val dateOverride: String? = null,
    /** Total typed by the user in cents, or null to use the one read from the text. */
    @ColumnInfo(name = "total_override_cents")
    val totalOverrideCents: Long? = null,
    /** True once the user corrected the items: they are then the rows of [ReceiptItemEntity]. */
    @ColumnInfo(name = "items_edited", defaultValue = "0")
    val itemsEdited: Boolean = false,
    /** Discounts on the whole receipt (negative cents) when [itemsEdited], e.g. vouchers. */
    @ColumnInfo(name = "receipt_discount_cents", defaultValue = "0")
    val receiptDiscountCents: Long = 0,
    /** True when the user marked the receipt as checked ("Controllato"): it is no longer "Da controllare". */
    @ColumnInfo(name = "checked", defaultValue = "0")
    val checked: Boolean = false,
    /** Version 3: clockwise turns of the photo in steps of 90 degrees, 0 to 3 (the file is never changed). */
    @ColumnInfo(name = "photo_quarter_turns", defaultValue = "0")
    val photoQuarterTurns: Int = 0,
    /** Version 3: part of the turned photo kept, "left,top,right,bottom" as fractions, or null for all of it. */
    @ColumnInfo(name = "photo_crop")
    val photoCrop: String? = null,
)

enum class ReadingStatus { PENDING, READ, NOTHING_FOUND, FAILED }
