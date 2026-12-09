package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductWordTable

/**
 * Counts, for every word of the product names and for every brand, how many products of each category carry it.
 * Words are normalised exactly as the app normalises receipt lines ([ProductKey]), so that they meet.
 */
class WordCounter {
    private val words = HashMap<String, IntArray>()
    private val brands = HashMap<String, IntArray>()

    /** Products counted, by category. */
    val products = IntArray(DefaultCategory.entries.size)

    fun add(
        names: List<String>,
        brandField: String,
        category: DefaultCategory,
    ) {
        val productWords = names.flatMap { wordsOf(it) }.toSet()
        val productBrands =
            brandField
                .split(',')
                .map { ProductKey.of(withoutNumbers(it)).value }
                .filter { it.length >= ProductWordTable.MIN_WORD }
                .toSet()
        if (productWords.isEmpty() && productBrands.isEmpty()) return
        products[category.ordinal]++
        productWords.forEach { count(words, it, category) }
        productBrands.forEach { count(brands, it, category) }
    }

    /**
     * Lines of the table: words and brands seen on enough products, most of them in one category. Words shared by
     * many categories are left out: the app could not use them, and the table stays small.
     */
    fun tableLines(): List<String> = linesOf(words, "") + linesOf(brands, "~")

    /** The most frequent kept words of [category], for the report. */
    fun topWords(
        category: DefaultCategory,
        limit: Int,
    ): List<Pair<String, Int>> =
        words.entries
            .filter { (_, counts) -> kept(counts) && bestOf(counts) == category.ordinal }
            .map { it.key to counts(it.value) }
            .sortedByDescending { it.second }
            .take(limit)

    private fun linesOf(
        counts: Map<String, IntArray>,
        prefix: String,
    ): List<String> =
        counts.entries
            .filter { kept(it.value) }
            .sortedBy { it.key }
            .map { (text, perCategory) ->
                val best = bestOf(perCategory)
                val key = DefaultCategory.entries[best].key
                "$prefix$text\t$key\t${perCategory[best]}\t${perCategory.sum()}"
            }

    private fun counts(perCategory: IntArray) = perCategory.sum()

    private fun kept(perCategory: IntArray): Boolean {
        val total = perCategory.sum()
        return total >= ProductWordTable.MIN_PRODUCTS && perCategory[bestOf(perCategory)] * 2 >= total
    }

    private fun bestOf(perCategory: IntArray): Int = perCategory.indices.maxBy { perCategory[it] }

    private fun count(
        map: HashMap<String, IntArray>,
        text: String,
        category: DefaultCategory,
    ) {
        map.getOrPut(text) { IntArray(DefaultCategory.entries.size) }[category.ordinal]++
    }

    companion object {
        /**
         * The first words of a product name, those a receipt prints: Italian names start with the product
         * ("Gnocchi di patate"), so later words describe other products ("PATATE" would count as pasta).
         */
        fun wordsOf(name: String): List<String> =
            ProductKey
                .of(withoutNumbers(name))
                .words
                .filter { it.length >= ProductWordTable.MIN_WORD && it !in STOP }
                .take(HEAD_WORDS)

        private const val HEAD_WORDS = 2

        // The app reads digits as letters ("1L" as "IL"): quantities like "500g" would become false words.
        private fun withoutNumbers(text: String): String = text.replace(NUMBERS, " ")

        private val NUMBERS = Regex("\\S*\\d\\S*")

        /** Italian words that name no product. Words on products of many kinds are dropped anyway. */
        private val STOP =
            setOf(
                "ALLA",
                "ALLE",
                "ALLO",
                "AGLI",
                "DELLA",
                "DELLE",
                "DELLO",
                "DEGLI",
                "DALLA",
                "DALLE",
                "NELLA",
                "NELLE",
                "SULLA",
                "CON",
                "SENZA",
                "PER",
                "TRA",
                "FRA",
                "ANCHE",
                "OPPURE",
                "CIRCA",
                "CONF",
                "PEZZI",
            )
    }
}
