package io.github.alessiosiriano.scontrini.data.category

import io.github.alessiosiriano.scontrini.core.receipt.storeKey
import io.github.alessiosiriano.scontrini.data.db.CategoryDao
import io.github.alessiosiriano.scontrini.data.db.CategoryEditDao
import io.github.alessiosiriano.scontrini.data.db.StoreCategoryEntity
import io.github.alessiosiriano.scontrini.domain.category.StoreCategoryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomStoreCategoryRepository(
    private val categoryDao: CategoryDao,
    private val dao: CategoryEditDao,
) : StoreCategoryRepository {
    override fun observe(): Flow<Map<String, Long>> =
        categoryDao.observeStoreCategories().map { rows -> rows.associate { it.storeKey to it.categoryId } }

    override suspend fun set(
        store: String,
        categoryId: Long?,
    ) {
        val key = storeKey(store)
        when {
            key.isEmpty() -> Unit
            categoryId == null -> dao.clearStoreCategory(key)
            else -> dao.setStoreCategory(StoreCategoryEntity(key, categoryId))
        }
    }
}
