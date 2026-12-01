package io.github.alessiosiriano.scontrini.data.backup

import java.io.File

/**
 * A restore waiting for the next start of the app. The backup is unpacked into [staging] and marked ready; when the
 * app starts, before the database is opened, the current data is moved aside into [previous] and the backup takes
 * its place. If anything goes wrong while swapping, the previous data is put back.
 */
internal class PendingRestore(
    val staging: File,
    private val databaseFile: File,
    private val photoFolder: File,
    private val previous: File,
) {
    private val marker get() = File(staging, READY)

    fun markReady() {
        marker.outputStream().use { it.fd.sync() }
    }

    val isReady: Boolean get() = marker.isFile

    fun discard() {
        staging.deleteRecursively()
    }

    /**
     * Called once at start, before the database is opened. Swaps the data if a restore is ready and returns true when
     * the backup is now in place. A swap interrupted by the app being killed is rolled back first, and a backup
     * unpacked but never confirmed is removed.
     */
    @Synchronized
    @Suppress("TooGenericExceptionCaught") // Never stop the app from starting: the user's data stays as it is.
    fun applyIfReady(): Boolean =
        try {
            if (swapMarker.isFile) rollBack()
            val newDatabase = File(staging, BackupArchive.DATABASE)
            !swapMarker.isFile && isReady && newDatabase.isFile &&
                swap(newDatabase, File(staging, BackupArchive.PHOTO_FOLDER))
        } catch (_: Exception) {
            false
        } finally {
            // Frees the space even when something failed; a rollback that could not finish keeps its marker.
            staging.deleteRecursively()
        }

    private val swapMarker get() = File(previous, SWAPPING)

    /** The current files a restore moves aside: the database with its journals, and the photos if replaced. */
    private fun currentFiles(replacePhotos: Boolean): List<File> =
        listOf(databaseFile) + JOURNAL_SUFFIXES.map { File(databaseFile.path + it) } +
            if (replacePhotos) listOf(photoFolder) else emptyList()

    @Suppress("TooGenericExceptionCaught") // Whatever fails, the previous data must be put back.
    private fun swap(
        newDatabase: File,
        newPhotos: File,
    ): Boolean {
        // A backup made without photos keeps the photos on the phone: the restored receipts still point to them.
        val replacePhotos = newPhotos.listFiles().orEmpty().isNotEmpty()
        previous.deleteRecursively()
        previous.mkdirs()
        val existing = currentFiles(replacePhotos).filter { it.exists() }
        // From here until the marker is removed, a new start rolls back instead of losing what was moved aside. The
        // marker lists what existed before, so that a rollback knows which files came from the backup.
        // Written aside and renamed, so that the marker is either complete or missing.
        val partialMarker = File(previous, "$SWAPPING.partial")
        partialMarker.outputStream().use { output ->
            val lines = listOf(if (replacePhotos) REPLACE_PHOTOS else KEEP_PHOTOS) + existing.map { it.name }
            output.write(lines.joinToString("\n").toByteArray())
            output.fd.sync()
        }
        if (!partialMarker.renameTo(swapMarker)) return false
        return try {
            existing.forEach { original ->
                check(original.renameTo(File(previous, original.name))) { "Could not move ${original.name} aside" }
            }
            check(newDatabase.renameTo(databaseFile)) { "Could not put the database in place" }
            if (replacePhotos) check(newPhotos.renameTo(photoFolder)) { "Could not put the photos in place" }
            check(swapMarker.delete()) { "Could not finish the restore" }
            true
        } catch (_: Exception) {
            rollBack()
            false
        }
    }

    /** Puts back everything moved aside by an unfinished swap. Safe to repeat if interrupted. */
    private fun rollBack() {
        val lines = swapMarker.readText().lines()
        var complete = true
        val existed = lines.drop(1).toSet()
        currentFiles(replacePhotos = lines.firstOrNull() == REPLACE_PHOTOS).forEach { original ->
            val aside = File(previous, original.name)
            when {
                // Moved aside: put it back over whatever came from the backup.
                aside.exists() -> {
                    original.deleteRecursively()
                    complete = aside.renameTo(original) && complete
                }

                // Did not exist before the swap: anything there now came from the backup.
                original.name !in existed -> {
                    complete = original.deleteRecursively() && complete
                }

                else -> {
                    // Existed and was not moved yet: still the user's own.
                }
            }
        }
        // Kept if anything could not be put back, so that the next start tries again.
        if (complete) swapMarker.delete()
    }

    private companion object {
        const val READY = "READY"
        const val SWAPPING = "SWAPPING"
        const val REPLACE_PHOTOS = "photos=replace"
        const val KEEP_PHOTOS = "photos=keep"
        val JOURNAL_SUFFIXES = listOf("-wal", "-shm", "-journal")
    }
}
