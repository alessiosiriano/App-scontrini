package io.github.alessiosiriano.scontrini.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ReceiptDao {
    @Query("SELECT * FROM receipt ORDER BY created_at_epoch_ms DESC, id DESC")
    fun observeAll(): Flow<List<ReceiptEntity>>

    @Query("SELECT * FROM receipt WHERE id = :id")
    fun observe(id: Long): Flow<ReceiptEntity?>

    @Query("SELECT * FROM receipt WHERE id = :id")
    suspend fun get(id: Long): ReceiptEntity?

    /** Corrected items of every receipt (receipts never corrected have none). */
    @Query("SELECT * FROM receipt_item ORDER BY receipt_id, position")
    fun observeAllItems(): Flow<List<ReceiptItemEntity>>

    @Query("SELECT * FROM receipt_item WHERE receipt_id = :receiptId ORDER BY position")
    fun observeItems(receiptId: Long): Flow<List<ReceiptItemEntity>>

    @Insert
    suspend fun insert(receipt: ReceiptEntity): Long

    @Query(
        "UPDATE receipt SET reading_status = :status, ocr_text = :text, failure_reason = :failureReason " +
            "WHERE id = :id",
    )
    suspend fun updateReading(
        id: Long,
        status: String,
        text: String?,
        failureReason: String?,
    )

    @Query("UPDATE receipt SET photo_file_name = NULL, photo_quarter_turns = 0, photo_crop = NULL WHERE id = :id")
    suspend fun clearPhoto(id: Long)

    /** Deletes the receipt; its corrected items go with it (foreign key with cascade). */
    @Query("DELETE FROM receipt WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE receipt SET photo_quarter_turns = :quarterTurns, photo_crop = :crop WHERE id = :id")
    suspend fun updatePhotoFrame(
        id: Long,
        quarterTurns: Int,
        crop: String?,
    )
}
