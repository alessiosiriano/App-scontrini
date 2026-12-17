package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.category.Categorizer
import io.github.alessiosiriano.scontrini.core.category.CategoryChoice
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductRule
import io.github.alessiosiriano.scontrini.core.category.Recognition
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.data.db.CategoryDefaultEntity
import io.github.alessiosiriano.scontrini.data.db.CategoryEntity
import io.github.alessiosiriano.scontrini.data.db.ProductRuleEntity
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine

/** Categories, dictionary links and learned corrections, read together so that every receipt uses the same. */
internal class CategoryContext(
    categories: List<CategoryEntity>,
    defaults: List<CategoryDefaultEntity>,
    rules: List<ProductRuleEntity>,
    /** Catalog and classifier on the printed line ([ProductRecognition]), `null` while they are not loaded. */
    recognize: ((String) -> Recognition)? = null,
) {
    val categories: List<Category> = categories.map { Category(it.id, it.name, it.position) }
    private val byId = this.categories.associateBy { it.id }
    private val byDefaultKey = defaults.associate { it.defaultKey to it.categoryId }
    private val categorizer =
        Categorizer(
            rules.map {
                ProductRule(
                    ProductKey.of(it.productKey),
                    it.store,
                    it.name,
                    // A category that no longer exists teaches nothing, so the dictionary can still suggest one.
                    it.categoryId?.takeIf(byId::containsKey),
                    it.updatedAtEpochMs,
                )
            },
            recognize = recognize,
        )

    /** Name and category of one item. A category that no longer exists counts as not chosen. */
    fun line(
        item: ParsedItem,
        store: String?,
        ownName: String?,
        ownCategoryId: Long?,
    ): ReceiptLine {
        val classification = categorizer.classify(item.description, store)
        val own = ownCategoryId?.let(byId::get)
        val learned = (classification.category as? CategoryChoice.Learned)?.let { byId[it.categoryId] }
        val suggested =
            when (val choice = classification.category) {
                is CategoryChoice.Suggested -> byDefaultKey[choice.category.key]?.let(byId::get)
                is CategoryChoice.FromHistory -> byId[choice.categoryId]
                else -> null
            }
        val (category, source) =
            when {
                own != null -> own to CategorySource.OWN
                learned != null -> learned to CategorySource.LEARNED
                suggested != null -> suggested to CategorySource.SUGGESTED
                else -> null to null
            }
        val known = ownName ?: classification.name
        val name = known ?: classification.suggestedName ?: item.description
        return ReceiptLine(
            item,
            name,
            category,
            source,
            ownName,
            nameSuggested =
                known == null && name != item.description,
        )
    }

    companion object {
        val EMPTY = CategoryContext(emptyList(), emptyList(), emptyList())
    }
}
