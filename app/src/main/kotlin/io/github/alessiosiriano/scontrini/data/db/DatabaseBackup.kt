package io.github.alessiosiriano.scontrini.data.db

import android.content.Context
import androidx.sqlite.db.SupportSQLiteOpenHelper
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile

/**
 * Before Room converts the database to a newer version, keeps a copy of the files as they were, in the app's
 * private storage (`files/database-copies/`), so that a failed or wrong conversion can never lose the user's
 * receipts. The copy is made only when an older database exists; the latest copy for each old version is kept.
 *
 * The files are copied byte by byte without opening them with SQLite, so nothing can change or delete them first
 * (SQLite deletes a file it considers corrupt). The journal (`-wal`) is copied too when present: SQLite applies it
 * when the copy is opened.
 */
internal class CopyBeforeUpgrade(
    private val databaseFile: File,
    private val copiesDirectory: File,
    private val targetVersion: Int,
) {
    private var done = false

    /** Safe to call many times and from many threads: the work is tried once per process, even if it fails. */
    @Synchronized
    fun ensureCopied() {
        if (done) return
        done = true
        @Suppress("TooGenericExceptionCaught") // Any failure: the conversion goes ahead, see below.
        try {
            val version = if (databaseFile.isFile) storedVersion() else null
            val journal = File(databaseFile.path + WAL_SUFFIX)
            when {
                version == null -> Unit

                version in 1 until targetVersion -> copy("v$version")

                // Version 0 in the file but a journal not yet written back: the real version is in the journal.
                version == 0 && journal.length() > 0 -> copyOnce("before-v$targetVersion")
            }
        } catch (_: Exception) {
            // Not enough space or a storage error: the conversion is tested and runs in a transaction, so it goes
            // ahead rather than leaving the app unable to open.
        }
    }

    /** The schema version SQLite keeps in the file header ("user_version", 4 bytes at offset 60). */
    private fun storedVersion(): Int? =
        RandomAccessFile(databaseFile, "r").use { file ->
            if (file.length() < HEADER_SIZE) {
                null
            } else {
                file.seek(USER_VERSION_OFFSET)
                file.readInt()
            }
        }

    private fun copyOnce(label: String) {
        if (!File(copiesDirectory, copyName(label)).isFile) copy(label)
    }

    private fun copyName(label: String) = "${databaseFile.nameWithoutExtension}-$label.db"

    private fun copy(label: String) {
        copiesDirectory.mkdirs()
        val base = copyName(label)
        val journal = File(databaseFile.path + WAL_SUFFIX)
        copyFile(databaseFile, File(copiesDirectory, base))
        val journalCopy = File(copiesDirectory, base + WAL_SUFFIX)
        if (journal.isFile) copyFile(journal, journalCopy) else journalCopy.delete()
    }

    private fun copyFile(
        source: File,
        target: File,
    ) {
        val partial = File(target.path + ".partial")
        source.inputStream().use { input ->
            FileOutputStream(partial).use { output ->
                input.copyTo(output)
                output.fd.sync()
            }
        }
        target.delete()
        check(partial.renameTo(target)) { "Could not finish the copy of ${source.name}" }
    }

    private companion object {
        const val HEADER_SIZE = 100L
        const val USER_VERSION_OFFSET = 60L
        const val WAL_SUFFIX = "-wal"
    }
}

/**
 * Wraps Room's open helper so that [beforeOpen] (a pending restore) and then [CopyBeforeUpgrade] run before the
 * first connection, off the main thread.
 */
internal class CopyBeforeUpgradeFactory(
    private val delegate: SupportSQLiteOpenHelper.Factory,
    private val copy: CopyBeforeUpgrade,
    private val beforeOpen: () -> Unit = {},
) : SupportSQLiteOpenHelper.Factory {
    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val helper = delegate.create(configuration)
        val prepare = lazy(LazyThreadSafetyMode.SYNCHRONIZED) { beforeOpen().also { copy.ensureCopied() } }
        return object : SupportSQLiteOpenHelper by helper {
            override val writableDatabase get() = prepare.value.let { helper.writableDatabase }

            override val readableDatabase get() = prepare.value.let { helper.readableDatabase }
        }
    }

    companion object {
        fun copiesDirectory(context: Context): File = File(context.filesDir, "database-copies")
    }
}
