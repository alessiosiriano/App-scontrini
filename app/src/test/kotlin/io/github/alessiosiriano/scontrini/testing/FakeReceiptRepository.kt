package io.github.alessiosiriano.scontrini.testing

import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptPiece
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.time.Instant

/** In-memory repository for ViewModel tests. */
class FakeReceiptRepository(
    initial: List<Receipt> = emptyList(),
) : ReceiptRepository {
    val receipts = MutableStateFlow(initial)
    val savedReadings = mutableListOf<ReceiptReading>()
    var failWrites = false
    var importResult: () -> Long? = { (receipts.value.maxOfOrNull { it.id } ?: 0) + 1 }

    override fun observeReceipts(): Flow<List<Receipt>> = receipts

    override fun observeReceipt(id: Long): Flow<Receipt?> = receipts.map { list -> list.firstOrNull { it.id == id } }

    override suspend fun importPhoto(sourceUri: String): Long? {
        val id = importResult() ?: return null
        receipts.update { it + Receipt(id, Instant.EPOCH, sourceUri, ReceiptReading.Pending) }
        return id
    }

    override suspend fun saveReading(
        id: Long,
        reading: ReceiptReading,
    ) {
        check(!failWrites) { "storage full" }
        savedReadings += reading
        receipts.update { list -> list.map { if (it.id == id) it.copy(reading = reading) else it } }
    }

    override suspend fun setPhotoFrame(
        id: Long,
        frame: PhotoFrame,
    ) {
        check(!failWrites) { "storage full" }
        receipts.update { list -> list.map { if (it.id == id) it.copy(photoFrame = frame) else it } }
    }

    override suspend fun addPiece(
        id: Long,
        sourceUri: String,
        frame: PhotoFrame,
    ): Int? {
        check(!failWrites) { "storage full" }
        var index: Int? = null
        receipts.update { list ->
            list.map {
                if (it.id == id) {
                    index = it.pieces.size
                    it.copy(morePieces = it.morePieces + ReceiptPiece(sourceUri, frame, ReceiptReading.Pending))
                } else {
                    it
                }
            }
        }
        return index
    }

    override suspend fun savePieceReading(
        id: Long,
        index: Int,
        reading: ReceiptReading,
    ) {
        check(!failWrites) { "storage full" }
        savedReadings += reading
        changePieces(id) { pieces ->
            pieces.mapIndexed { i, piece ->
                if (i ==
                    index
                ) {
                    piece.copy(reading = reading)
                } else {
                    piece
                }
            }
        }
    }

    override suspend fun setPieceFrame(
        id: Long,
        index: Int,
        frame: PhotoFrame,
    ) {
        check(!failWrites) { "storage full" }
        changePieces(id) { pieces ->
            pieces.mapIndexed { i, piece ->
                if (i ==
                    index
                ) {
                    piece.copy(frame = frame)
                } else {
                    piece
                }
            }
        }
    }

    override suspend fun movePiece(
        id: Long,
        index: Int,
        up: Boolean,
    ) {
        check(!failWrites) { "storage full" }
        changePieces(id) { pieces ->
            val other = if (up) index - 1 else index + 1
            if (index !in pieces.indices || other !in pieces.indices) {
                pieces
            } else {
                pieces.toMutableList().apply {
                    this[index] = pieces[other]
                    this[other] = pieces[index]
                }
            }
        }
    }

    override suspend fun removePiece(
        id: Long,
        index: Int,
    ) {
        check(!failWrites) { "storage full" }
        changePieces(id) { pieces ->
            if (pieces.size > 1 &&
                index in pieces.indices
            ) {
                pieces.filterIndexed { i, _ -> i != index }
            } else {
                pieces
            }
        }
    }

    override suspend fun deletePhoto(id: Long) {
        check(!failWrites) { "storage full" }
        changePieces(id) { pieces ->
            val read = pieces.any { it.reading is ReceiptReading.Read }
            val joined = Receipt(id, Instant.EPOCH, null, pieces.first().reading, morePieces = pieces.drop(1)).textLines
            val reading = if (read && pieces.size > 1) ReceiptReading.Read(joined) else pieces.first().reading
            listOf(ReceiptPiece(null, PhotoFrame.NONE, reading))
        }
    }

    private fun changePieces(
        id: Long,
        change: (List<ReceiptPiece>) -> List<ReceiptPiece>,
    ) {
        receipts.update { list ->
            list.map { receipt ->
                if (receipt.id == id) {
                    val pieces = change(receipt.pieces)
                    val first = pieces.first()
                    receipt.copy(
                        photoUri = first.photoUri,
                        photoFrame = first.frame,
                        reading = first.reading,
                        morePieces = pieces.drop(1),
                    )
                } else {
                    receipt
                }
            }
        }
    }

    override suspend fun deleteReceipt(id: Long) {
        check(!failWrites) { "storage full" }
        receipts.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun cleanUpPhotos() = Unit

    companion object {
        fun receipt(
            id: Long,
            reading: ReceiptReading = ReceiptReading.Pending,
            photoUri: String? = "file:///photos/$id",
        ) = Receipt(id, Instant.EPOCH, photoUri, reading)
    }
}
