package io.github.alessiosiriano.scontrini.core.receipt

/** What the top of a receipt says about the shop. */
data class ReceiptHeader(
    /** Canonical store brand, or `null` if no known brand was found. */
    val store: String?,
    /** VAT number as read: a digit may be wrong. */
    val vatNumber: String?,
    /** The first lines that can be the shop's name, letters only ("PACHINO" for "PACHINO 3"), see [ShopTitle]. */
    val titles: List<String> = emptyList(),
)

/** The name printed at the top of a receipt, for shops that are no known brand and print no VAT number. */
internal object ShopTitle {
    private const val LINES = 4
    private const val MIN_LETTERS = 5

    /** Longer names can have two letters read wrong, the others one. */
    private const val LONG = 9

    /** First words of lines that name no shop: addresses, legal wording, greetings. */
    private val OTHER_LINES =
        setOf("VIA", "VIALE", "PIAZZA", "PIAZZALE", "CORSO", "LARGO", "DOCUMENTO", "SCONTRINO", "TELEFONO", "TEL") +
            setOf("PARTITA", "BENVENUTI", "BENVENUTO", "GRAZIE", "EURO", "CASSA", "OPERATORE")

    /** "00146 ROMA" */
    private val POSTCODE = Regex("""\b\d{5}\b""")

    fun find(header: List<String>): List<String> =
        header
            .take(LINES)
            .filterNot { line -> POSTCODE.containsMatchIn(line) || OcrText.words(line).any { it in OTHER_LINES } }
            .mapNotNull(::keyOf)

    /** The letters of [name], or null when too few to tell one shop from another. */
    fun keyOf(name: String): String? = OcrText.words(name).joinToString("").takeIf { it.length >= MIN_LETTERS }

    fun isClose(
        a: String,
        b: String,
    ): Boolean = OcrText.editDistance(a, b) <= if (minOf(a.length, b.length) >= LONG) 2 else 1
}

/** A saved receipt as an example of which shop has which VAT number. */
data class StoreExample(
    val header: ReceiptHeader,
    /** Store name typed by the user, if any. */
    val typed: String?,
)

/**
 * Shop names by VAT number, learned from the saved receipts: a name typed or read once names every other receipt of
 * the same shop whose name cannot be read. Names typed by the user win over those read.
 *
 * A shop that prints no VAT number is found by the name at the top of its receipts, once the user has typed it: the
 * name typed and the line printed there both lead to it.
 */
data class StoreDirectory(
    private val names: Map<String, String>,
    private val titles: Map<String, String> = emptyMap(),
) {
    /** The shop of [header] by its VAT number, or else by the name printed at the top. */
    fun storeOf(header: ReceiptHeader?): String? =
        storeFor(header?.vatNumber) ?: header?.titles.orEmpty().firstNotNullOfOrNull(::storeTitled)

    private fun storeTitled(title: String): String? =
        titles[title] ?: titles
            .filterKeys { ShopTitle.isClose(it, title) }
            .values
            .distinct()
            .singleOrNull()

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
                titlesOf(examples),
            )

        /** A line printed above shops with different names ("ORTOFRUTTA") names none of them. */
        private fun titlesOf(examples: List<StoreExample>): Map<String, String> =
            examples
                .flatMap { example ->
                    val typed = example.typed ?: return@flatMap emptyList()
                    listOfNotNull(example.header.titles.firstOrNull(), ShopTitle.keyOf(typed)).map { it to typed }
                }.groupBy({ it.first }, { it.second })
                .filterValues { typed -> typed.distinctBy(::storeKey).size == 1 }
                .mapValues { it.value.first() }

        private fun mostFrequent(names: List<String>): String? =
            names
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
    }
}

/** The same for a store name written with other capitals or spaces: what the user chose for a store is kept by it. */
fun storeKey(name: String): String = name.trim().lowercase().replace(Regex("""\s+"""), " ")
