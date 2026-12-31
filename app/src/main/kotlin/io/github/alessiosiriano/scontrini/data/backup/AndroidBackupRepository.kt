package io.github.alessiosiriano.scontrini.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.core.net.toUri
import androidx.sqlite.db.SupportSQLiteDatabase
import io.github.alessiosiriano.scontrini.data.db.ScontriniDatabase
import io.github.alessiosiriano.scontrini.data.ocr.MlKitReceiptTextRecognizer
import io.github.alessiosiriano.scontrini.data.photo.PARTIAL_SUFFIX
import io.github.alessiosiriano.scontrini.domain.backup.BackupRepository
import io.github.alessiosiriano.scontrini.domain.backup.RestoreCheck
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant

/**
 * Backups through files the user picks with the system file picker (no storage permission, nothing sent). The
 * database is copied with `VACUUM INTO`, which gives one consistent file even while the app is running.
 */
@Suppress("TooManyFunctions") // The steps of a backup and of a restore, each small.
class AndroidBackupRepository(
    context: Context,
    private val database: () -> ScontriniDatabase,
    private val pendingRestore: PendingRestoreFiles,
    private val ioDispatcher: CoroutineDispatcher,
    /** Held while photo files are read or reduced, so that a backup never holds photos reduced halfway through it. */
    private val photoFiles: Mutex,
    private val nowEpochMs: () -> Long = System::currentTimeMillis,
) : BackupRepository {
    private val appContext = context.applicationContext

    override suspend fun export(
        targetUri: String,
        includePhotos: Boolean,
    ): Boolean = withContext(ioDispatcher) { photoFiles.withLock { write(targetUri, includePhotos) } }

    @Suppress("TooGenericExceptionCaught") // Any failure means "not saved": the user is told and can retry.
    private fun write(
        targetUri: String,
        includePhotos: Boolean,
    ): Boolean {
        val snapshot = File(appContext.cacheDir, "backup-snapshot.db")
        return try {
            snapshot.delete()
            database().openHelper.writableDatabase.execSQL("VACUUM INTO ?", arrayOf(snapshot.path))
            val photos =
                if (includePhotos) {
                    pendingRestore.photoFolder
                        .listFiles()
                        .orEmpty()
                        // Copies still being written (".part") are not photos yet.
                        .filterNot { it.name.endsWith(PARTIAL_SUFFIX) }
                } else {
                    emptyList()
                }
            val info =
                BackupArchive.Info(
                    BackupArchive.FORMAT,
                    ScontriniDatabase.VERSION,
                    Instant.ofEpochMilli(nowEpochMs()),
                )
            val output = checkNotNull(appContext.contentResolver.openOutputStream(targetUri.toUri(), "wt"))
            val details = readingDetails()
            output.use { BackupArchive.write(it, snapshot, photos.filter(File::isFile), info, details) }
            true
        } catch (_: Exception) {
            false
        } finally {
            snapshot.delete()
        }
    }

    /**
     * The details of the readings, always included, also without photos: small, and what lets a bad reading be
     * checked again. Only those of photos still kept: details left behind (a restore replaced the receipts, a
     * delete failed) belong to receipts that are gone, so they are removed instead of being sent along.
     */
    private fun readingDetails(): List<File> {
        val kept =
            pendingRestore.photoFolder
                .list()
                .orEmpty()
                .toSet()
        val (current, orphans) =
            File(appContext.filesDir, MlKitReceiptTextRecognizer.DETAILS_FOLDER)
                .listFiles()
                .orEmpty()
                .filter(File::isFile)
                .partition { it.name in kept }
        orphans.forEach(File::delete)
        return current
    }

    @Suppress("TooGenericExceptionCaught") // A file that cannot be read is simply not a valid backup.
    override suspend fun inspect(sourceUri: String): RestoreCheck =
        withContext(ioDispatcher) {
            val staging = pendingRestore.restore.staging
            try {
                // Opening the database first also lets a leftover restore be cleaned up before anything is unpacked.
                val currentHash = identityHash(database().openHelper.readableDatabase)
                val input = checkNotNull(appContext.contentResolver.openInputStream(sourceUri.toUri()))
                val unpacked = input.use { BackupArchive.unpack(it, staging) }
                check(unpacked != null && unpacked.info.format == BackupArchive.FORMAT)
                val version = DatabaseFileCheck.version(unpacked.database)
                val result =
                    when {
                        version != null && version > ScontriniDatabase.VERSION -> {
                            RestoreCheck.TooNew
                        }

                        version == null || !opensAsKnownSchema(unpacked.database, version, currentHash) -> {
                            RestoreCheck.Invalid
                        }

                        else -> {
                            RestoreCheck.Ready(
                                unpacked.info.createdAt,
                                countReceipts(unpacked.database),
                                unpacked.photos.size,
                            )
                        }
                    }
                if (result !is RestoreCheck.Ready) pendingRestore.restore.discard()
                result
            } catch (e: CancellationException) {
                pendingRestore.restore.discard()
                throw e
            } catch (_: Exception) {
                pendingRestore.restore.discard()
                RestoreCheck.Invalid
            }
        }

    override suspend fun scheduleRestore(): Boolean =
        withContext(ioDispatcher) {
            val database = File(pendingRestore.restore.staging, BackupArchive.DATABASE)
            database.isFile && runCatching { pendingRestore.restore.markReady() }.isSuccess
        }

    override suspend fun discardRestore() = withContext(ioDispatcher) { pendingRestore.restore.discard() }

    /**
     * The unpacked database is intact and has a schema this app knows for its version: anything else would stop the
     * app from starting after the restore.
     */
    private fun opensAsKnownSchema(
        file: File,
        version: Int,
        currentHash: String?,
    ): Boolean {
        val expected = if (version == ScontriniDatabase.VERSION) currentHash else OLDER_SCHEMAS[version]
        return expected != null &&
            openReadOnly(file).use { db ->
                val intact = db.rawQuery("PRAGMA quick_check", null).use { it.moveToFirst() && it.getString(0) == "ok" }
                intact && identityHash(db) == expected
            }
    }

    private fun identityHash(db: SupportSQLiteDatabase): String? =
        db.query("SELECT identity_hash FROM room_master_table WHERE id = 42").use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun identityHash(db: SQLiteDatabase): String? =
        db.rawQuery("SELECT identity_hash FROM room_master_table WHERE id = 42", null).use {
            if (it.moveToFirst()) it.getString(0) else null
        }

    private fun openReadOnly(file: File): SQLiteDatabase =
        SQLiteDatabase.openDatabase(
            file.path,
            null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS,
        ) { /* A damaged copy is reported as not a backup, never deleted by SQLite: it is only a staging file. */ }

    /** Opens the unpacked copy read-only: it is a throw-away file, the user's data is not touched. */
    private fun countReceipts(file: File): Int =
        openReadOnly(file)
            .use { db ->
                db.rawQuery("SELECT COUNT(*) FROM receipt", null).use { if (it.moveToFirst()) it.getInt(0) else 0 }
            }
}

