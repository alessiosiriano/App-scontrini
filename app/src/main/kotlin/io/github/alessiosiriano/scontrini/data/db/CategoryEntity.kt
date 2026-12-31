package io.github.alessiosiriano.scontrini.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle

/** A spending category; the user can add, rename, reorder and delete them (schema version 2). */
@Entity(tableName = "category")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    /** Order in lists, from 0. */
    val position: Int,
    /** The emoji shown next to the name (schema version 5), or null: the app picks one. */
    val emoji: String? = null,
    /** The colour as 0xRRGGBB (schema version 5), or null: the app picks one. */
    val color: Int? = null,
) {
    fun toCategory(): Category {
        val fallback = CategoryStyle.fallback(id)
        return Category(id, name, position, CategoryStyle(emoji ?: fallback.emoji, color ?: fallback.color))
    }
}

/**
 * Which category the dictionary fills for each built-in key (DefaultCategory). A category deleted by the user hands
 * its keys to the category its products were moved to, so dictionary guesses follow them.
 */
@Entity(
    tableName = "category_default",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("category_id")],
)
data class CategoryDefaultEntity(
    @PrimaryKey
    @ColumnInfo(name = "default_key")
    val defaultKey: String,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
)

/** A correction to a product, reused on later receipts (core ProductRule). */
@Entity(
    tableName = "product_rule",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("product_key"), Index("category_id")],
)
data class ProductRuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "product_key")
    val productKey: String,
    /** Store where the correction was made, or null when the store was not recognised. */
    val store: String?,
    val name: String?,
    @ColumnInfo(name = "category_id")
    val categoryId: Long?,
    @ColumnInfo(name = "updated_at_epoch_ms")
    val updatedAtEpochMs: Long,
)

/** The category the user chose for a store that sells one kind of thing (schema version 6). */
@Entity(
    tableName = "store_category",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["category_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("category_id")],
)
data class StoreCategoryEntity(
    /** The store's name as the core `storeKey` writes it. */
    @PrimaryKey
    @ColumnInfo(name = "store_key")
    val storeKey: String,
    @ColumnInfo(name = "category_id")
    val categoryId: Long,
)
