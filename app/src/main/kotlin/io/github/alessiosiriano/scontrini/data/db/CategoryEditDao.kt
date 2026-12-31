package io.github.alessiosiriano.scontrini.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert

/** Changes to the list of categories. Callers run related writes in one transaction. */
@Suppress("TooManyFunctions") // One small query for each step of a change.
@Dao
interface CategoryEditDao {
    @Query("SELECT * FROM category ORDER BY position, id")
    suspend fun categories(): List<CategoryEntity>

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Query("UPDATE category SET name = :name, emoji = :emoji, color = :color WHERE id = :id")
    suspend fun update(
        id: Long,
        name: String,
        emoji: String,
        color: Int,
    )

    @Query("UPDATE category SET position = :position WHERE id = :id")
    suspend fun setPosition(
        id: Long,
        position: Int,
    )

    /** Moves everything that points to category [from] (lines, corrections, dictionary keys) to [to]. */
    @Query("UPDATE receipt_item SET category_id = :to WHERE category_id = :from")
    suspend fun moveItems(
        from: Long,
        to: Long,
    )

    @Query("UPDATE product_rule SET category_id = :to WHERE category_id = :from")
    suspend fun moveRules(
        from: Long,
        to: Long,
    )

    @Query("UPDATE category_default SET category_id = :to WHERE category_id = :from")
    suspend fun moveDefaults(
        from: Long,
        to: Long,
    )

    @Query("UPDATE store_category SET category_id = :to WHERE category_id = :from")
    suspend fun moveStores(
        from: Long,
        to: Long,
    )

    @Upsert
    suspend fun setStoreCategory(choice: StoreCategoryEntity)

    @Query("DELETE FROM store_category WHERE store_key = :storeKey")
    suspend fun clearStoreCategory(storeKey: String)

    @Query("SELECT * FROM category_default")
    suspend fun defaults(): List<CategoryDefaultEntity>

    /** Points the dictionary's guesses for [key] to category [id]. */
    @Query("UPDATE category_default SET category_id = :id WHERE default_key = :key")
    suspend fun setDefault(
        key: String,
        id: Long,
    )

    @Query("DELETE FROM category WHERE id = :id")
    suspend fun delete(id: Long)
}
