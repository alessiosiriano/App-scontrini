package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import io.github.alessiosiriano.scontrini.core.receipt.StoreDirectory
import io.github.alessiosiriano.scontrini.core.receipt.SumCheck
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptItemEntity
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import java.time.LocalDate
import java.time.format.DateTimeParseException

/**
 * Builds a receipt from its rows. Items come from the text unless the user corrected them; store, date and total
 * typed by the user replace those read from the text. A store that cannot be read is looked up in [stores].
 */
internal fun ReceiptEntity.toReceipt(
    items: List<ReceiptItemEntity>,
    context: CategoryContext,
    pieces: List<ReceiptPieceEntity> = emptyList(),
    stores: StoreDirectory = StoreDirectory.EMPTY,
    photoUriOf: (String) -> String,
): Receipt {
    val receipt = toReceipt(pieces, photoUriOf)
    val parsed = receipt.joinedText()?.let(ReceiptParser::parse)
    if (parsed == null && !itemsEdited) return receipt
    val base = parsed ?: ParsedReceipt(null, null, null, null, emptyList())
    val sorted = items.sortedBy { it.position }
    val content =
        base.copy(
            store = storeOverride ?: base.store ?: stores.storeFor(shopHeader(pieces)?.vatNumber),
            date = dateOverride?.toDateOrNull() ?: base.date,
            total = totalOverrideCents?.let(::EuroAmount) ?: base.total,
            items = if (itemsEdited) sorted.map { it.toParsedItem() } else base.items,
            receiptDiscounts =
                if (itemsEdited) {
                    listOf(
                        EuroAmount(receiptDiscountCents),
                    ).filter { it.cents != 0L }
                } else {
                    base.receiptDiscounts
                },
            unreadableReceiptDiscounts = if (itemsEdited) 0 else base.unreadableReceiptDiscounts,
        )
    val lines =
        content.items.mapIndexed { index, item ->
            val own = if (itemsEdited) sorted[index] else null
            context.line(item, content.store, own?.name, own?.categoryId)
        }
    // Asked until the items are corrected or add up. With a total typed by the user it is even more useful.
    val sumWithoutRepeats =
        receipt.textWithoutRepeats
            ?.takeIf { !itemsEdited && content.sumCheck != SumCheck.Matches }
            ?.let { ReceiptParser.parse(it.joinToString("\n")).itemsSum }
    return receipt.copy(details = ReceiptDetails(content, lines, itemsEdited, checked, sumWithoutRepeats))
}

internal fun ReceiptItemEntity.toParsedItem(): ParsedItem {
    val pieces = pieceCount
    val unitPrice = unitPriceCents
    val grams = weightGrams
    val perKg = pricePerKgCents
    val quantity =
        when {
            pieces != null && unitPrice != null -> Quantity.Pieces(pieces, EuroAmount(unitPrice))
            grams != null && perKg != null -> Quantity.Weight(grams, EuroAmount(perKg))
            else -> null
        }
    return ParsedItem(
        description = printedText,
        price = priceCents?.let(::EuroAmount),
        quantity = quantity,
        discounts = listOf(EuroAmount(discountCents)).filter { it.cents != 0L },
    )
}

private fun String.toDateOrNull(): LocalDate? =
    try {
        LocalDate.parse(this)
    } catch (_: DateTimeParseException) {
        null
    }
