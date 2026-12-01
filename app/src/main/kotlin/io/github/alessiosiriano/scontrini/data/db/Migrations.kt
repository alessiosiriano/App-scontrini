package io.github.alessiosiriano.scontrini.data.db

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory

/**
 * Version 1 to 2 (M3): adds categories, learned corrections and the user's corrections to receipts. Nothing is
 * removed or rewritten: existing receipts keep every column and still have their items read from the text.
 */
class Migration1To2(
    private val categoryName: (DefaultCategory) -> String,
) : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        RECEIPT_COLUMNS.forEach { db.execSQL("ALTER TABLE `receipt` ADD COLUMN $it") }
        Schema2.createNewTables(db)
        CategorySeed.insert(db, categoryName)
    }

    private companion object {
        val RECEIPT_COLUMNS =
            listOf(
                "`store_override` TEXT",
                "`date_override` TEXT",
                "`total_override_cents` INTEGER",
                "`items_edited` INTEGER NOT NULL DEFAULT 0",
                "`receipt_discount_cents` INTEGER NOT NULL DEFAULT 0",
                "`checked` INTEGER NOT NULL DEFAULT 0",
            )
    }
}

private const val VERSION_2 = 2
private const val VERSION_3 = 3
private const val VERSION_4 = 4

/**
 * Version 3 to 4: further photos of a long receipt. Only a new table: every receipt keeps its photo and text as the
 * first piece.
 */
object Migration3To4 : Migration(VERSION_3, VERSION_4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `receipt_piece` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`receipt_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, `photo_file_name` TEXT, " +
                "`photo_quarter_turns` INTEGER NOT NULL DEFAULT 0, `photo_crop` TEXT, " +
                "`reading_status` TEXT NOT NULL, `ocr_text` TEXT, `failure_reason` TEXT, " +
                "FOREIGN KEY(`receipt_id`) REFERENCES `receipt`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_receipt_piece_receipt_id` ON `receipt_piece` (`receipt_id`)")
    }
}

/** Version 2 to 3: how the user turned and cropped each photo. Only adds columns; the photos are not touched. */
object Migration2To3 : Migration(VERSION_2, VERSION_3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `receipt` ADD COLUMN `photo_quarter_turns` INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE `receipt` ADD COLUMN `photo_crop` TEXT")
    }
}

/** Tables introduced by version 2, as Room expects them (see app/schemas/.../2.json). */
internal object Schema2 {
    fun createNewTables(db: SupportSQLiteDatabase) {
        STATEMENTS.forEach(db::execSQL)
    }

    private val STATEMENTS =
        listOf(
            "CREATE TABLE IF NOT EXISTS `category` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`name` TEXT NOT NULL, `position` INTEGER NOT NULL)",
            "CREATE TABLE IF NOT EXISTS `category_default` (`default_key` TEXT NOT NULL, " +
                "`category_id` INTEGER NOT NULL, PRIMARY KEY(`default_key`), " +
                "FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )",
            "CREATE INDEX IF NOT EXISTS `index_category_default_category_id` ON `category_default` (`category_id`)",
            "CREATE TABLE IF NOT EXISTS `product_rule` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`product_key` TEXT NOT NULL, `store` TEXT, `name` TEXT, `category_id` INTEGER, " +
                "`updated_at_epoch_ms` INTEGER NOT NULL, " +
                "FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_product_rule_product_key` ON `product_rule` (`product_key`)",
            "CREATE INDEX IF NOT EXISTS `index_product_rule_category_id` ON `product_rule` (`category_id`)",
            "CREATE TABLE IF NOT EXISTS `receipt_item` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`receipt_id` INTEGER NOT NULL, `position` INTEGER NOT NULL, `printed_text` TEXT NOT NULL, " +
                "`name` TEXT, `price_cents` INTEGER, `discount_cents` INTEGER NOT NULL DEFAULT 0, " +
                "`piece_count` INTEGER, `unit_price_cents` INTEGER, `weight_grams` INTEGER, " +
                "`price_per_kg_cents` INTEGER, `category_id` INTEGER, " +
                "FOREIGN KEY(`receipt_id`) REFERENCES `receipt`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`category_id`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE SET NULL )",
            "CREATE INDEX IF NOT EXISTS `index_receipt_item_receipt_id` ON `receipt_item` (`receipt_id`)",
            "CREATE INDEX IF NOT EXISTS `index_receipt_item_category_id` ON `receipt_item` (`category_id`)",
        )
}

/** The starting categories chosen by the product owner, in his order, each filled by its dictionary key. */
internal object CategorySeed {
    fun insert(
        db: SupportSQLiteDatabase,
        categoryName: (DefaultCategory) -> String,
    ) {
        DefaultCategory.entries.forEachIndexed { position, category ->
            // Ids are fixed (position + 1) so that seeding twice can never duplicate a category.
            val id = position + 1L
            db.execSQL(
                "INSERT OR IGNORE INTO `category` (`id`, `name`, `position`) VALUES (?, ?, ?)",
                arrayOf<Any>(id, categoryName(category), position),
            )
            db.execSQL(
                "INSERT OR IGNORE INTO `category_default` (`default_key`, `category_id`) VALUES (?, ?)",
                arrayOf<Any>(category.key, id),
            )
        }
    }
}
