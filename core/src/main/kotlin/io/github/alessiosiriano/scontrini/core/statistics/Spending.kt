package io.github.alessiosiriano.scontrini.core.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate

/** One saved receipt as the statistics see it: built by the app from the receipt with the user's corrections. */
data class SpendingReceipt(
    val id: Long,
    /** Purchase date, or the day the receipt was saved when the date could not be read. */
    val date: LocalDate,
    /** Store name, or null when it was not recognised. */
    val store: String?,
    /** What was paid: the total, or what the items add up to when the total is unknown; null if neither is known. */
    val amount: EuroAmount?,
    val items: List<SpendingItem>,
    /** Discounts on the whole receipt (vouchers), as a negative amount. */
    val receiptDiscounts: EuroAmount = EuroAmount.ZERO,
    /** "Da controllare", or a photo whose text could not be read: counted, but shown in the warning. */
    val needsReview: Boolean = false,
)

/** One product line of a receipt. */
data class SpendingItem(
    /** The name shown to the user (corrected or printed). */
    val name: String,
    /** null: "Da assegnare". */
    val category: CategoryRef?,
    /** What was paid after the discounts of the line, or null when the price could not be read. */
    val paid: EuroAmount?,
    /** How many pieces were bought: 1 for a product sold by weight. */
    val pieces: Int = 1,
    /** Weight bought, for a product sold by weight; null for a product sold by the piece. */
    val weightGrams: Int? = null,
    /** Whether a discount of the line lowered [paid]. */
    val discounted: Boolean = false,
    /** A discount was printed under the line but could not be read: [paid] may be too high to compare prices. */
    val unreadableDiscount: Boolean = false,
)

/** A category as it was named when the statistics were computed. */
data class CategoryRef(
    val id: Long,
    val name: String,
)

/** A product of the statistics: lines with the same name, ignoring case, accents and punctuation. */
data class Product(
    /** What identifies the product, see [productKeyOf]. */
    val key: String,
    /** The name shown, as written on the most recent receipt. */
    val name: String,
)

/** One bar of a chart: the amount spent on [key] and how many receipts, lines or pieces it covers. */
data class Bar<K>(
    val key: K,
    val amount: EuroAmount,
    val count: Int,
)

/** One receipt in a list of details, with the amount that matters there (total, or a product's price). */
data class ReceiptEntry(
    val id: Long,
    val date: LocalDate,
    val store: String?,
    val amount: EuroAmount?,
)
