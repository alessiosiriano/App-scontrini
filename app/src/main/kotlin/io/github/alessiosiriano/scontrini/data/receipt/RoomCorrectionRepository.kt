package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import io.github.alessiosiriano.scontrini.core.receipt.StoreDirectory
import io.github.alessiosiriano.scontrini.data.db.CategoryDao
import io.github.alessiosiriano.scontrini.data.db.CorrectionDao
import io.github.alessiosiriano.scontrini.data.db.ProductRuleEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptItemEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceDao
import io.github.alessiosiriano.scontrini.domain.receipt.CorrectionRepository
import io.github.alessiosiriano.scontrini.domain.receipt.ItemEdit
import io.github.alessiosiriano.scontrini.domain.receipt.LearnedCorrection
import io.github.alessiosiriano.scontrini.domain.receipt.ProductLine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.time.LocalDate

class RoomCorrectionRepository(
    private val dao: CorrectionDao,
    /** A long receipt's items come from the text of all its pieces, as shown on screen. */
    private val pieceDao: ReceiptPieceDao,
    private val categoryDao: CategoryDao,
    private val ioDispatcher: CoroutineDispatcher,
    /** Runs a block in one database transaction: a correction is saved completely or not at all. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit,
    private val nowEpochMs: () -> Long = System::currentTimeMillis,
) : CorrectionRepository {
    override suspend fun saveItem(
        id: Long,
        position: Int?,
        edit: ItemEdit,
        learn: LearnedCorrection?,
    ) = withContext(ioDispatcher) {
        inTransaction tx@{
            val receipt = dao.receipt(id) ?: return@tx
            val items = frozenItems(receipt)
            val existing = position?.let { items.getOrNull(it) }
            if (position != null && existing == null) return@tx
            val row = edit.toEntity(id, existing?.id ?: 0, position ?: items.size)
            if (existing == null) dao.insertItems(listOf(row)) else dao.updateItem(row)
            if (learn != null) {
                remember(
                    receipt.storeOverride ?: automaticStore(receipt, LearnedStores()),
                    edit.item.description,
                    learn,
                )
            }
        }
    }

    override suspend fun saveProduct(
        lines: List<ProductLine>,
        learn: LearnedCorrection,
    ) = withContext(ioDispatcher) {
        if (learn.name == null && learn.categoryId == null) return@withContext
        inTransaction {
            val stores = LearnedStores()
            lines.groupBy { it.receiptId }.forEach { (receiptId, onReceipt) ->
                val receipt = dao.receipt(receiptId) ?: return@forEach
                val store = receipt.storeOverride ?: automaticStore(receipt, stores)
                onReceipt.map { it.printedText }.distinct().forEach { remember(store, it, learn) }
                // A line without letters (a weighed row) cannot be learned: it keeps the choice as its own.
                val unnamed = onReceipt.filter { ProductKey.of(it.printedText).value.isEmpty() }
                if (unnamed.isNotEmpty()) frozenItems(receipt)
                // Otherwise the lines follow the learned rule; corrected lines may hold their own choice.
                if (receipt.itemsEdited ||
                    unnamed.isNotEmpty()
                ) {
                    dao.overrideOwnChoices(receiptId, onReceipt, learn, unnamed)
                }
            }
        }
    }

    override suspend fun deleteItem(
        id: Long,
        position: Int,
    ) = withContext(ioDispatcher) {
        inTransaction tx@{
            val receipt = dao.receipt(id) ?: return@tx
            val items = frozenItems(receipt)
            val removed = items.getOrNull(position) ?: return@tx
            dao.deleteItem(removed.id)
            // Keep positions contiguous, so that the screen's indexes always match the stored rows.
            items.drop(position + 1).forEach { dao.updateItem(it.copy(position = it.position - 1)) }
        }
    }

    override suspend fun removeRepeats(id: Long) =
        withContext(ioDispatcher) {
            inTransaction tx@{
                val receipt = dao.receipt(id)?.takeIf { !it.itemsEdited } ?: return@tx
                val text = receipt.toReceipt(pieceDao.getPieces(id)) { it }.textWithoutRepeats ?: return@tx
                dao.freeze(receipt, ReceiptParser.parse(text.joinToString("\n")))
            }
        }

    override suspend fun saveHeader(
        id: Long,
        store: String?,
        date: LocalDate?,
        total: EuroAmount?,
    ) = withContext(ioDispatcher) {
        inTransaction tx@{
            val receipt = dao.receipt(id) ?: return@tx
            // The dialog also returns a name it only showed: that one stays automatic, so that it can still improve.
            val shown = if (receipt.storeOverride == null) automaticStore(receipt, LearnedStores()) else null
            val typed = store?.trim()?.ifEmpty { null }?.takeIf { it != shown }
            dao.updateHeader(id, typed, date?.toString(), total?.cents)
        }
    }

    /** The store shown when the user typed none: read from the text, or learned from the other receipts. */
    private suspend fun automaticStore(
        receipt: ReceiptEntity,
        stores: LearnedStores,
    ): String? {
        val pieces = pieceDao.getPieces(receipt.id)
        return receipt.joinedText(pieces)?.let { ReceiptParser.parse(it).store }
            ?: receipt.shopHeader(pieces)?.vatNumber?.let { stores.get().storeFor(it) }
    }

    /** The stores learned from every receipt, read at most once for each correction and only if needed. */
    private inner class LearnedStores {
        private var stores: StoreDirectory? = null

        suspend fun get(): StoreDirectory =
            stores ?: learnedStores(dao.receipts(), pieceDao.getAllPieces().groupBy { it.receiptId })
                .also { stores = it }
    }

    override suspend fun resetItems(id: Long) =
        withContext(ioDispatcher) {
            inTransaction {
                dao.deleteItems(id)
                dao.markItemsFromText(id)
            }
        }

    override suspend fun setChecked(
        id: Long,
        checked: Boolean,
    ) = withContext(ioDispatcher) {
        dao.updateChecked(id, checked)
    }

    /**
     * The stored items of [receipt], first copying them from the text if it was never corrected. Must run inside
     * a transaction. Positions are renumbered from 0.
     */
    private suspend fun frozenItems(receipt: ReceiptEntity): List<ReceiptItemEntity> {
        if (!receipt.itemsEdited) {
            dao.freeze(receipt, receipt.joinedText(pieceDao.getPieces(receipt.id))?.let(ReceiptParser::parse))
        }
        return dao.items(receipt.id).mapIndexed { index, item -> item.copy(position = index) }
    }

    /** Creates or updates the correction for this product at this store; fields not in [learn] are kept. */
    private suspend fun remember(
        store: String?,
        printedText: String,
        learn: LearnedCorrection,
    ) {
        val key = ProductKey.of(printedText)
        if (key.value.isEmpty()) return
        val existing = categoryDao.findRule(key.value, store)
        val rule =
            ProductRuleEntity(
                id = existing?.id ?: 0,
                productKey = key.value,
                store = store,
                name = learn.name ?: existing?.name,
                categoryId = learn.categoryId ?: existing?.categoryId,
                updatedAtEpochMs = nowEpochMs(),
            )
        if (existing == null) categoryDao.insertRule(rule) else categoryDao.updateRule(rule)
    }
}

