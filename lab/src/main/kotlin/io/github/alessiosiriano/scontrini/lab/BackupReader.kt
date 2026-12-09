package io.github.alessiosiriano.scontrini.lab

import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductRule
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipInputStream

/**
 * Reads categories, corrections and product lines from a backup file of the receipts app (a zip with the database
 * `scontrini.db`; photos are skipped). The database is copied to [scratch], read without changes and deleted at once:
 * the lab keeps the user's data only in memory. Blocks: call it off the main thread.
 */
class BackupReader(
    private val scratch: File,
) {
    fun read(input: InputStream): UserData {
        scratch.delete()
        try {
            check(unpackDatabase(input)) { "scontrini.db" }
            val db = SQLiteDatabase.openDatabase(scratch.path, null, SQLiteDatabase.OPEN_READONLY)
            return db.use { readData(it) }
        } finally {
            scratch.delete()
            listOf("-journal", "-wal", "-shm").forEach { File(scratch.path + it).delete() }
        }
    }

    private fun unpackDatabase(input: InputStream): Boolean =
        ZipInputStream(input.buffered()).use { zip ->
            val found = generateSequence { zip.nextEntry }.any { !it.isDirectory && it.name == DATABASE }
            if (found) scratch.outputStream().use { out -> copyLimited(zip, out) }
            found
        }

    private fun copyLimited(
        source: InputStream,
        sink: OutputStream,
    ) {
        val buffer = ByteArray(BUFFER)
        var total = 0L
        var read = source.read(buffer)
        while (read >= 0) {
            total += read
            check(total <= MAX_BYTES) { "scontrini.db" }
            sink.write(buffer, 0, read)
            read = source.read(buffer)
        }
    }

    private fun readData(db: SQLiteDatabase): UserData {
        val categories =
            db.rows("SELECT id, name FROM category ORDER BY position, id") {
                UserCategory(it.getLong(0), it.getString(1))
            }
        val known = categories.map { it.id }.toSet()
        val defaults =
            db
                .rows("SELECT default_key, category_id FROM category_default") {
                    DefaultCategory.ofKey(it.getString(0))?.let { key -> key to it.getLong(1) }
                }.filterNotNull()
                .toMap()
        val rules =
            db.rows("SELECT product_key, store, name, category_id, updated_at_epoch_ms FROM product_rule") {
                ProductRule(
                    key = ProductKey.of(it.string("product_key")),
                    store = it.stringOrNull("store"),
                    name = it.stringOrNull("name"),
                    // As in the receipts app: a deleted category teaches nothing.
                    categoryId = it.longOrNull("category_id")?.takeIf(known::contains),
                    updatedAtEpochMs = it.long("updated_at_epoch_ms"),
                )
            }
        val stores = storesOf(db)
        val lines =
            db.rows(
                "SELECT receipt_id, printed_text, name, category_id FROM receipt_item ORDER BY receipt_id, position",
            ) {
                RealLine(
                    printed = it.string("printed_text"),
                    store = stores[it.long("receipt_id")],
                    ownName = it.stringOrNull("name"),
                    ownCategoryId = it.longOrNull("category_id")?.takeIf(known::contains),
                )
            }
        return UserData(categories, defaults, rules, lines)
    }

    /**
     * The store of each receipt: the one the user typed, else the one the parser reads in the receipt's text. An
     * unreadable receipt text only loses its store, never the whole backup.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun storesOf(db: SQLiteDatabase): Map<Long, String> {
        val pieces =
            db
                .rows("SELECT receipt_id, ocr_text FROM receipt_piece WHERE ocr_text IS NOT NULL ORDER BY position") {
                    it.getLong(0) to it.getString(1)
                }.groupBy({ it.first }, { it.second })
        return db
            .rows("SELECT id, store_override, ocr_text FROM receipt") { row ->
                val id = row.getLong(0)
                val text = row.stringOrNull("ocr_text") ?: pieces[id]?.firstOrNull()
                val parsed =
                    text?.let {
                        try {
                            ReceiptParser.parse(it).store
                        } catch (e: RuntimeException) {
                            null
                        }
                    }
                (row.stringOrNull("store_override") ?: parsed)?.let { id to it }
            }.filterNotNull()
            .toMap()
    }

    private fun <T> SQLiteDatabase.rows(
        sql: String,
        read: (Cursor) -> T,
    ): List<T> =
        rawQuery(sql, null).use { cursor ->
            buildList { while (cursor.moveToNext()) add(read(cursor)) }
        }

    private companion object {
        const val DATABASE = "scontrini.db"
        const val BUFFER = 1 shl 16

        /** A database larger than this is not a backup of the receipts app. */
        const val MAX_BYTES = 512L shl 20
    }
}

private fun Cursor.column(name: String): Int = getColumnIndexOrThrow(name)

private fun Cursor.string(name: String): String = getString(column(name))

private fun Cursor.long(name: String): Long = getLong(column(name))

private fun Cursor.stringOrNull(name: String): String? = column(name).let { if (isNull(it)) null else getString(it) }

private fun Cursor.longOrNull(name: String): Long? = column(name).let { if (isNull(it)) null else getLong(it) }
