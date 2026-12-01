package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import java.time.LocalTime

/**
 * What [ReceiptParser] could read from the OCR text of one receipt. Every field is optional because a photo can
 * be partly unreadable: the parser never guesses a value it did not find.
 */
data class ParsedReceipt(
    /** Canonical store brand (e.g. "Lidl"), or `null` if no known brand was found in the header. */
    val store: String?,
    val date: LocalDate?,
    val time: LocalTime?,
    /** The amount printed next to TOTALE, or `null` if no total line was readable. */
    val total: EuroAmount?,
    val items: List<ParsedItem>,
    /** Discounts on the whole receipt (vouchers, or discounts larger than the item above), as negative amounts. */
    val receiptDiscounts: List<EuroAmount> = emptyList(),
    /** Discount lines whose amount could not be read. */
    val unreadableReceiptDiscounts: Int = 0,
) {
    /**
     * What the items add up to: what was paid for each item after its discounts, minus discounts on the whole
     * receipt. Unreadable amounts are not counted.
     */
    val itemsSum: EuroAmount
        get() = (items.mapNotNull { it.paid } + receiptDiscounts).fold(EuroAmount.ZERO, EuroAmount::plus)

    /** Prices and discounts printed but not readable: when more than zero the sum cannot be trusted. */
    val unreadableAmounts: Int
        get() = items.count { it.price == null } + items.sumOf { it.unreadableDiscounts } + unreadableReceiptDiscounts

    val sumCheck: SumCheck get() = SumCheck.of(this)
}

/**
 * One purchased product. A discount printed on the line below a product belongs to that product, so [paid] is
 * what was actually spent on it.
 */
data class ParsedItem(
    val description: String,
    /** Price printed on the item line (already multiplied by the quantity), or `null` if unreadable. */
    val price: EuroAmount?,
    val quantity: Quantity? = null,
    /** Discounts printed right after this item, as negative amounts. */
    val discounts: List<EuroAmount> = emptyList(),
    /** Discount lines after this item whose amount could not be read. */
    val unreadableDiscounts: Int = 0,
) {
    val paid: EuroAmount? get() = price?.let { discounts.fold(it, EuroAmount::plus) }
}

/** Quantity details printed on their own line, such as "2 x 1,50" or "0,550 kg x 2,49 €/kg". */
sealed interface Quantity {
    data class Pieces(
        val count: Int,
        val unitPrice: EuroAmount,
    ) : Quantity

    data class Weight(
        val grams: Int,
        val pricePerKg: EuroAmount,
    ) : Quantity
}

/** Whether the items add up to the printed total. */
sealed interface SumCheck {
    /** Every item price was read and they add up to the total. */
    data object Matches : SumCheck

    /** The items do not add up: [difference] is total minus items sum. */
    data class Differs(
        val difference: EuroAmount,
        /** Prices and discounts that could not be read, see [ParsedReceipt.unreadableAmounts]. */
        val unreadableAmounts: Int,
    ) : SumCheck

    data object MissingTotal : SumCheck

    data object NoItems : SumCheck

    companion object {
        fun of(receipt: ParsedReceipt): SumCheck {
            val total = receipt.total
            val unreadable = receipt.unreadableAmounts
            return when {
                receipt.items.isEmpty() -> NoItems
                total == null -> MissingTotal
                unreadable == 0 && receipt.itemsSum == total -> Matches
                else -> Differs(total - receipt.itemsSum, unreadable)
            }
        }
    }
}
