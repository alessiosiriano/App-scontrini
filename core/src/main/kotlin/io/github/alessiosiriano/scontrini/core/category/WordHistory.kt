package io.github.alessiosiriano.scontrini.core.category

/**
 * The categories the user gave products, word by word: after "LAVAZZA" went to breakfast once, a new line with
 * "LAVAZZA" in it is guessed as breakfast too. Only words that always went to the same category count, so a store
 * brand used across many categories teaches nothing once it has, and the store's own name never counts.
 */
internal class WordHistory(
    rules: List<ProductRule>,
) {
    private val categoriesByWord: Map<String, Map<Long, Int>> =
        rules
            .flatMap { rule ->
                val id = rule.categoryId ?: return@flatMap emptyList()
                // The store's own name is on products of every kind ("COOP"): it says nothing about the product.
                val storeWords = rule.store?.let { ProductKey.of(it).words.toSet() } ?: emptySet()
                val words = rule.key.words + rule.name?.let { ProductKey.of(it).words }.orEmpty()
                words.filter { it.length >= MIN_WORD && it !in storeWords }.distinct().map { Triple(it, id, rule.key) }
            }
            // The same product corrected at two stores is still one product.
            .distinct()
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, ids) -> ids.groupingBy { it }.eachCount() }

    /**
     * The category the words of [key] point to, with how sure it is: [Guess.strong] when a word went to that
     * category at least twice and never elsewhere. Null when no word is known or the known words disagree.
     */
    fun guess(key: ProductKey): Guess? {
        val votes = linkedMapOf<Long, Int>()
        var strong = false
        key.words.filter { it.length >= MIN_WORD }.distinct().forEach { word ->
            val single = categoriesByWord[word]?.entries?.singleOrNull() ?: return@forEach
            votes[single.key] = (votes[single.key] ?: 0) + single.value
            if (single.value >= STRONG_COUNT) strong = true
        }
        if (votes.size != 1) return null
        return Guess(votes.keys.single(), strong)
    }

    data class Guess(
        val categoryId: Long,
        val strong: Boolean,
    )

    private companion object {
        /** Shorter words ("GR", "KG", "BIO") are on too many different products. */
        const val MIN_WORD = 4
        const val STRONG_COUNT = 2
    }
}
