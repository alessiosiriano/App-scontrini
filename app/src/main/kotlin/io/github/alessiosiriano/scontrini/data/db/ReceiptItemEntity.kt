package io.github.alessiosiriano.scontrini.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * One product line of a receipt the user corrected (schema version 2). Lines of receipts never corrected are not
 * stored: they are read from the text.
 */
@Entity(
    tableName = "receipt_item",
    foreignKeys = [
        ForeignKey(
            entity = ReceiptEntity::class,
            parentColumns = ["id"],
            childColumns = ["receipt_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("receipt_id"), Index("category_id")],
)
data class ReceiptItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "receipt_id")
    val receiptId: Long,
    /** Order on the receipt, from 0. */
    val position: Int,
    /** The text printed on the receipt (or typed, for a line the user added): finds learned corrections. */
    @ColumnInfo(name = "printed_text")
    val printedText: String,
    /** Name the user gave this line only, or null to use the learned or printed name. */
    val name: String?,
    /** Price printed on the line in cents (already multiplied by the quantity), or null if unknown. */
    @ColumnInfo(name = "price_cents")
    val priceCents: Long?,
    /** Sum of the discounts on this line, in negative cents. */
    @ColumnInfo(name = "discount_cents", defaultValue = "0")
    val discountCents: Long = 0,
    @ColumnInfo(name = "piece_count")
    val pieceCount: Int? = null,
    @ColumnInfo(name = "unit_price_cents")
    val unitPriceCents: Long? = null,
    @ColumnInfo(name = "weight_grams")
    val weightGrams: Int? = null,
    @ColumnInfo(name = "price_per_kg_cents")
    val pricePerKgCents: Long? = null,
    /**
     * Category the user chose for this line, or null to follow learned corrections and the dictionary. A line with
     * its own category keeps it when the same product is corrected elsewhere (scelta D1).
     */
    @ColumnInfo(name = "category_id")
    val categoryId: Long?,
)
