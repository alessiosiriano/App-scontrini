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
        clear()
        try {
            check(unpackDatabase(input)) { "scontrini.db" }
            val db = SQLiteDatabase.openDatabase(scratch.path, null, SQLiteDatabase.OPEN_READONLY)
            return db.use { readData(it) }
        } finally {
            clear()
        }
    }

    /** Deletes the copy of the database, also one left by an earlier session that stopped while reading. */
    fun clear() {
        scratch.delete()
        listOf("-journal", "-wal", "-shm").forEach { File(scratch.path + it).delete() }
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
        val receipts = receiptsOf(db)
        val edited =
            db.rows(
                "SELECT receipt_id, printed_text, name, category_id FROM receipt_item ORDER BY receipt_id, position",
            ) {
                val receipt = receipts[it.long("receipt_id")]
                RealLine(
                    printed = it.string("printed_text"),
                    store = receipt?.store,
                    ownName = it.stringOrNull("name"),
                    ownCategoryId = it.longOrNull("category_id")?.takeIf(known::contains),
                )
            }
        // Receipts never edited keep no item rows: the receipts app reads them again from their text every time.
        val read =
            receipts.values.filter { !it.edited }.flatMap { receipt ->
                receipt.items.map { RealLine(it, receipt.store, null, null) }
            }
        return UserData(categories, defaults, rules, edited + read)
    }

    /** What the lab needs of one receipt. */
    private class ReceiptRow(
        val store: String?,
        val edited: Boolean,
        /** Product lines read from the text, as the receipts app shows them when the user never edited them. */
        val items: List<String>,
    )

    /**
     * Every receipt, read from the text of all its pieces joined as the receipts app does. An unreadable receipt
     * text only loses its lines and store, never the whole backup.
     */
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun receiptsOf(db: SQLiteDatabase): Map<Long, ReceiptRow> {
        val pieces =
            db
                .rows("SELECT receipt_id, reading_status, ocr_text FROM receipt_piece ORDER BY receipt_id, position") {
                    it.long("receipt_id") to it.readText()
                }.groupBy({ it.first }, { it.second })
        return db
            .rows("SELECT id, store_override, items_edited, reading_status, ocr_text FROM receipt") { row ->
                val id = row.long("id")
                val text = ReceiptText.joined(row.readText(), pieces[id].orEmpty())
                val parsed =
                    try {
                        text?.let(ReceiptParser::parse)
                    } catch (e: RuntimeException) {
                        null
                    }
                id to
                    ReceiptRow(
                        store = row.stringOrNull("store_override") ?: parsed?.store,
                        edited = row.long("items_edited") != 0L,
                        items = parsed?.items.orEmpty().map { it.description },
                    )
            }.toMap()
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

/** The text of a piece, or null while it is not read. */
private fun Cursor.readText(): String? = stringOrNull("ocr_text")?.takeIf { string("reading_status") == READ }

private const val READ = "READ"
