package io.github.alessiosiriano.scontrini.data.category

import io.github.alessiosiriano.scontrini.data.db.CategoryDao
import io.github.alessiosiriano.scontrini.data.db.CategoryEditDao
import io.github.alessiosiriano.scontrini.data.db.ProductRuleEntity
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRule
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRuleRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

class RoomCorrectionRuleRepository(
    private val dao: CategoryDao,
    private val editDao: CategoryEditDao,
    private val ioDispatcher: CoroutineDispatcher,
    /** Runs a block in one database transaction. */
    private val inTransaction: suspend (suspend () -> Unit) -> Unit,
    private val nowEpochMs: () -> Long = System::currentTimeMillis,
) : CorrectionRuleRepository {
    override fun observeRules(): Flow<List<CorrectionRule>> =
        combine(dao.observeRules(), dao.observeCategories()) { rules, categories ->
            val byId = categories.associate { it.id to Category(it.id, it.name, it.position) }
            rules
                .groupBy { it.productKey }
                .mapNotNull { (printed, sameText) -> sameText.toRule(printed, byId) }
                .sortedWith(compareByDescending<CorrectionRule> { it.updatedAtEpochMs }.thenBy { it.printed })
        }.flowOn(ioDispatcher)

    override suspend fun update(
        printed: String,
        name: String?,
        categoryId: Long?,
    ) = withContext(ioDispatcher) {
        inTransaction tx@{
            val rules = dao.rulesFor(printed)
            val cleanName = name?.trim()?.ifEmpty { null }
            // A category deleted meanwhile cannot be remembered: the foreign key would refuse it.
            val category = categoryId?.takeIf { id -> editDao.categories().any { it.id == id } }
            val unchanged = rules.all { it.name == cleanName && it.categoryId == category }
            if (rules.isEmpty() || unchanged) return@tx
            if (cleanName == null && category == null) {
                dao.deleteRulesFor(printed)
            } else {
                val now = nowEpochMs()
                rules.forEach { rule ->
                    dao.updateRule(rule.copy(name = cleanName, categoryId = category, updatedAtEpochMs = now))
                }
            }
        }
    }

    override suspend fun forget(printed: String) =
        withContext(ioDispatcher) {
            dao.deleteRulesFor(printed)
        }
}

/**
 * The corrections of one printed text as one entry: name and category of the most recent correction that has one,
 * as the app applies them. Null when nothing is left to teach (a category deleted and no name).
 */
private fun List<ProductRuleEntity>.toRule(
    printed: String,
    categories: Map<Long, Category>,
): CorrectionRule? {
    val newestFirst = sortedByDescending { it.updatedAtEpochMs }
    val name = newestFirst.firstNotNullOfOrNull { it.name }
    val category = newestFirst.firstNotNullOfOrNull { rule -> rule.categoryId?.let(categories::get) }
    if (name == null && category == null) return null
    return CorrectionRule(
        printed = printed,
        stores = newestFirst.map { it.store }.distinct(),
        name = name,
        category = category,
        updatedAtEpochMs = newestFirst.first().updatedAtEpochMs,
    )
}
