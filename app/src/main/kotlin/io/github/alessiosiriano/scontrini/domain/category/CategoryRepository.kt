package io.github.alessiosiriano.scontrini.domain.category

import kotlinx.coroutines.flow.Flow

/** The user's list of categories (scelta A3: editable in the app). */
interface CategoryRepository {
    /** All categories in the user's order, updated whenever one changes. */
    fun observeCategories(): Flow<List<Category>>

    /** Adds a category at the end of the list. Blank names are ignored. */
    suspend fun add(
        name: String,
        style: CategoryStyle,
    )

    /** Changes the name and the look of a category. Blank names are ignored. */
    suspend fun update(
        id: Long,
        name: String,
        style: CategoryStyle,
    )

    /** Moves a category one place up ([offset] -1) or down (+1) in the list. */
    suspend fun move(
        id: Long,
        offset: Int,
    )

    /**
     * Deletes a category and moves to [moveTo] everything in it: products corrected by hand, learned corrections, the
     * dictionary's guesses and the categories of whole stores, so that no product is left without a category.
     */
    suspend fun delete(
        id: Long,
        moveTo: Long,
    )

    /**
     * Gives back the dictionary's guesses to a category that has the name of a starting category, when they point
     * to another category that a deletion merged them into (it then holds more than one): after deleting "Pane,
     * pasta e riso" into "Frutta e verdura" and creating it again, bread goes back to it. A deletion into a category
     * of the user's own cannot be told from a rename on purpose, so it is left alone.
     */
    suspend fun relinkDefaults()
}
