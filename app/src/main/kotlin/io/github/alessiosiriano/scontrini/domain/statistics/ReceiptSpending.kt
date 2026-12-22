package io.github.alessiosiriano.scontrini.domain.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.statistics.CategoryRef
import io.github.alessiosiriano.scontrini.core.statistics.SpendingItem
import io.github.alessiosiriano.scontrini.core.statistics.SpendingReceipt
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
import java.time.ZoneId

/**
 * A receipt as the statistics count it, with the user's corrections. The date is the one on the receipt, but never
 * later than the day it was saved: a misread year must not move a purchase into the future. Without a readable date
 * the day of saving is used. A receipt whose text could not be read counts as "to check", with no amount.
 */
fun Receipt.toSpending(zone: ZoneId): SpendingReceipt {
    val details = details ?: return SpendingReceipt(id, purchaseDate(zone), null, null, emptyList(), needsReview = true)
    val content = details.content
    return SpendingReceipt(
        id = id,
        date = purchaseDate(zone),
        store = content.store,
        amount = spentAmount(),
        items = details.lines.map { it.toSpendingItem() },
        receiptDiscounts = content.receiptDiscounts.fold(EuroAmount.ZERO, EuroAmount::plus),
        needsReview = details.needsReview,
    )
}

/** What a receipt counts for: its total or, when that was not read, the sum of its items. */
fun Receipt.spentAmount(): EuroAmount? {
    val content = details?.content ?: return null
    return content.total ?: content.itemsSum.takeIf { content.items.isNotEmpty() }
}

private fun ReceiptLine.toSpendingItem(): SpendingItem =
    SpendingItem(
        // The name the user sees on the receipt, suggested or not (scelta A1, v0.11.0): the same product bought at
        // different stores is counted once. A suggested name can change with an update of the catalog; the totals
        // never do, and a name the user gives stays fixed.
        name = name,
        category = category?.let { CategoryRef(it.id, it.name) },
        paid = item.paid,
        pieces = (item.quantity as? Quantity.Pieces)?.count?.takeIf { it > 0 } ?: 1,
        weightGrams = (item.quantity as? Quantity.Weight)?.grams,
        discounted = item.discounts.isNotEmpty(),
        unreadableDiscount = item.unreadableDiscounts > 0,
    )