internal fun ItemEdit.toEntity(
    receiptId: Long,
    itemId: Long,
    position: Int,
): ReceiptItemEntity {
    val quantity = item.quantity
    return ReceiptItemEntity(
        id = itemId,
        receiptId = receiptId,
        position = position,
        printedText = item.description,
        name = name?.trim()?.ifEmpty { null },
        priceCents = item.price?.cents,
        discountCents = item.discounts.sumOf { it.cents },
        pieceCount = (quantity as? Quantity.Pieces)?.count,
        unitPriceCents = (quantity as? Quantity.Pieces)?.unitPrice?.cents,
        weightGrams = (quantity as? Quantity.Weight)?.grams,
        pricePerKgCents = (quantity as? Quantity.Weight)?.pricePerKg?.cents,
        categoryId = categoryId,
    )
}

/**
 * A name or category chosen by hand on one of [lines] would hide the new one: it is replaced. Lines in [always]
 * take it even without a choice of their own.
 */
private suspend fun CorrectionDao.overrideOwnChoices(
    receiptId: Long,
    lines: List<ProductLine>,
    learn: LearnedCorrection,
    always: List<ProductLine>,
) {
    val rows = items(receiptId)
    lines.forEach { line ->
        // The screen counted positions from 0 over the stored rows; a row that no longer matches is left alone.
        val row = rows.getOrNull(line.position)?.takeIf { it.printedText == line.printedText } ?: return@forEach
        val own = line in always
        val updated =
            row.copy(
                name = learn.name?.takeIf { own || row.name != null } ?: row.name,
                categoryId = learn.categoryId?.takeIf { own || row.categoryId != null } ?: row.categoryId,
            )
        if (updated != row) updateItem(updated)
    }
}

/** Stores the items [parsed] from the text of [receipt]: from now on they no longer follow it. */
private suspend fun CorrectionDao.freeze(
    receipt: ReceiptEntity,
    parsed: ParsedReceipt?,
) {
    val rows =
        parsed?.items.orEmpty().mapIndexed { index, item ->
            ItemEdit(item, name = null, categoryId = null).toEntity(receipt.id, 0, index)
        }
    insertItems(rows)
    markItemsEdited(receipt.id, parsed?.receiptDiscounts.orEmpty().sumOf { it.cents })
}
