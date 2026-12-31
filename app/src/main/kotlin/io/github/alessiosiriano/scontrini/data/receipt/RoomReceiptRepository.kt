package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.category.ShippedRecognizer
import io.github.alessiosiriano.scontrini.core.receipt.StoreDirectory
import io.github.alessiosiriano.scontrini.data.db.CategoryDao
import io.github.alessiosiriano.scontrini.data.db.ReadingStatus
import io.github.alessiosiriano.scontrini.data.db.ReceiptDao
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceDao
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity
import io.github.alessiosiriano.scontrini.data.photo.PhotoStore
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import io.github.alessiosiriano.scontrini.domain.receipt.byPurchaseDate
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.time.ZoneId

// One function for each operation of ReceiptRepository; storage, clock and transactions are passed in for tests.
@Suppress("TooManyFunctions", "LongParameterList")
class RoomReceiptRepository(
    private val dao: ReceiptDao,
    private val pieceDao: ReceiptPieceDao,
    private val categoryDao: CategoryDao,
    private val photos: PhotoStore,
    /** Where rows are turned into receipts, off the main thread. */
    private val ioDispatcher: CoroutineDispatcher,
    private val nowEpochMs: () -> Long = System::currentTimeMillis,
    /** Runs a block in one database transaction: pieces are rewritten all together or not at all. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit = { it() },
    /** The phone's time zone, which turns the moment of saving into a day for receipts without a date. */
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) : ReceiptRepository {
    /** Categories and corrections change rarely; every receipt is rebuilt with the latest ones. */
    private val categoryContext: Flow<CategoryContext> =
        combine(
            categoryDao.observeCategories(),
            categoryDao.observeDefaults(),
            categoryDao.observeRules(),
            categoryDao.observeStoreCategories(),
            ProductRecognition.ready,
        ) { categories, defaults, rules, stores, ready ->
            CategoryContext(categories, defaults, rules, ShippedRecognizer::recognize.takeIf { ready }, stores)
        }

    private val learnedStores: Flow<StoreDirectory> =
        combine(dao.observeAll(), pieceDao.observeAllPieces()) { rows, pieces ->
            learnedStores(rows, pieces.groupBy { it.receiptId })
        }.distinctUntilChanged()

    override fun observeReceipts(): Flow<List<Receipt>> =
        combine(
            dao.observeAll(),
            dao.observeAllItems(),
            pieceDao.observeAllPieces(),
            categoryContext,
        ) { rows, items, pieces, context ->
            val itemsByReceipt = items.groupBy { it.receiptId }
            val piecesByReceipt = pieces.groupBy { it.receiptId }
            val stores = learnedStores(rows, piecesByReceipt)
            rows
                .map { row ->
                    val items = itemsByReceipt[row.id].orEmpty()
                    row.toReceipt(items, context, piecesByReceipt[row.id].orEmpty(), stores, photos::uriOf)
                }.byPurchaseDate(zone())
        }.flowOn(ioDispatcher)

    override fun observeReceipt(id: Long): Flow<Receipt?> =
        combine(
            dao.observe(id),
            dao.observeItems(id),
            pieceDao.observePieces(id),
            categoryContext,
            learnedStores,
        ) { row, items, pieces, c, stores ->
            row?.toReceipt(items, c, pieces, stores, photos::uriOf)
        }.flowOn(ioDispatcher)

    @Suppress("TooGenericExceptionCaught") // Cleans up and rethrows: nothing is swallowed.
    override suspend fun importPhoto(sourceUri: String): Long? {
        val fileName = photos.copy(sourceUri) ?: return null
        val receipt =
            ReceiptEntity(
                createdAtEpochMs = nowEpochMs(),
                photoFileName = fileName,
                readingStatus = ReadingStatus.PENDING.name,
                ocrText = null,
                failureReason = null,
            )
        return try {
            dao.insert(receipt)
        } catch (e: Throwable) {
            // Do not leave a photo that no receipt points to, even if the save was cancelled.
            withContext(NonCancellable) { photos.delete(fileName) }
            throw e
        }
    }

    override suspend fun saveReading(
        id: Long,
        reading: ReceiptReading,
    ) {
        val stored = reading.toStored()
        dao.updateReading(id, stored.status, stored.text, stored.failureReason)
    }

    override suspend fun setPhotoFrame(
        id: Long,
        frame: PhotoFrame,
    ) {
        val stored = StoredPhotoFrame.write(frame)
        dao.updatePhotoFrame(id, stored.quarterTurns, stored.crop)
    }

    @Suppress("TooGenericExceptionCaught") // Cleans up and rethrows: nothing is swallowed.
    override suspend fun addPiece(
        id: Long,
        sourceUri: String,
        frame: PhotoFrame,
    ): Int? {
        // Pieces left without photos by v0.6.0 are first joined into one, so that they do not come back empty.
        if (dao.get(id)?.let { it.photoFileName == null } == true) deletePhoto(id)
        val fileName = photos.copy(sourceUri) ?: return null
        val storedFrame = StoredPhotoFrame.write(frame)
        var index: Int? = null
        try {
            inTransaction tx@{
                if (dao.get(id) != null) {
                    val position = (pieceDao.getPieces(id).maxOfOrNull { it.position } ?: 0) + 1
                    pieceDao.insertPiece(
                        ReceiptPieceEntity(
                            receiptId = id,
                            position = position,
                            photoFileName = fileName,
                            photoQuarterTurns = storedFrame.quarterTurns,
                            photoCrop = storedFrame.crop,
                            readingStatus = ReadingStatus.PENDING.name,
                            ocrText = null,
                            failureReason = null,
                        ),
                    )
                    index = position
                }
            }
        } catch (e: Throwable) {
            withContext(NonCancellable) { photos.delete(fileName) }
            throw e
        }
        // The receipt was deleted meanwhile: no piece points to the copy.
        if (index == null) photos.delete(fileName)
        return index
    }

    override suspend fun savePieceReading(
        id: Long,
        index: Int,
        reading: ReceiptReading,
    ) {
        if (index == 0) return saveReading(id, reading)
        val stored = reading.toStored()
        pieceDao.updatePieceReading(id, index, stored.status, stored.text, stored.failureReason)
    }

    override suspend fun setPieceFrame(
        id: Long,
        index: Int,
        frame: PhotoFrame,
    ) {
        if (index == 0) return setPhotoFrame(id, frame)
        val stored = StoredPhotoFrame.write(frame)
        pieceDao.updatePieceFrame(id, index, stored.quarterTurns, stored.crop)
    }

    override suspend fun movePiece(
        id: Long,
        index: Int,
        up: Boolean,
    ) {
        rewritePieces(id) { pieces ->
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
        var removed: String? = null
        rewritePieces(id) { pieces ->
            if (pieces.size < 2 || index !in pieces.indices) {
                pieces
            } else {
                removed = pieces[index].photoFileName
                pieces.filterIndexed { i, _ -> i != index }
            }
        }
        // The rows first: if deleting the file fails, no piece points to a missing photo.
        removed?.let { photos.delete(it) }
    }

    /** Writes the pieces of a receipt again in the order [change] gives, in one transaction. */
    private suspend fun rewritePieces(
        id: Long,
        change: (List<PieceContent>) -> List<PieceContent>,
    ) {
        inTransaction tx@{
            val row = dao.get(id) ?: return@tx
            val pieces = listOf(row.firstPiece()) + pieceDao.getPieces(id).map { it.content() }
            val changed = change(pieces)
            if (changed != pieces && changed.isNotEmpty()) {
                pieceDao.updateReceipt(row.withFirstPiece(changed.first()))
                pieceDao.deletePieces(id)
                pieceDao.insertPieces(changed.drop(1).mapIndexed { i, piece -> piece.toPieceRow(id, i + 1) })
            }
        }
    }

    /**
     * A long receipt becomes a receipt in one piece, as one never photographed in pieces: its pieces go and the
     * receipt keeps their text joined (Alessio, after v0.6.0).
     */
    override suspend fun deletePhoto(id: Long) {
        var fileNames = emptyList<String>()
        // Forget the photos first: if deleting a file fails, the receipt is still consistent.
        inTransaction tx@{
            val row = dao.get(id) ?: return@tx
            val pieces = pieceDao.getPieces(id)
            fileNames = listOfNotNull(row.photoFileName) + pieces.mapNotNull { it.photoFileName }
            dao.clearPhoto(id)
            if (pieces.isNotEmpty()) {
                row.joinedText(pieces)?.let { text -> dao.updateReading(id, ReadingStatus.READ.name, text, null) }
                pieceDao.deletePieces(id)
            }
        }
        fileNames.forEach { photos.delete(it) }
    }

    override suspend fun deleteReceipt(id: Long) {
        var fileNames = emptyList<String>()
        // Names and rows together, so that a piece added meanwhile cannot keep its photo with no receipt. The row
        // goes first (its pieces go with it): if deleting a file fails, nothing points to a missing photo.
        inTransaction {
            fileNames = photoFilesOf(id)
            dao.delete(id)
        }
        fileNames.forEach { photos.delete(it) }
    }

    private suspend fun photoFilesOf(id: Long): List<String> =
        listOfNotNull(dao.get(id)?.photoFileName) + pieceDao.getPieces(id).mapNotNull { it.photoFileName }

    override suspend fun cleanUpPhotos() {
        photos.deleteInterruptedCopies(nowEpochMs())
    }
}
