package io.github.alessiosiriano.scontrini.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** The further pieces of long receipts (schema version 4); the first photo stays in the receipt row. */
@Dao
interface ReceiptPieceDao {
    /** Further pieces of every receipt, in order. */
    @Query("SELECT * FROM receipt_piece ORDER BY receipt_id, position")
    fun observeAllPieces(): Flow<List<ReceiptPieceEntity>>

    @Query("SELECT * FROM receipt_piece WHERE receipt_id = :receiptId ORDER BY position")
    fun observePieces(receiptId: Long): Flow<List<ReceiptPieceEntity>>

    @Query("SELECT * FROM receipt_piece WHERE receipt_id = :receiptId ORDER BY position")
    suspend fun getPieces(receiptId: Long): List<ReceiptPieceEntity>

    @Query("SELECT * FROM receipt_piece ORDER BY receipt_id, position")
    suspend fun getAllPieces(): List<ReceiptPieceEntity>

    @Insert
    suspend fun insertPiece(piece: ReceiptPieceEntity): Long

    @Insert
    suspend fun insertPieces(pieces: List<ReceiptPieceEntity>)

    @Query("DELETE FROM receipt_piece WHERE receipt_id = :receiptId")
    suspend fun deletePieces(receiptId: Long)

    @Query(
        "UPDATE receipt_piece SET reading_status = :status, ocr_text = :text, failure_reason = :failureReason " +
            "WHERE receipt_id = :receiptId AND position = :position",
    )
    suspend fun updatePieceReading(
        receiptId: Long,
        position: Int,
        status: String,
        text: String?,
        failureReason: String?,
    )

    @Query(
        "UPDATE receipt_piece SET photo_quarter_turns = :quarterTurns, photo_crop = :crop " +
            "WHERE receipt_id = :receiptId AND position = :position",
    )
    suspend fun updatePieceFrame(
        receiptId: Long,
        position: Int,
        quarterTurns: Int,
        crop: String?,
    )

    /** Writes the receipt row again, with a new first piece after the pieces were moved or removed. */
    @Update
    suspend fun updateReceipt(receipt: ReceiptEntity)
}
