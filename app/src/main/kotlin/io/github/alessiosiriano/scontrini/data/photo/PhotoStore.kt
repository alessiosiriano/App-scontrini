package io.github.alessiosiriano.scontrini.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.core.net.toUri
import io.github.alessiosiriano.scontrini.data.ocr.MlKitReceiptTextRecognizer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.UUID
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Receipt photos in the app's private storage: other apps cannot see them and they are deleted only on
 * request (or when the app is uninstalled).
 */
class PhotoStore(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
) {
    private val appContext = context.applicationContext

    // Only builds the path: the folder is created when a photo is copied, never on the main thread.
    private val folder: File by lazy { File(appContext.filesDir, FOLDER) }

    /** Copies the image at [sourceUri] and returns the new file name, or null if it could not be copied. */
    suspend fun copy(sourceUri: String): String? =
        withContext(ioDispatcher) {
            folder.mkdirs()
            // No extension: usually a JPEG, but a photo copied as taken keeps its format; the decoder detects it.
            val name = UUID.randomUUID().toString()
            val partial = File(folder, "$name$PARTIAL_SUFFIX")
            try {
                // A lighter copy (Alessio, v0.4.2); the photo exactly as taken if it cannot be made.
                val copied = writeReduced(sourceUri, partial) ?: copyAsIs(sourceUri, partial)
                // The final name appears only once the copy is complete and not empty.
                if (copied > 0 && partial.renameTo(File(folder, name))) name else null
            } catch (_: IOException) {
                null
            } catch (_: SecurityException) {
                null
            } finally {
                partial.delete()
            }
        }

    /**
     * Writes the photo as a JPEG with its long side at most [MAX_SIDE_PX], the size the text is read at, so that a
     * 50-megapixel photo of 7 MB becomes about 1-2 MB. Already turned as taken: the file needs no orientation tag.
     * Returns the bytes written, or null if the photo could not be decoded or there was not enough memory.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun writeReduced(
        sourceUri: String,
        target: File,
    ): Long? {
        val bitmap =
            try {
                val source = ImageDecoder.createSource(appContext.contentResolver, sourceUri.toUri())
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    val longSide = maxOf(info.size.width, info.size.height)
                    if (longSide > MAX_SIDE_PX) {
                        val scale = MAX_SIDE_PX.toDouble() / longSide
                        decoder.setTargetSize(
                            (info.size.width * scale).roundToInt().coerceAtLeast(1),
                            (info.size.height * scale).roundToInt().coerceAtLeast(1),
                        )
                    }
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                // Any other decoder problem (e.g. an odd file): the photo is then copied exactly as it is.
                null
            } catch (_: OutOfMemoryError) {
                null
            }?.withoutAlphaOrNull() ?: return null
        return try {
            FileOutputStream(target).use { out ->
                val written = bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.fd.sync()
                if (written) target.length() else null
            }
        } finally {
            bitmap.recycle()
        }
    }

    /** JPEG has no transparency: an image with a transparent background (a PNG screenshot) is kept as it is. */
    private fun Bitmap.withoutAlphaOrNull(): Bitmap? =
        if (hasAlpha()) {
            recycle()
            null
        } else {
            this
        }

    private fun copyAsIs(
        sourceUri: String,
        target: File,
    ): Long =
        appContext.contentResolver.openInputStream(sourceUri.toUri())?.use { source ->
            FileOutputStream(target).use { out ->
                val bytes = source.copyTo(out)
                // Make sure the photo is really on disk before the database points to it.
                out.fd.sync()
                bytes
            }
        } ?: 0L

    fun uriOf(fileName: String): String = File(folder, fileName).toUri().toString()

    /** Deletes a photo and the details of its reading; a missing file counts as deleted. */
    suspend fun delete(fileName: String) {
        withContext(ioDispatcher) {
            File(folder, fileName).delete()
            File(File(appContext.filesDir, MlKitReceiptTextRecognizer.DETAILS_FOLDER), fileName).delete()
        }
    }

    /**
     * Removes copies interrupted by the app being closed in the middle of saving. Only temporary files older
     * than an hour are touched: a photo with its final name is never deleted automatically, even if no receipt
     * seems to point to it (it may be the only copy left if the database was damaged).
     */
    suspend fun deleteInterruptedCopies(nowEpochMs: Long) {
        withContext(ioDispatcher) {
            val minAgeMs = TimeUnit.HOURS.toMillis(1)
            folder
                .listFiles()
                .orEmpty()
                .filter { it.isFile && it.name.endsWith(PARTIAL_SUFFIX) && nowEpochMs - it.lastModified() > minAgeMs }
                .forEach { it.delete() }
        }
    }

    private companion object {
        const val FOLDER = "receipt_photos"
        const val MAX_SIDE_PX = 4000

        // High enough that small receipt print stays as sharp as the text reader needs.
        const val JPEG_QUALITY = 90
    }
}

/** Ending of a photo still being written; never a finished photo. */
internal const val PARTIAL_SUFFIX = ".part"
