package io.github.alessiosiriano.scontrini.domain.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.receipt.SumCheck
import io.github.alessiosiriano.scontrini.domain.category.Category

/**
 * What a receipt says once the user's corrections are applied: store, date, total and items read from the text (or
 * as corrected by the user), each item with its name and category.
 */
data class ReceiptDetails(
    val content: ParsedReceipt,
    val lines: List<ReceiptLine>,
    /** True when the user corrected the items: they no longer follow the text. */
    val itemsEdited: Boolean,
    /** True when the user marked the receipt as checked. */
    val checked: Boolean,
    /** Set when some items may be there twice, where two photos meet: what the items add up to without them. */
    val sumWithoutRepeats: EuroAmount? = null,
) {
    val sumCheck: SumCheck get() = content.sumCheck

    /** "Da controllare": the sum does not match and the user has not confirmed the receipt. */
    val needsReview: Boolean get() = !checked && sumCheck != SumCheck.Matches
}

/** One product with the name and category shown to the user. */
data class ReceiptLine(
    val item: ParsedItem,
    /** The user's name for the product, or the text printed on the receipt. */
    val name: String,
    /** null: "Da assegnare". */
    val category: Category?,
    val categorySource: CategorySource?,
    /**
     * The name the user gave this very line, if any: it is kept when the product is renamed from another receipt,
     * but not when it is renamed from the statistics, which change every line of the product.
     */
    val ownName: String? = null,
    /** [name] was found in the catalog of real products, or by the word expander: the user never gave it. */
    val nameSuggested: Boolean = false,
)

enum class CategorySource {
    /** Chosen by the user on this very line. */
    OWN,

    /** Learned from a correction of the same product. */
    LEARNED,

    /** Guessed by the dictionary. */
    SUGGESTED,
}
