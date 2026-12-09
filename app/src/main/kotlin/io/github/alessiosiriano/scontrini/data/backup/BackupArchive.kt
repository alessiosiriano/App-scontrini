package io.github.alessiosiriano.scontrini.data.backup

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.time.Instant
import java.time.format.DateTimeParseException
import java.util.Properties
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The backup file: a zip with `backup.properties` (format, database version, date), the database, the photos and
 * the details of the readings (`letture/`, only to check readings on a computer: never restored).
 * Reading accepts only these entries, with safe names, so a damaged or foreign file can never write outside the
 * folder it is unpacked into.
 */
internal object BackupArchive {
    const val FORMAT = 1
    private const val INFO = "backup.properties"
    const val DATABASE = "scontrini.db"
    const val PHOTO_FOLDER = "photos"
    private const val PHOTOS = "$PHOTO_FOLDER/"
    private const val READING_DETAILS = "letture/"
    private val PHOTO_NAME = Regex("""^[A-Za-z0-9-]{1,64}$""")

    /** At most this many bytes are unpacked, so that a broken file cannot fill the phone. */
    private const val MAX_BYTES = 8L * 1024 * 1024 * 1024

    class Info(
        val format: Int,
        val databaseVersion: Int,
        val createdAt: Instant?,
    )

    fun write(
        output: OutputStream,
        database: File,
        photos: List<File>,
        info: Info,
        readingDetails: List<File> = emptyList(),
    ) {
        ZipOutputStream(output.buffered()).use { zip ->
            zip.putNextEntry(ZipEntry(INFO))
            Properties()
                .apply {
                    setProperty("format", info.format.toString())
                    setProperty("databaseVersion", info.databaseVersion.toString())
                    info.createdAt?.let { setProperty("createdAt", it.toString()) }
                }.store(zip, "App scontrini backup")
            zip.closeEntry()
            zip.putNextEntry(ZipEntry(DATABASE))
            database.inputStream().use { it.copyTo(zip) }
            zip.closeEntry()
            photos.filter { PHOTO_NAME.matches(it.name) }.forEach { photo ->
                zip.putNextEntry(ZipEntry(PHOTOS + photo.name))
                photo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            readingDetails.filter { PHOTO_NAME.matches(it.name) }.forEach { details ->
                zip.putNextEntry(ZipEntry("$READING_DETAILS${details.name}.txt"))
                details.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    /** What was unpacked into a folder, or null if the file is not a complete backup. */
    class Unpacked(
        val info: Info,
        val database: File,
        val photos: List<File>,
    )

    /** Unpacks [input] into [folder] (emptied first). Unknown entries are ignored. */
    fun unpack(
        input: InputStream,
        folder: File,
    ): Unpacked? {
        folder.deleteRecursively()
        val photoFolder = File(folder, PHOTOS).apply { mkdirs() }
        var info: Info? = null
        var budget = MAX_BYTES
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val target = if (entry.isDirectory) null else targetOf(entry.name, folder, photoFolder)
                when {
                    entry.isDirectory -> Unit
                    entry.name == INFO -> info = readInfo(zip)
                    target != null -> budget -= copyLimited(zip, target, budget)
                }
                zip.closeEntry()
            }
        }
        val database = File(folder, DATABASE)
        val found = info
        return if (found == null || !database.isFile) {
            null
        } else {
            Unpacked(found, database, photoFolder.listFiles().orEmpty().sortedBy { it.name })
        }
    }

    /** Where an entry is unpacked, or null for entries that are not unpacked as files. */
    private fun targetOf(
        name: String,
        folder: File,
        photoFolder: File,
    ): File? {
        val photo = name.removePrefix(PHOTOS)
        return when {
            name == DATABASE -> File(folder, DATABASE)
            name.startsWith(PHOTOS) && PHOTO_NAME.matches(photo) -> File(photoFolder, photo)
            else -> null
        }
    }

    private fun readInfo(input: InputStream): Info? {
        // Properties reads until the end of the entry only: the zip stream ends each entry.
        val properties = Properties().apply { load(input.reader(Charsets.ISO_8859_1)) }
        val format = properties.getProperty("format")?.toIntOrNull()
        val version = properties.getProperty("databaseVersion")?.toIntOrNull()
        val createdAt =
            properties.getProperty("createdAt")?.let {
                try {
                    Instant.parse(it)
                } catch (_: DateTimeParseException) {
                    null
                }
            }
        return if (format == null || version == null) null else Info(format, version, createdAt)
    }

    private fun copyLimited(
        input: InputStream,
        target: File,
        budget: Long,
    ): Long {
        var copied = 0L
        FileOutputStream(target).use { output ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                copied += read
                check(copied <= budget) { "Backup larger than allowed" }
                output.write(buffer, 0, read)
            }
            output.fd.sync()
        }
        return copied
    }
}
