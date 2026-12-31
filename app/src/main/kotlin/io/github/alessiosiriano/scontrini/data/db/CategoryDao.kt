package io.github.alessiosiriano.scontrini.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Categories and learned corrections. Writes that change several rows run in one transaction. */
@Dao
interface CategoryDao {
    @Query("SELECT * FROM category ORDER BY position, id")
    fun observeCategories(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM category_default")
    fun observeDefaults(): Flow<List<CategoryDefaultEntity>>

    @Query("SELECT * FROM product_rule")
    fun observeRules(): Flow<List<ProductRuleEntity>>

    @Query("SELECT * FROM store_category")
    fun observeStoreCategories(): Flow<List<StoreCategoryEntity>>

    /** The correction for a product at a store (or at an unknown store when [store] is null). */
    @Query(
        "SELECT * FROM product_rule WHERE product_key = :key AND " +
            "((:store IS NULL AND store IS NULL) OR store = :store) LIMIT 1",
    )
    suspend fun findRule(
        key: String,
        store: String?,
    ): ProductRuleEntity?

    @Insert
    suspend fun insertRule(rule: ProductRuleEntity): Long

    @Update
    suspend fun updateRule(rule: ProductRuleEntity)

    /** Every store's correction for one printed text. */
    @Query("SELECT * FROM product_rule WHERE product_key = :key")
    suspend fun rulesFor(key: String): List<ProductRuleEntity>

    @Query("DELETE FROM product_rule WHERE product_key = :key")
    suspend fun deleteRulesFor(key: String)
}
