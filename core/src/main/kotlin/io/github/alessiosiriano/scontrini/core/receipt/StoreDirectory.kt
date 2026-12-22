package io.github.alessiosiriano.scontrini.core.receipt

/** What the top of a receipt says about the shop. */
data class ReceiptHeader(
    /** Canonical store brand, or `null` if no known brand was found. */
    val store: String?,
    /** VAT number as read: a digit may be wrong. */
    val vatNumber: String?,
)

/** A saved receipt as an example of which shop has which VAT number. */
data class StoreExample(
    val header: ReceiptHeader,
    /** Store name typed by the user, if any. */
    val typed: String?,
)

/**
 * Shop names by VAT number, learned from the saved receipts: a name typed or read once names every other receipt of
 * the same shop whose name cannot be read. Names typed by the user win over those read.
 */
data class StoreDirectory(
    private val names: Map<String, String>,
) {
    /** The shop with this VAT number; with a misread digit, the only known one that differs by that digit. */
    fun storeFor(vatNumber: String?): String? =
        when {
            vatNumber == null -> null
            VatNumber.isValid(vatNumber) -> names[vatNumber]
            else -> names.filterKeys { differsByOneDigit(it, vatNumber) }.values.singleOrNull()
        }

    private fun differsByOneDigit(
        a: String,
        b: String,
    ): Boolean = a.length == b.length && a.indices.count { a[it] != b[it] } == 1

    companion object {
        val EMPTY = StoreDirectory(emptyMap())

        /** With different names for one number the most frequent wins, then the first of [examples]. */
        fun of(examples: List<StoreExample>): StoreDirectory =
            StoreDirectory(
                examples
                    .mapNotNull { example ->
                        example.header.vatNumber
                            ?.takeIf(VatNumber::isValid)
                            ?.let { it to example }
                    }.groupBy({ it.first }, { it.second })
                    .mapNotNull { (number, same) ->
                        val name =
                            mostFrequent(same.mapNotNull { it.typed })
                                ?: mostFrequent(same.mapNotNull { it.header.store })
                        name?.let { number to it }
                    }.toMap(),
            )

        private fun mostFrequent(names: List<String>): String? =
            names
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
    }
}
