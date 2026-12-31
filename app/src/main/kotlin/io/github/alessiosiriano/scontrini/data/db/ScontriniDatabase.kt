package io.github.alessiosiriano.scontrini.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import java.io.File

/**
 * The app's database. Raising the version requires a migration and its test: destructive migrations are
 * forbidden, because an update must never delete the user's receipts.
 */
@Database(
    entities = [
        ReceiptEntity::class,
        ReceiptItemEntity::class,
        CategoryEntity::class,
        CategoryDefaultEntity::class,
        ProductRuleEntity::class,
        ReceiptPieceEntity::class,
        StoreCategoryEntity::class,
    ],
    version = ScontriniDatabase.VERSION,
    exportSchema = true,
)
abstract class ScontriniDatabase : RoomDatabase() {
    abstract fun receiptDao(): ReceiptDao

    abstract fun receiptPieceDao(): ReceiptPieceDao

    abstract fun categoryDao(): CategoryDao

    abstract fun correctionDao(): CorrectionDao

    abstract fun categoryEditDao(): CategoryEditDao

    companion object {
        const val VERSION = 6
        private const val FILE_NAME = "scontrini.db"

        /**
         * [categoryName] gives the starting categories their names, in the app's language. [beforeOpen] runs once,
         * on a background thread, before the database file is opened (a restore waiting to be applied).
         */
        fun create(
            context: Context,
            categoryName: (DefaultCategory) -> String,
            beforeOpen: () -> Unit = {},
        ): ScontriniDatabase =
            builderWithCopy(
                context,
                FILE_NAME,
                CopyBeforeUpgradeFactory.copiesDirectory(context),
                categoryName,
                beforeOpen,
            ).build()

        /** The app's database file. */
        fun databaseFile(context: Context): File = context.getDatabasePath(FILE_NAME)

        /** As used by the app: an older database is copied to [copiesDirectory] before it is converted. */
        internal fun builderWithCopy(
            context: Context,
            fileName: String,
            copiesDirectory: File,
            categoryName: (DefaultCategory) -> String,
            beforeOpen: () -> Unit = {},
        ): Builder<ScontriniDatabase> {
            val copy = CopyBeforeUpgrade(context.getDatabasePath(fileName), copiesDirectory, VERSION)
            return builder(context, fileName, categoryName)
                .openHelperFactory(CopyBeforeUpgradeFactory(FrameworkSQLiteOpenHelperFactory(), copy, beforeOpen))
        }

        /** Everything but the file and the copy, shared with the migration tests. */
        internal fun builder(
            context: Context,
            fileName: String,
            categoryName: (DefaultCategory) -> String,
        ): Builder<ScontriniDatabase> =
            Room
                .databaseBuilder(context, ScontriniDatabase::class.java, fileName)
                .addMigrations(Migration1To2(categoryName), Migration2To3, Migration3To4, Migration4To5, Migration5To6)
                .addCallback(
                    object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            CategorySeed.insert(db, categoryName)
                            CategorySeed.fillStyles(db)
                        }
                    },
                )
    }
}
