package io.github.alessiosiriano.scontrini.data.backup

import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.Instant
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class BackupArchiveTest {
    @get:Rule
    val temp = TemporaryFolder()

    private val photoName = "0b9f6c2e-4d1a-4c1e-9a55-3f2c1d0e9b7a"

    @Test
    fun `what is written is unpacked unchanged`() {
        val database = temp.newFile("source.db").apply { writeText("database") }
        val photo = File(temp.newFolder("photos-source"), photoName).apply { writeText("photo") }
        val createdAt = Instant.parse("2026-11-26T10:00:00Z")
        val bytes = ByteArrayOutputStream()
        BackupArchive.write(bytes, database, listOf(photo), BackupArchive.Info(BackupArchive.FORMAT, 2, createdAt))

        val folder = File(temp.root, "unpacked")
        val unpacked = assertNotNull(BackupArchive.unpack(ByteArrayInputStream(bytes.toByteArray()), folder))

        assertEquals(BackupArchive.FORMAT, unpacked.info.format)
        assertEquals(2, unpacked.info.databaseVersion)
        assertEquals(createdAt, unpacked.info.createdAt)
        assertEquals("database", unpacked.database.readText())
        assertEquals(listOf(photoName), unpacked.photos.map { it.name })
        assertEquals("photo", unpacked.photos.single().readText())
    }

    @Test
    fun `reading details are written to the backup and never restored`() {
        val database = temp.newFile("details.db").apply { writeText("database") }
        val details = File(temp.newFolder("details-source"), photoName).apply { writeText("0 0 1 0 1 1 0 1\tPANE\n") }
        val bytes = ByteArrayOutputStream()
        BackupArchive.write(
            bytes,
            database,
            emptyList(),
            BackupArchive.Info(BackupArchive.FORMAT, 2, null),
            listOf(details),
        )

        val names =
            java.util.zip.ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
                generateSequence { zip.nextEntry }.map { it.name }.toList()
            }
        val folder = File(temp.root, "unpacked-details")
        val unpacked = assertNotNull(BackupArchive.unpack(ByteArrayInputStream(bytes.toByteArray()), folder))

        assertEquals(listOf("backup.properties", "scontrini.db", "letture/$photoName.txt"), names)
        assertEquals(emptyList(), unpacked.photos)
        assertFalse(File(folder, "letture").exists())
    }

    @Test
    fun `entries trying to write outside the folder are ignored`() {
        val bytes =
            zip(
                "backup.properties" to "format=1\ndatabaseVersion=2\n",
                "scontrini.db" to "database",
                "../evil" to "x",
                "photos/../../evil2" to "x",
                "/abs/evil3" to "x",
            )
        val folder = File(temp.root, "unpacked")

        val unpacked = assertNotNull(BackupArchive.unpack(ByteArrayInputStream(bytes), folder))

        assertEquals(emptyList(), unpacked.photos)
        assertFalse(File(temp.root, "evil").exists())
        assertFalse(File(temp.root, "evil2").exists())
        assertFalse(File(folder, "evil").exists())
    }

    @Test
    fun `a file without database or description is not a backup`() {
        val noDatabase = zip("backup.properties" to "format=1\ndatabaseVersion=2\n")
        val noInfo = zip("scontrini.db" to "database")

        assertNull(BackupArchive.unpack(ByteArrayInputStream(noDatabase), File(temp.root, "a")))
        assertNull(BackupArchive.unpack(ByteArrayInputStream(noInfo), File(temp.root, "b")))
        assertNull(BackupArchive.unpack(ByteArrayInputStream("not a zip".toByteArray()), File(temp.root, "c")))
    }

    private fun zip(vararg entries: Pair<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            entries.forEach { (name, content) ->
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray())
                zip.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}
