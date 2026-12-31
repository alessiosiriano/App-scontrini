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
 * Products never corrected get a guess: the dictionary, the user's habits, the words of real Italian products from the
 * open product databases ([ProductWordTable]), and last what the catalog of those products and the classifier say
 * about the whole line ([recognize], see [LineRecognizer]; measured on the private yardstick, 2026-12-17). The
 * name found by the catalog or the word expander is offered as [Classification.suggestedName].
 *
 * A store that sells one kind of thing can have a category chosen by the user (scelta di Alessio, 2026-12-31): it is
 * given to what stays unrecognised there, before the classifier's guess, and to scale rows with no name.
 */
class Categorizer(
    rules: List<ProductRule>,
    private val productWords: ProductWordTable = ProductWordTable.shipped,
    /** Catalog and classifier on the printed line; `null` to leave them out. */
    private val recognize: ((String) -> Recognition)? = null,
) {
    private val byKey: Map<ProductKey, List<ProductRule>> = rules.groupBy { it.key }
    private val history = WordHistory(rules)

    /**
     * Receipts repeat the same products: each one is compared with every correction only once. With [recognize] the
     * printed text is part of the key, since the catalog reads dots and digits that [ProductKey] drops.
     */
    private val cache = HashMap<CacheKey, Classification>()

    private data class CacheKey(
        val key: ProductKey,
        val store: String?,
        val printed: String?,
        val storeCategoryId: Long?,
    )

    fun classify(
        description: String,
        store: String?,
        /** The category the user chose for the whole store, if any. */
        storeCategoryId: Long? = null,
    ): Classification {
        val key = ProductKey.of(description)
        val ofStore = storeCategoryId?.let(CategoryChoice::OfStore)
        // Scale rows of a greengrocer (scelta di Alessio): fruit and vegetables, never a learned correction.
        if (WeighedRows.isRowName(description)) {
            return Classification(key, null, ofStore ?: CategoryChoice.Suggested(DefaultCategory.FRUIT_VEGETABLES))
        }
        val cacheKey = CacheKey(key, store?.lowercase(), description.takeIf { recognize != null }, storeCategoryId)
        return synchronized(cache) { cache.getOrPut(cacheKey) { classifyKey(key, store, description, ofStore) } }
    }

    private fun classifyKey(
        key: ProductKey,
        store: String?,
        description: String,
        ofStore: CategoryChoice.OfStore?,
    ): Classification {
        // A line with no letters ("-2,47") says nothing about the product: no correction can match it.
        if (key.value.isEmpty()) return Classification(key, null, ofStore ?: CategoryChoice.Unassigned)
        val candidates = candidatesFor(key, store)
        val name = candidates.firstNotNullOfOrNull { it.name }
        val learned = candidates.firstNotNullOfOrNull { it.categoryId }
        val recognition by lazy { recognize?.invoke(description) }
        val category = learned?.let(CategoryChoice::Learned) ?: guessed(key, name, ofStore) { recognition }
        // Every name found is offered, also when not sure (scelta di Alessio, 2026-12-17): the user corrects it.
        val suggested = if (name == null) recognition?.name else null
        return Classification(key, name, category, suggested)
    }

    /**
     * A product never corrected: a product word of the dictionary ("BISCOTTI") wins; then the user's habits, when a
     * word always went to the same category at least twice; then a brand of the dictionary ("LAVAZZA"); then a habit
     * seen once; then the words of real products from the open product databases; then the catalog; then the
     * store's own category; then the classifier, when sure enough ([LineRecognizer]).
     */
    private fun guessed(
        key: ProductKey,
        name: String?,
        ofStore: CategoryChoice.OfStore?,
        recognized: () -> Recognition?,
    ): CategoryChoice {
        // A corrected name is usually clearer than the receipt's abbreviation ("MOZZ.FDL").
        val words = name?.let(ProductKey::of)?.takeIf { it.value.isNotEmpty() } ?: key
        val product = CategoryDictionary.productCategoryOf(words) ?: CategoryDictionary.productCategoryOf(key)
        val habit = history.guess(key)
        val brand = CategoryDictionary.categoryOf(words) ?: CategoryDictionary.categoryOf(key)
        return when {
            product != null -> {
                CategoryChoice.Suggested(product)
            }

            habit != null && habit.strong -> {
                CategoryChoice.FromHistory(habit.categoryId)
            }

            brand != null -> {
                CategoryChoice.Suggested(brand)
            }

            habit != null -> {
                CategoryChoice.FromHistory(habit.categoryId)
            }

            else -> {
                (openDatabaseGuess(words, key) ?: recognizedAt(ofStore, recognized))?.let(CategoryChoice::Suggested)
                    ?: ofStore
                    ?: CategoryChoice.Unassigned
            }
        }
    }

    /** The classifier says something also about letters read at random: a store with a category knows better. */
    private fun recognizedAt(
        ofStore: CategoryChoice.OfStore?,
        recognized: () -> Recognition?,
    ): DefaultCategory? =
        recognized()?.takeIf { ofStore == null || it.categorySource != CategorySource.CLASSIFIER }?.category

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
    /** For a product the user never named: the name of the real product the catalog found, or the expanded words. */
    val suggestedName: String? = null,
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

    /** What the user chose for everything unrecognised at this store. */
    data class OfStore(
        val categoryId: Long,
    ) : CategoryChoice

    /** Nothing known: shown as "Da assegnare". */
    data object Unassigned : CategoryChoice
}
