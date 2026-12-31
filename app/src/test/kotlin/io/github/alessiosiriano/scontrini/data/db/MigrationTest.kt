package io.github.alessiosiriano.scontrini.data.db

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * Every schema change must keep the user's data: these tests build a database exactly as an older version of the app
 * wrote it, open it with the current code (Room checks that the result matches the current schema) and compare the
 * rows. A failing test here blocks the release.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36])
class MigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fileName = "migration-test.db"
    private val names: (DefaultCategory) -> String = { "Nome ${it.key}" }
    private var opened: ScontriniDatabase? = null

    private val version1Receipts =
        listOf(
            ReceiptEntity(1, 1_700_000_000_000, "a.jpg", "READ", "LATTE 1,29\nTOTALE 1,29", null),
            ReceiptEntity(2, 1_700_000_100_000, null, "FAILED", null, "ENGINE_ERROR"),
            ReceiptEntity(3, 1_700_000_200_000, "c.jpg", "PENDING", null, null),
        )

    @After
    fun tearDown() {
        opened?.close()
        context.deleteDatabase(fileName)
    }

    private fun openCurrent(): ScontriniDatabase =
        ScontriniDatabase.builder(context, fileName, names).build().also { opened = it }

    @Test
    fun `version 1 receipts survive the upgrade to the current version unchanged`() =
        runBlocking {
            createVersion1 { db ->
                version1Receipts.forEach { db.insertVersion1(it) }
            }

            val dao = openCurrent().receiptDao()

            // Same columns as before, and the new ones at their defaults: items still read from the text.
            assertEquals(version1Receipts.reversed(), dao.observeAll().first())
        }

    @Test
    fun `the upgrade creates the starting categories in order`() =
        runBlocking {
            createVersion1 { }

            assertStartingCategories(openCurrent())
        }

    @Test
    fun `a new install creates the starting categories`() =
        runBlocking {
            assertStartingCategories(openCurrent())
        }

    private suspend fun assertStartingCategories(database: ScontriniDatabase) {
        val categories = database.categoryDao().observeCategories().first()
        assertEquals(DefaultCategory.entries.map { "Nome ${it.key}" }, categories.map { it.name })
        assertEquals(DefaultCategory.entries.indices.toList(), categories.map { it.position })
        val defaults =
            database
                .categoryDao()
                .observeDefaults()
                .first()
                .associate { it.defaultKey to it.categoryId }
        DefaultCategory.entries.forEachIndexed { index, category ->
            assertEquals(categories[index].id, defaults[category.key], "Dictionary key ${category.key}")
        }
    }

    @Test
    fun `a copy of the old database is kept before the upgrade`() {
        createVersion1 { db -> db.insertVersion1(version1Receipts.first()) }
        val copies = File(context.cacheDir, "copies-test").apply { deleteRecursively() }
        val databaseFile = context.getDatabasePath(fileName)

        CopyBeforeUpgrade(databaseFile, copies, ScontriniDatabase.VERSION).ensureCopied()

        val copy = File(copies, "migration-test-v1.db")
        assertTrue(copy.exists())
        SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            assertEquals(1, db.version)
            db.rawQuery("SELECT COUNT(*) FROM receipt", null).use { cursor ->
                cursor.moveToFirst()
                assertEquals(1, cursor.getInt(0))
            }
        }
    }

    @Test
    fun `the app's own database keeps a copy and then upgrades`() =
        runBlocking {
            createVersion1 { db -> version1Receipts.forEach { db.insertVersion1(it) } }
            val copies = File(context.cacheDir, "copies-app-test").apply { deleteRecursively() }

            val database = ScontriniDatabase.builderWithCopy(context, fileName, copies, names).build()
            opened = database

            assertEquals(
                3,
                database
                    .receiptDao()
                    .observeAll()
                    .first()
                    .size,
            )
            val copy = File(copies, "migration-test-v1.db")
            assertTrue(copy.exists())
            SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                assertEquals(1, db.version)
            }
        }

    @Test
    fun `no copy is made for a new install or a database already up to date`() {
        val copies = File(context.cacheDir, "copies-test").apply { deleteRecursively() }
        val databaseFile = context.getDatabasePath(fileName)

        CopyBeforeUpgrade(databaseFile, copies, ScontriniDatabase.VERSION).ensureCopied()
        openCurrent().openHelper.writableDatabase
        opened?.close()
        opened = null
        CopyBeforeUpgrade(databaseFile, copies, ScontriniDatabase.VERSION).ensureCopied()

        assertFalse(copies.exists() && copies.list().orEmpty().isNotEmpty())
    }

    @Test
    fun `a database whose version is still only in the journal is copied once`() {
        val folder = File(context.cacheDir, "journal-test").apply { deleteRecursively() }
        val databaseFile = File(folder, "scontrini.db")
        folder.mkdirs()
        // Header with version 0: the version written by Room is still in the journal, not yet written back.
        databaseFile.writeBytes(ByteArray(4096))
        File(databaseFile.path + "-wal").writeBytes(byteArrayOf(1, 2, 3))
        val copies = File(folder, "copies")

        CopyBeforeUpgrade(databaseFile, copies, ScontriniDatabase.VERSION).ensureCopied()
        val copy = File(copies, "scontrini-before-v${ScontriniDatabase.VERSION}.db")
        assertTrue(copy.isFile)
        assertTrue(File(copy.path + "-wal").isFile)

        // A later start (the journal now holds the new version) keeps the first copy.
        File(databaseFile.path + "-wal").writeBytes(byteArrayOf(9))
        CopyBeforeUpgrade(databaseFile, copies, ScontriniDatabase.VERSION).ensureCopied()
        assertEquals(listOf<Byte>(1, 2, 3), File(copy.path + "-wal").readBytes().toList())
    }

    @Test
    fun `version 2 receipts and corrections survive the upgrade to version 3`() =
        runBlocking {
            createVersion2 { db ->
                val values =
                    ContentValues().apply {
                        put("id", 5L)
                        put("created_at_epoch_ms", 1_700_000_000_000)
                        put("photo_file_name", "p")
                        put("reading_status", "READ")
                        put("ocr_text", "PANE 1,00")
                        put("store_override", "Lidl")
                        put("total_override_cents", 100L)
                        put("checked", 1)
                    }
                db.insert("receipt", SQLiteDatabase.CONFLICT_ABORT, values)
            }

            val row = openCurrent().receiptDao().get(5)

            assertEquals(
                ReceiptEntity(
                    id = 5,
                    createdAtEpochMs = 1_700_000_000_000,
                    photoFileName = "p",
                    readingStatus = "READ",
                    ocrText = "PANE 1,00",
                    failureReason = null,
                    storeOverride = "Lidl",
                    totalOverrideCents = 100,
                    checked = true,
                    photoQuarterTurns = 0,
                    photoCrop = null,
                ),
                row,
            )
        }

    @Test
    fun `version 3 receipts keep photo, frame and text as their first piece in version 4`() =
        runBlocking {
            createVersion3 { db ->
                val values =
                    ContentValues().apply {
                        put("id", 7L)
                        put("created_at_epoch_ms", 1_700_000_000_000)
                        put("photo_file_name", "q")
                        put("reading_status", "READ")
                        put("ocr_text", "LATTE 1,29")
                        put("photo_quarter_turns", 1)
                        put("photo_crop", "0.1,0.2,0.9,0.8")
                    }
                db.insert("receipt", SQLiteDatabase.CONFLICT_ABORT, values)
            }

            val database = openCurrent()
            val row = database.receiptDao().get(7)

            assertEquals(
                ReceiptEntity(
                    id = 7,
                    createdAtEpochMs = 1_700_000_000_000,
                    photoFileName = "q",
                    readingStatus = "READ",
                    ocrText = "LATTE 1,29",
                    failureReason = null,
                    photoQuarterTurns = 1,
                    photoCrop = "0.1,0.2,0.9,0.8",
                ),
                row,
            )
            assertTrue(database.receiptPieceDao().getPieces(7).isEmpty())
        }

    @Test
    fun `version 4 categories keep names and order and get their look in version 5`() =
        runBlocking {
            createVersion4 { db ->
                db.execSQL("UPDATE category SET name = 'Macelleria', position = 20 WHERE id = 2")
                db.execSQL("INSERT INTO category (id, name, position) VALUES (30, 'Bimbi', 15)")
                db.execSQL(
                    "INSERT INTO product_rule (product_key, name, category_id, updated_at_epoch_ms) " +
                        "VALUES ('PANNOLINI', 'Pannolini', 30, 1)",
                )
            }

            val database = openCurrent()
            val rows = database.categoryDao().observeCategories().first()

            assertEquals(DefaultCategory.entries.size + 1, rows.size)
            assertEquals(listOf("Bimbi", "Macelleria"), rows.takeLast(2).map { it.name })
            assertEquals(CategoryStyle.of(DefaultCategory.entries[1]), rows.last().toCategory().style)
            val first = rows.first().toCategory()
            assertEquals("Nome ${DefaultCategory.entries.first().key}", first.name)
            assertEquals(CategoryStyle.of(DefaultCategory.entries.first()), first.style)
            // One of the user's own has no look saved: the app picks a fixed one.
            val own = rows.first { it.name == "Bimbi" }
            assertNull(own.emoji)
            assertEquals(CategoryStyle.fallback(30), own.toCategory().style)
            assertEquals(1, countRows(database, "product_rule WHERE category_id = 30"))
        }

    @Test
    fun `starting categories deleted, merged or created again get the right look in version 5`() =
        runBlocking {
            val (kept, merged, recreated) = DefaultCategory.entries.take(3)
            createVersion4 { db ->
                // The second was deleted into the first; the third was deleted and created again with another id.
                db.execSQL("UPDATE category_default SET category_id = 1 WHERE default_key = '${merged.key}'")
                db.execSQL("DELETE FROM category WHERE id = 2")
                db.execSQL("INSERT INTO category (id, name, position) VALUES (40, 'Di nuovo', 40)")
                db.execSQL("UPDATE category_default SET category_id = 40 WHERE default_key = '${recreated.key}'")
                db.execSQL("DELETE FROM category WHERE id = 3")
            }

            val styles =
                openCurrent()
                    .categoryDao()
                    .observeCategories()
                    .first()
                    .associate { it.id to it.toCategory().style }

            assertEquals(CategoryStyle.of(kept), styles[1])
            assertEquals(CategoryStyle.of(recreated), styles[40])
        }

    @Test
    fun `a new install gives the starting categories their look`() =
        runBlocking {
            val styles =
                openCurrent()
                    .categoryDao()
                    .observeCategories()
                    .first()
                    .map { it.toCategory().style }

            assertEquals(DefaultCategory.entries.map { CategoryStyle.of(it) }, styles)
        }

    @Test
    fun `version 5 categories survive version 6, which adds an empty table of store categories`() =
        runBlocking {
            createVersion5 { db ->
                db.execSQL("UPDATE category SET name = 'Macelleria', emoji = 'X', color = 7 WHERE id = 2")
                db.insertVersion1(version1Receipts.first())
            }

            val database = openCurrent()

            assertEquals(listOf(version1Receipts.first()), database.receiptDao().observeAll().first())
            val rows = database.categoryDao().observeCategories().first()
            assertEquals(DefaultCategory.entries.size, rows.size)
            assertEquals(CategoryEntity(2, "Macelleria", 1, "X", 7), rows.first { it.id == 2L })
            assertEquals(0, countRows(database, "store_category"))
            database.categoryEditDao().setStoreCategory(StoreCategoryEntity("pachino", 2))
            assertEquals(1, countRows(database, "store_category WHERE category_id = 2"))
        }

    private fun countRows(
        database: ScontriniDatabase,
        from: String,
    ): Int =
        database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM $from").use { cursor ->
            cursor.moveToFirst()
            cursor.getInt(0)
        }

    /** Version 5 exactly as v0.13.0 to v0.13.3 left it: version 4 converted by the tested 4 to 5 migration. */
    private fun createVersion5(fill: (SupportSQLiteDatabase) -> Unit) {
        createVersion4 { db ->
            Migration4To5.migrate(db)
            db.execSQL("UPDATE room_master_table SET identity_hash = 'e126a2d56bd988480fef0ffc26eec9ce' WHERE id = 42")
            db.version = 5
            fill(db)
        }
    }

    /** Version 4 exactly as v0.6.0 to v0.12.0 left it: version 3 converted by the tested 3 to 4 migration. */
    private fun createVersion4(fill: (SupportSQLiteDatabase) -> Unit) {
        createVersion3 { db ->
            Migration3To4.migrate(db)
            db.execSQL("UPDATE room_master_table SET identity_hash = 'f0c21a658b2f289699c2c22ce3a40e44' WHERE id = 42")
            db.version = 4
            fill(db)
        }
    }

    /** Version 3 exactly as v0.4.1 to v0.5.1 left it: version 2 converted by the tested 2 to 3 migration. */
    private fun createVersion3(fill: (SupportSQLiteDatabase) -> Unit) {
        createVersion2 { db ->
            Migration2To3.migrate(db)
            db.execSQL("UPDATE room_master_table SET identity_hash = 'a136db3155c25b7735accdf9220f35d6' WHERE id = 42")
            db.version = 3
            fill(db)
        }
    }

    /** Version 2 exactly as v0.4.0 left it: version 1 converted by the tested 1 to 2 migration. */
    private fun createVersion2(fill: (SupportSQLiteDatabase) -> Unit) {
        createVersion1 { db ->
            Migration1To2(names).migrate(db)
            db.execSQL("UPDATE room_master_table SET identity_hash = '460fd71d8e28dafdaa9887a1d1581b97' WHERE id = 42")
            db.version = 2
            fill(db)
        }
    }

    /** Writes a database the way version 1 of the app (v0.1.0 to v0.3.2) created it: see app/schemas/.../1.json. */
    private fun createVersion1(fill: (SupportSQLiteDatabase) -> Unit) {
        val configuration =
            SupportSQLiteOpenHelper.Configuration
                .builder(context)
                .name(fileName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                "CREATE TABLE IF NOT EXISTS `receipt` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT " +
                                    "NULL, `created_at_epoch_ms` INTEGER NOT NULL, `photo_file_name` TEXT, " +
                                    "`reading_status` TEXT NOT NULL, `ocr_text` TEXT, `failure_reason` TEXT)",
                            )
                            db.execSQL(
                                "CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY," +
                                    "identity_hash TEXT)",
                            )
                            db.execSQL(
                                "INSERT OR REPLACE INTO room_master_table (id,identity_hash) " +
                                    "VALUES(42, 'e4e17dbf8b649064d9c730e818dd58b9')",
                            )
                        }

                        override fun onUpgrade(
                            db: SupportSQLiteDatabase,
                            oldVersion: Int,
                            newVersion: Int,
                        ) = error("Not used")
                    },
                ).build()
        FrameworkSQLiteOpenHelperFactory().create(configuration).use { helper ->
            fill(helper.writableDatabase)
        }
    }

    /** Inserts only the columns that existed in version 1. */
    private fun SupportSQLiteDatabase.insertVersion1(receipt: ReceiptEntity) {
        val values =
            ContentValues().apply {
                put("id", receipt.id)
                put("created_at_epoch_ms", receipt.createdAtEpochMs)
                put("photo_file_name", receipt.photoFileName)
                put("reading_status", receipt.readingStatus)
                put("ocr_text", receipt.ocrText)
                put("failure_reason", receipt.failureReason)
            }
        insert("receipt", SQLiteDatabase.CONFLICT_ABORT, values)
    }
}
