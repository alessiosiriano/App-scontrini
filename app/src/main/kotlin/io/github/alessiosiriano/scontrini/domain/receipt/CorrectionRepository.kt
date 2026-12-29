package io.github.alessiosiriano.scontrini.domain.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import java.time.LocalDate

/** The user's corrections to a receipt (schermata di correzione, scelta E1). Every change is saved at once. */
interface CorrectionRepository {
    /**
     * Replaces the item at [position] (or adds one at the end when null) with [edit]. The first correction of a
     * receipt freezes its items: they no longer follow the text. A name or category in [learn] is remembered for
     * the same product on every receipt (scelte C1 e D1).
     */
    suspend fun saveItem(
        id: Long,
        position: Int?,
        edit: ItemEdit,
        learn: LearnedCorrection?,
    )

    /**
     * Renames or moves a product from the statistics (scelta B1, v0.11.0): every one of its [lines] takes the name and
     * category in [learn], also where the user had chosen them by hand on that line, and they are remembered for
     * the same product on future receipts. Prices and the other items are not touched.
     */
    suspend fun saveProduct(
        lines: List<ProductLine>,
        learn: LearnedCorrection,
    )

    /** Deletes the item at [position]. */
    suspend fun deleteItem(
        id: Long,
        position: Int,
    )

    /**
     * Takes away the items there twice where two photos meet, after the user confirmed it: from then on the items are
     * corrected ones. Does nothing when there is no such doubt or the items were already corrected.
     */
    suspend fun removeRepeats(id: Long)

    /** Store, date and total as typed by the user; null brings back the one read from the text. */
    suspend fun saveHeader(
        id: Long,
        store: String?,
        date: LocalDate?,
        total: EuroAmount?,
    )

    /** Forgets the corrected items: they follow the text again. Learned corrections stay. */
    suspend fun resetItems(id: Long)

    /** "Controllato": the receipt is no longer "Da controllare". */
    suspend fun setChecked(
        id: Long,
        checked: Boolean,
    )
}

/** One item as corrected by the user. */
data class ItemEdit(
    /** Price, quantity and discounts; its description is the text printed on the receipt (or typed). */
    val item: ParsedItem,
    /** Name for this line only, or null to show the learned or printed name. */
    val name: String?,
    /** Category of this line only, or null to follow corrections and the dictionary. */
    val categoryId: Long?,
)

/** Where a product appears: the line at [position] of receipt [receiptId], printed as [printedText]. */
data class ProductLine(
    val receiptId: Long,
    val position: Int,
    val printedText: String,
)

/** What to remember for the product: null fields are left as they were. */
data class LearnedCorrection(
    val name: String?,
    val categoryId: Long?,
)
