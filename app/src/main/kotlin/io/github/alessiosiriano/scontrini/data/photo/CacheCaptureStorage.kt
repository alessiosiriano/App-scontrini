// The platform ExifInterface is fine from Android 10 on (the app needs 16): no extra library for one tag.
@file:SuppressLint("ExifInterface")

package io.github.alessiosiriano.scontrini.data.photo

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.BitmapFactory
import android.media.ExifInterface
import io.github.alessiosiriano.scontrini.domain.receipt.CaptureStorage
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoSize
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Camera photos are first written to the app's private cache, then copied with the other receipt photos.
 * Android may clear the cache by itself, which is fine: a capture lives there only for a moment.
 */
class CacheCaptureStorage(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
) : CaptureStorage {
    private val folder: File by lazy { File(context.applicationContext.cacheDir, FOLDER) }

    override suspend fun newCaptureFile(): String =
        withContext(ioDispatcher) {
            folder.mkdirs()
            File.createTempFile("capture-", ".jpg", folder).absolutePath
        }

    override suspend fun delete(path: String) {
        withContext(ioDispatcher) { File(path).delete() }
    }

    @Suppress("TooGenericExceptionCaught")
    override suspend fun shownSize(path: String): PhotoSize? =
        withContext(ioDispatcher) {
            try {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(path, bounds)
                val width = bounds.outWidth
                val height = bounds.outHeight
                if (width <= 0 || height <= 0) return@withContext null
                // A photo taken sideways is stored as the sensor sees it, with a tag saying how to turn it.
                val turnedSideways =
                    when (ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
                        ExifInterface.ORIENTATION_ROTATE_90,
                        ExifInterface.ORIENTATION_ROTATE_270,
                        ExifInterface.ORIENTATION_TRANSPOSE,
                        ExifInterface.ORIENTATION_TRANSVERSE,
                        -> true

                        else -> false
                    }
                if (turnedSideways) PhotoSize(height, width) else PhotoSize(width, height)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // A damaged file or tag: the photo is then read whole, never lost.
                null
            }
        }

    override suspend fun deleteLeftovers(nowEpochMs: Long) {
        withContext(ioDispatcher) {
            val minAgeMs = TimeUnit.HOURS.toMillis(1)
            folder
                .listFiles()
                .orEmpty()
                .filter { it.isFile && nowEpochMs - it.lastModified() > minAgeMs }
                .forEach { it.delete() }
        }
    }

    private companion object {
        const val FOLDER = "captures"
    }
}
