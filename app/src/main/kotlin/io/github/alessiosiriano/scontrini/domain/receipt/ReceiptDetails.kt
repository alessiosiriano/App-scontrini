package io.github.alessiosiriano.scontrini.domain.receipt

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
    /** The name the user gave this very line, if any: it is kept when the product is renamed elsewhere. */
    val ownName: String? = null,
    /** [name] was found in the catalog of real products, or by the word expander: the user never gave it. */
    val nameSuggested: Boolean = false,
) {
    /**
     * The name statistics group this product by: the user's, or the printed text. A suggested name may change with
     * the catalog (and is not there at all until the catalog is loaded), so it would split or merge products.
     */
    val stableName: String get() = if (nameSuggested) item.description else name
}

enum class CategorySource {
    /** Chosen by the user on this very line. */
    OWN,

    /** Learned from a correction of the same product. */
    LEARNED,

    /** Guessed by the dictionary. */
    SUGGESTED,
}
