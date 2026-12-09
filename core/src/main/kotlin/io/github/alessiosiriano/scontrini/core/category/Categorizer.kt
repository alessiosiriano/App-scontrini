package io.github.alessiosiriano.scontrini.core.category

import io.github.alessiosiriano.scontrini.core.receipt.WeighedRows

/**
 * Decides name and category of a product line: the user's own corrections first, then what the words of the line
 * taught on other products, then the built-in dictionary.
 *
 * A correction is found again on the same text at any store (scelta C1 of the product owner), also when one
 * character is read differently, or a few letters for longer lines (see [SimilarText]). A correction made at the
 * same store wins over one made elsewhere, an exact match wins over a close one, a closer one over a farther one,
 * and the newest wins among equals. Name and category are looked up separately, so fixing only the name of a
 * product keeps its learned category.
 *
 * Products never corrected get a guess: the dictionary, the user's habits, and last the words of real Italian
 * products from the open product databases ([ProductWordTable]).
 */
class Categorizer(
    rules: List<ProductRule>,
    private val productWords: ProductWordTable = ProductWordTable.shipped,
) {
    private val byKey: Map<ProductKey, List<ProductRule>> = rules.groupBy { it.key }
    private val history = WordHistory(rules)

    /** Receipts repeat the same products: each one is compared with every correction only once. */
    private val cache = HashMap<Pair<ProductKey, String?>, Classification>()

    fun classify(
        description: String,
        store: String?,
    ): Classification {
        val key = ProductKey.of(description)
        // Scale rows of a greengrocer (scelta di Alessio): fruit and vegetables, never a learned correction.
        if (WeighedRows.isRowName(description)) {
            return Classification(key, null, CategoryChoice.Suggested(DefaultCategory.FRUIT_VEGETABLES))
        }
        return synchronized(cache) { cache.getOrPut(key to store?.lowercase()) { classifyKey(key, store) } }
    }

    private fun classifyKey(
        key: ProductKey,
        store: String?,
    ): Classification {
        // A line with no letters ("-2,47") says nothing about the product: no correction can match it.
        val candidates = if (key.value.isEmpty()) emptyList() else candidatesFor(key, store)
        val name = candidates.firstNotNullOfOrNull { it.name }
        val learned = candidates.firstNotNullOfOrNull { it.categoryId }
        val category = learned?.let(CategoryChoice::Learned) ?: guessed(key, name)
        return Classification(key, name, category)
    }

    /**
     * A product never corrected: a product word of the dictionary ("BISCOTTI") wins; then the user's habits, when a
     * word always went to the same category at least twice; then a brand of the dictionary ("LAVAZZA"); then a habit
     * seen once; then the words of real products from the open product databases.
     */
    private fun guessed(
        key: ProductKey,
        name: String?,
    ): CategoryChoice {
        // A corrected name is usually clearer than the receipt's abbreviation ("MOZZ.FDL").
        val words = name?.let(ProductKey::of)?.takeIf { it.value.isNotEmpty() } ?: key
        val product = CategoryDictionary.productCategoryOf(words) ?: CategoryDictionary.productCategoryOf(key)
        val habit = history.guess(key)
        val brand = CategoryDictionary.categoryOf(words) ?: CategoryDictionary.categoryOf(key)
        return when {
            product != null -> CategoryChoice.Suggested(product)
            habit != null && habit.strong -> CategoryChoice.FromHistory(habit.categoryId)
            brand != null -> CategoryChoice.Suggested(brand)
            habit != null -> CategoryChoice.FromHistory(habit.categoryId)
            else -> openDatabaseGuess(words, key)?.let(CategoryChoice::Suggested) ?: CategoryChoice.Unassigned
        }
    }

    private fun openDatabaseGuess(
        words: ProductKey,
        key: ProductKey,
    ): DefaultCategory? = productWords.categoryOf(words) ?: if (words != key) productWords.categoryOf(key) else null

    /** Rules that apply to [key], best first. */
    private fun candidatesFor(
        key: ProductKey,
        store: String?,
    ): List<ProductRule> {
        val exact = byKey[key].orEmpty()
        val close =
            byKey
                .filterKeys { it != key }
                .mapNotNull { (other, rules) -> distanceOf(other, key)?.let { it to rules } }
                .sortedBy { it.first }
                .groupBy({ it.first }, { it.second })
                .values
                .flatMap { ranked(it.flatten(), store) }
        return ranked(exact, store) + close
    }

    /** Distance as [SimilarText] counts it, or null when [other] is not the same product read differently. */
    private fun distanceOf(
        other: ProductKey,
        key: ProductKey,
    ): Int? = SimilarText.distance(other, key) ?: if (other.isCloseTo(key)) ONE_MISTAKE else null

    private fun ranked(
        rules: List<ProductRule>,
        store: String?,
    ): List<ProductRule> =
        rules.sortedWith(
            compareByDescending<ProductRule> { store != null && it.store.equals(store, ignoreCase = true) }
                .thenByDescending { it.updatedAtEpochMs },
        )

    private companion object {
        /** [ProductKey.isCloseTo] allows one mistake of any kind: as much as [SimilarText] charges for one. */
        const val ONE_MISTAKE = 4
    }
}

/** Name and category chosen for one product line. */
data class Classification(
    val key: ProductKey,
    /** The name the user gave this product, or `null` to show the receipt's text. */
    val name: String?,
    val category: CategoryChoice,
)

sealed interface CategoryChoice {
    /** Chosen by the user on this product or a matching one. */
    data class Learned(
        val categoryId: Long,
    ) : CategoryChoice

    /** Guessed from the dictionary: the app maps it to the category that holds this default. */
    data class Suggested(
        val category: DefaultCategory,
    ) : CategoryChoice

    /** Guessed from the words of products the user put in a category: shown like a dictionary suggestion. */
    data class FromHistory(
        val categoryId: Long,
    ) : CategoryChoice

    /** Nothing known: shown as "Da assegnare". */
    data object Unassigned : CategoryChoice
}
