package io.github.alessiosiriano.scontrini.data.ocr

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.core.net.toUri
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.Text
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import io.github.alessiosiriano.scontrini.core.ocr.ReadingDetails
import io.github.alessiosiriano.scontrini.core.ocr.ReceiptLineAssembler
import io.github.alessiosiriano.scontrini.core.ocr.TiltedFragment
import io.github.alessiosiriano.scontrini.data.photo.framed
import io.github.alessiosiriano.scontrini.domain.ocr.OcrResult
import io.github.alessiosiriano.scontrini.domain.ocr.ReceiptTextRecognizer
import io.github.alessiosiriano.scontrini.domain.ocr.ocrResultOf
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Text recognition with ML Kit's Latin model, which is bundled in the APK: it never downloads anything and
 * works without a network connection.
 */
class MlKitReceiptTextRecognizer(
    private val context: Context,
    private val decodeDispatcher: CoroutineDispatcher,
    /** Where the details of each photo's last reading are kept for the backup; see [ReadingDetails]. */
    private val detailsFolder: File? = null,
) : ReceiptTextRecognizer {
    // Lives as long as the app (it is created once by AppContainer), so it is never closed.
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }

    override suspend fun recognize(
        imageUri: String,
        frame: PhotoFrame,
    ): OcrResult {
        val decoded = decode(imageUri)
        // Only the part chosen by the user is read: a table or a second receipt beside it no longer gets mixed in.
        val bitmap = decoded?.let { withContext(decodeDispatcher) { frameSafely(it, frame) } }
        val fragments = bitmap?.let { readText(it) }?.toFragments()
        fragments?.let { withContext(decodeDispatcher) { keepDetails(imageUri, it) } }
        val lines = fragments?.let { ReceiptLineAssembler.assemble(TiltedFragment.upright(it)) }
        if (bitmap !== decoded) bitmap?.recycle()
        decoded?.recycle()
        return ocrResultOf(imageLoaded = bitmap != null, lines = lines)
    }

    /**
     * Keeps the details of this reading, named after the photo's file, replacing those of an earlier reading. Only
     * for photos kept by the app: their names are generated, so they are safe as file names. A failure only loses
     * the details, never the reading.
     */
    @Suppress("TooGenericExceptionCaught") // Nothing here may turn a good reading into a failed one.
    private fun keepDetails(
        imageUri: String,
        fragments: List<TiltedFragment>,
    ) {
        val folder = detailsFolder ?: return
        val name = imageUri.toUri().lastPathSegment?.takeIf { DETAILS_NAME.matches(it) } ?: return
        try {
            folder.mkdirs()
            File(folder, name).writeText(ReadingDetails.write(fragments))
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // Not needed to use the app.
        }
    }

    /** The framed photo; the whole photo if there is not enough memory to turn it. */
    private fun frameSafely(
        bitmap: Bitmap,
        frame: PhotoFrame,
    ): Bitmap =
        try {
            bitmap.framed(frame)
        } catch (_: OutOfMemoryError) {
            bitmap
        }

    /**
     * Decodes the photo, already rotated as it was taken and scaled down by a power of two until its long side is
     * at most [MAX_SIDE_PX]: enough for small receipt print, without running out of memory on very large photos.
     * Returns null when the photo cannot be opened (deleted, corrupt, unsupported format, access revoked).
     */
    private suspend fun decode(imageUri: String): Bitmap? =
        try {
            withContext(decodeDispatcher) {
                val source = ImageDecoder.createSource(context.contentResolver, imageUri.toUri())
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    // A power-of-two sample size shrinks both sides by the same factor, so the proportions are
                    // kept whatever the photo's orientation.
                    var sampleSize = 1
                    while (maxOf(info.size.width, info.size.height) / sampleSize > MAX_SIDE_PX) sampleSize *= 2
                    decoder.setTargetSampleSize(sampleSize)
                    // ML Kit reads the pixels from the CPU, so the bitmap must not live only on the GPU.
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /**
     * Returns null when the recognition engine fails for any reason. ML Kit runs the recognition on its own
     * background thread; if the user leaves the screen meanwhile, its result is simply discarded.
     */
    @Suppress("TooGenericExceptionCaught") // Data boundary: an engine failure must never crash the app.
    private suspend fun readText(bitmap: Bitmap): Text? =
        try {
            recognizer.process(InputImage.fromBitmap(bitmap, 0)).await()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    /**
     * Each line with its corners in reading order, so that a photo taken sideways can be turned upright. Lines
     * without a position (rare) cannot be placed on a row and are skipped.
     */
    private fun Text.toFragments(): List<TiltedFragment> =
        textBlocks.flatMap { block -> block.lines }.mapNotNull { line ->
            line.cornerPoints
                ?.takeIf { it.size == CORNERS }
                ?.let { points ->
                    TiltedFragment(line.text, points.map { TiltedFragment.Point(it.x.toDouble(), it.y.toDouble()) })
                }
        }

    /** Waits for the task; a failed or cancelled task becomes an exception, handled by [readText]. */
    private suspend fun <T> Task<T>.await(): T =
        suspendCancellableCoroutine { continuation ->
            addOnCompleteListener { task ->
                if (task.isSuccessful) {
                    continuation.resume(task.result)
                } else {
                    continuation.resumeWithException(task.exception ?: IllegalStateException("OCR task cancelled"))
                }
            }
        }

    companion object {
        /** The folder, inside the app's files, with the details of each photo's last reading. */
        const val DETAILS_FOLDER = "reading_details"

        private const val MAX_SIDE_PX = 4000
        private const val CORNERS = 4

        /** The names the app gives its photos (a UUID), the only ones used for details. */
        private val DETAILS_NAME = Regex("""^[A-Za-z0-9-]{1,64}$""")
    }
}
