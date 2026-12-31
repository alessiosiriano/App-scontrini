package io.github.alessiosiriano.scontrini.data.category

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.data.db.CategoryDao
import io.github.alessiosiriano.scontrini.data.db.CategoryEditDao
import io.github.alessiosiriano.scontrini.data.db.CategoryEntity
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

class RoomCategoryRepository(
    private val categoryDao: CategoryDao,
    private val dao: CategoryEditDao,
    private val ioDispatcher: CoroutineDispatcher,
    /** Runs a block in one database transaction. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit,
    /** The name a starting category had when the app created it. */
    private val defaultName: (DefaultCategory) -> String,
) : CategoryRepository {
    override fun observeCategories(): Flow<List<Category>> =
        categoryDao
            .observeCategories()
            .map { rows -> rows.map { it.toCategory() } }
            .flowOn(ioDispatcher)

    override suspend fun add(
        name: String,
        style: CategoryStyle,
    ) = withContext(ioDispatcher) {
        val clean = name.trim()
        if (clean.isNotEmpty()) {
            inTransaction {
                val last = dao.categories().maxOfOrNull { it.position } ?: -1
                dao.insert(
                    CategoryEntity(name = clean, position = last + 1, emoji = style.emoji, color = style.color),
                )
                relink()
            }
        }
    }

    override suspend fun update(
        id: Long,
        name: String,
        style: CategoryStyle,
    ) = withContext(ioDispatcher) {
        val clean = name.trim()
        if (clean.isNotEmpty()) {
            inTransaction {
                dao.update(id, clean, style.emoji, style.color)
                relink()
            }
        }
    }

    override suspend fun relinkDefaults() = withContext(ioDispatcher) { inTransaction { relink() } }

    /** See [CategoryRepository.relinkDefaults]. Must run inside a transaction. */
    private suspend fun relink() {
        val categories = dao.categories()
        val byId = categories.associateBy { it.id }
        val current = dao.defaults().associate { it.defaultKey to it.categoryId }
        val keysPerCategory = current.values.groupingBy { it }.eachCount()
        DefaultCategory.entries.forEach { default ->
            val name = defaultName(default).trim()
            val linked = current[default.key]?.let(byId::get)
            // Only a link left on another starting category by a deletion moves: a category the user renamed on
            // purpose ("Bevande" to "Acqua e bibite") holds just its own link and keeps it.
            if (linked == null || (keysPerCategory[linked.id] ?: 0) < 2) return@forEach
            if (linked.name.trim().equals(name, ignoreCase = true)) return@forEach
            val named = categories.firstOrNull { it.name.trim().equals(name, ignoreCase = true) }
            if (named != null) dao.setDefault(default.key, named.id)
        }
    }

    override suspend fun move(
        id: Long,
        offset: Int,
    ) = withContext(ioDispatcher) {
        inTransaction {
            val list = dao.categories().toMutableList()
            val from = list.indexOfFirst { it.id == id }
            val to = from + offset
            if (from >= 0 && to in list.indices) {
                list.add(to, list.removeAt(from))
                list.forEachIndexed { position, category -> dao.setPosition(category.id, position) }
            }
        }
    }

    override suspend fun delete(
        id: Long,
        moveTo: Long,
    ) = withContext(ioDispatcher) {
        inTransaction {
            val ids = dao.categories().map { it.id }
            // Never delete without a valid destination: the products must keep a category.
            if (id != moveTo && id in ids && moveTo in ids) {
                dao.moveItems(id, moveTo)
                dao.moveRules(id, moveTo)
                dao.moveDefaults(id, moveTo)
                dao.moveStores(id, moveTo)
                dao.delete(id)
            }
        }
    }
}
