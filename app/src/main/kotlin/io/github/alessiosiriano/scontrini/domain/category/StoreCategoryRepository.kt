package io.github.alessiosiriano.scontrini.domain.category

import kotlinx.coroutines.flow.Flow

/**
 * The category the user gives to a whole store that sells one kind of thing, such as a greengrocer (scelta di
 * Alessio, 2026-12-31): products not recognised there go to it, on every receipt of the store.
 */
interface StoreCategoryRepository {
    /** Category ids by store, whose name is written as the core `storeKey` does. */
    fun observe(): Flow<Map<String, Long>>

    /** Gives [store] a category, or takes it away when null. A blank name is ignored. */
    suspend fun set(
        store: String,
        categoryId: Long?,
    )
}
