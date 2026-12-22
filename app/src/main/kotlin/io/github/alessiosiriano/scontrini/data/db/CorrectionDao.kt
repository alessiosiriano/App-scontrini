package io.github.alessiosiriano.scontrini.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update

/** The user's corrections to receipts. Callers run related writes in one transaction. */
@Suppress("TooManyFunctions") // One small query for each step of a correction.
@Dao
interface CorrectionDao {
    @Query("SELECT * FROM receipt WHERE id = :id")
    suspend fun receipt(id: Long): ReceiptEntity?

    /** Every receipt, newest first. */
    @Query("SELECT * FROM receipt ORDER BY created_at_epoch_ms DESC, id DESC")
    suspend fun receipts(): List<ReceiptEntity>

    @Query("SELECT * FROM receipt_item WHERE receipt_id = :receiptId ORDER BY position")
    suspend fun items(receiptId: Long): List<ReceiptItemEntity>

    @Insert
    suspend fun insertItems(items: List<ReceiptItemEntity>)

    @Update
    suspend fun updateItem(item: ReceiptItemEntity)

    @Query("DELETE FROM receipt_item WHERE id = :itemId")
    suspend fun deleteItem(itemId: Long)

    /** From now on the items are the stored rows, no longer the text. */
    @Query("UPDATE receipt SET items_edited = 1, receipt_discount_cents = :receiptDiscountCents WHERE id = :id")
    suspend fun markItemsEdited(
        id: Long,
        receiptDiscountCents: Long,
    )

    @Query(
        "UPDATE receipt SET store_override = :store, date_override = :date, total_override_cents = :totalCents " +
            "WHERE id = :id",
    )
    suspend fun updateHeader(
        id: Long,
        store: String?,
        date: String?,
        totalCents: Long?,
    )

    @Query("UPDATE receipt SET checked = :checked WHERE id = :id")
    suspend fun updateChecked(
        id: Long,
        checked: Boolean,
    )

    @Query("DELETE FROM receipt_item WHERE receipt_id = :receiptId")
    suspend fun deleteItems(receiptId: Long)

    @Query("UPDATE receipt SET items_edited = 0, receipt_discount_cents = 0 WHERE id = :id")
    suspend fun markItemsFromText(id: Long)
}
