package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.receipt.ReceiptHeader
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import io.github.alessiosiriano.scontrini.core.receipt.StoreDirectory
import io.github.alessiosiriano.scontrini.core.receipt.StoreExample
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity

/** The top of the receipt as read. The pieces are not merged first: only the first lines matter here. */
internal fun ReceiptEntity.shopHeader(pieces: List<ReceiptPieceEntity>): ReceiptHeader? =
    (listOf(ocrText) + pieces.map { it.ocrText })
        .filterNotNull()
        .takeIf { it.isNotEmpty() }
        ?.let { ReceiptParser.header(it.joinToString("\n")) }

/**
 * Shop names learned from every saved receipt. Nothing is stored: a name corrected later, or a receipt deleted,
 * changes what is learned. [receipts] come newest first.
 */
internal fun learnedStores(
    receipts: List<ReceiptEntity>,
    pieces: Map<Long, List<ReceiptPieceEntity>>,
): StoreDirectory =
    StoreDirectory.of(
        receipts.mapNotNull { receipt ->
            receipt.shopHeader(pieces[receipt.id].orEmpty())?.let { StoreExample(it, receipt.storeOverride) }
        },
    )
