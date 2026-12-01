package io.github.alessiosiriano.scontrini.data.backup

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PendingRestoreTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val staging by lazy { File(temp.root, "staging") }
    private val databaseFile by lazy { File(temp.root, "databases/scontrini.db") }
    private val photoFolder by lazy { File(temp.root, "receipt_photos") }
    private val previous by lazy { File(temp.root, "copies/before-restore") }
    private val restore by lazy { PendingRestore(staging, databaseFile, photoFolder, previous) }

    private fun currentData() {
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeText("old database")
        File(databaseFile.path + "-wal").writeText("old wal")
        photoFolder.mkdirs()
        File(photoFolder, "old-photo").writeText("old photo")
    }

    private fun stagedBackup() {
        File(staging, BackupArchive.PHOTO_FOLDER).mkdirs()
        File(staging, BackupArchive.DATABASE).writeText("new database")
        File(staging, "${BackupArchive.PHOTO_FOLDER}/new-photo").writeText("new photo")
    }

    @Test
    fun `a backup unpacked but never confirmed is removed and changes nothing`() {
        currentData()
        stagedBackup()

        assertFalse(restore.applyIfReady())
        assertEquals("old database", databaseFile.readText())
        assertFalse(staging.exists())
    }

    @Test
    fun `a backup without photos keeps the photos on the phone`() {
        currentData()
        File(staging, BackupArchive.PHOTO_FOLDER).mkdirs()
        File(staging, BackupArchive.DATABASE).writeText("new database")
        restore.markReady()

        assertTrue(restore.applyIfReady())

        assertEquals("new database", databaseFile.readText())
        assertEquals("old photo", File(photoFolder, "old-photo").readText())
    }

    @Test
    fun `a swap interrupted after moving the data aside is rolled back at the next start`() {
        currentData()
        stagedBackup()
        restore.markReady()
        // As if the app had been killed in the middle: marker written, database and photos moved aside.
        previous.mkdirs()
        File(previous, "SWAPPING").writeText("photos=replace\nscontrini.db\nscontrini.db-wal\nreceipt_photos")
        databaseFile.renameTo(File(previous, "scontrini.db"))
        File(databaseFile.path + "-wal").renameTo(File(previous, "scontrini.db-wal"))
        photoFolder.renameTo(File(previous, "receipt_photos"))
        File(staging, BackupArchive.DATABASE).renameTo(databaseFile)

        assertFalse(restore.applyIfReady())

        assertEquals("old database", databaseFile.readText())
        assertEquals("old wal", File(databaseFile.path + "-wal").readText())
        assertEquals("old photo", File(photoFolder, "old-photo").readText())
        assertFalse(File(previous, "SWAPPING").exists())
        assertFalse(staging.exists())
    }

    @Test
    fun `a rollback removes files that came only from the backup`() {
        // A phone with no database yet, killed after the backup's database was put in place.
        previous.mkdirs()
        File(previous, "SWAPPING").writeText("photos=keep")
        databaseFile.parentFile?.mkdirs()
        databaseFile.writeText("new database")

        assertFalse(restore.applyIfReady())

        assertFalse(databaseFile.exists())
    }

    @Test
    fun `a ready restore replaces the data and keeps the previous one`() {
        currentData()
        stagedBackup()
        restore.markReady()

        assertTrue(restore.applyIfReady())

        assertEquals("new database", databaseFile.readText())
        assertFalse(File(databaseFile.path + "-wal").exists())
        assertEquals(listOf("new-photo"), photoFolder.list()?.toList())
        assertEquals("old database", File(previous, "scontrini.db").readText())
        assertEquals("old wal", File(previous, "scontrini.db-wal").readText())
        assertTrue(File(previous, "receipt_photos/old-photo").isFile)
        assertFalse(staging.exists())
        assertFalse(restore.applyIfReady())
    }

    @Test
    fun `a ready restore without a database is thrown away and the data is kept`() {
        currentData()
        staging.mkdirs()
        restore.markReady()

        assertFalse(restore.applyIfReady())
        assertEquals("old database", databaseFile.readText())
        assertFalse(staging.exists())
    }

    @Test
    fun `if the swap fails the previous data is put back`() {
        currentData()
        stagedBackup()
        restore.markReady()
        // The database folder cannot receive the new file: a directory sits where the file must go after moving.
        val blocked = PendingRestore(staging, File(temp.root, "missing-folder/scontrini.db"), photoFolder, previous)

        assertFalse(blocked.applyIfReady())

        assertEquals("old database", databaseFile.readText())
        assertTrue(File(photoFolder, "old-photo").isFile)
    }

    @Test
    fun `a restore that cannot even start leaves the data and frees the space`() {
        currentData()
        stagedBackup()
        restore.markReady()
        // A file where the folder holding the previous data should be: nothing can be written there.
        previous.parentFile?.writeText("in the way")

        assertFalse(restore.applyIfReady())

        assertEquals("old database", databaseFile.readText())
        assertEquals("old photo", File(photoFolder, "old-photo").readText())
        assertFalse(staging.exists())
    }
}
