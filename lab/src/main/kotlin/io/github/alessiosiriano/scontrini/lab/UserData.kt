package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryChoice
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductRule

/** One of the user's categories, as in the receipts app. */
data class UserCategory(
    val id: Long,
    val name: String,
)

/** A product line of one of the user's receipts, with what the user chose on it (null: left to the app). */
data class RealLine(
    val printed: String,
    val store: String?,
    val ownName: String?,
    val ownCategoryId: Long?,
)

/**
 * What the lab reads from the user's backup file: never sent anywhere, only kept in memory while the app is open.
 */
data class UserData(
    /** In the user's order. */
    val categories: List<UserCategory>,
    /** Which category each built-in dictionary category fills. */
    val defaults: Map<DefaultCategory, Long>,
    val rules: List<ProductRule>,
    val lines: List<RealLine>,
) {
    private val byId = categories.associateBy { it.id }

    fun category(id: Long?): UserCategory? = id?.let(byId::get)

    /** The category the receipts app shows for [choice], or null for "Da assegnare". */
    fun categoryOf(choice: CategoryChoice): UserCategory? =
        when (choice) {
            is CategoryChoice.Learned -> byId[choice.categoryId]
            is CategoryChoice.FromHistory -> byId[choice.categoryId]
            is CategoryChoice.OfStore -> byId[choice.categoryId]
            is CategoryChoice.Suggested -> defaults[choice.category]?.let(byId::get)
            CategoryChoice.Unassigned -> null
        }
}
