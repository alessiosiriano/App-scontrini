package io.github.alessiosiriano.scontrini.core.category

/**
 * A correction the user made to a product line, remembered for later receipts. A rule may fix the name, the
 * category or both; a `null` field means the user did not change it.
 */
data class ProductRule(
    val key: ProductKey,
    /** Store where the correction was made (as read by the parser, e.g. "Lidl"), or `null` if unknown. */
    val store: String?,
    val name: String?,
    val categoryId: Long?,
    /** When the correction was last made: the newest rule wins between equally good matches. */
    val updatedAtEpochMs: Long,
)