/** Schemas of older database versions (identity hash from app/schemas), which Room can still convert. */
private val OLDER_SCHEMAS =
    mapOf(
        1 to "e4e17dbf8b649064d9c730e818dd58b9",
        2 to "460fd71d8e28dafdaa9887a1d1581b97",
        3 to "a136db3155c25b7735accdf9220f35d6",
        4 to "f0c21a658b2f289699c2c22ce3a40e44",
        5 to "e126a2d56bd988480fef0ffc26eec9ce",
    )

/** Where a restore is unpacked and where the data it replaces is kept. */
class PendingRestoreFiles(
    context: Context,
) {
    private val appContext = context.applicationContext
    val photoFolder: File get() = File(appContext.filesDir, PHOTO_FOLDER)

    internal val restore: PendingRestore by lazy {
        PendingRestore(
            staging = File(appContext.filesDir, "restore-staging"),
            databaseFile = ScontriniDatabase.databaseFile(appContext),
            photoFolder = photoFolder,
            previous = File(appContext.filesDir, "database-copies/before-restore"),
        )
    }

    /** Called before the database is opened, on a background thread. */
    fun applyIfReady() {
        restore.applyIfReady()
    }

    private companion object {
        // Same folder as PhotoStore.
        const val PHOTO_FOLDER = "receipt_photos"
    }
}

/** Reads the schema version from a database file header without opening it with SQLite. */
internal object DatabaseFileCheck {
    private val MAGIC = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)
    private const val HEADER_SIZE = 100
    private const val USER_VERSION_OFFSET = 60

    fun version(file: File): Int? {
        val header = ByteArray(HEADER_SIZE)
        val read = file.inputStream().use { it.readNBytes(header, 0, HEADER_SIZE) }
        if (read < HEADER_SIZE || !header.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return null
        return java.nio.ByteBuffer
            .wrap(header, USER_VERSION_OFFSET, Int.SIZE_BYTES)
            .int
    }
}
