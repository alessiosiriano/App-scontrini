package io.github.alessiosiriano.scontrini.data.photo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import androidx.core.content.edit
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import io.github.alessiosiriano.scontrini.domain.photo.exceedsWarning
import io.github.alessiosiriano.scontrini.domain.photo.mayReducePhotos
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URI
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

/**
 * Photos are reduced in place: a smaller JPEG replaces the file under the same name, so the receipt, its turn and
 * its crop (fractions of the photo) stay valid. The new file is written aside and renamed over the old one, so a
 * photo is never left half written.
 */
@Suppress("TooManyFunctions") // One for each operation of PhotoSpaceRepository, and the steps they share.
class AndroidPhotoSpaceRepository(
    context: Context,
    private val receipts: ReceiptRepository,
    private val ioDispatcher: CoroutineDispatcher,
    /** Shared with the backup: a reduction waits until a backup being written is complete. */
    private val photoFiles: Mutex,
    private val now: () -> Instant = Instant::now,
) : PhotoSpaceRepository {
    private val appContext = context.applicationContext
    private val preferences = appContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    private val photoFolder get() = File(appContext.filesDir, PHOTO_FOLDER)

    /** Photos that could not be reduced since the app started: not offered again, or the notice would never go. */
    private val failed: MutableSet<String> = ConcurrentHashMap.newKeySet()

    private val months =
        MutableStateFlow(
            preferences
                .getInt(KEY_MONTHS, PhotoSpaceRepository.DEFAULT_ARCHIVE_MONTHS)
                .takeIf { it in PhotoSpaceRepository.ARCHIVE_MONTHS_CHOICES }
                ?: PhotoSpaceRepository.DEFAULT_ARCHIVE_MONTHS,
        )
    override val archiveMonths: StateFlow<Int> = months.asStateFlow()

    override fun setArchiveMonths(months: Int) {
        if (months !in PhotoSpaceRepository.ARCHIVE_MONTHS_CHOICES) return
        preferences.edit { putInt(KEY_MONTHS, months) }
        this.months.value = months
    }

    private val warning =
        MutableStateFlow(
            preferences
                .getInt(KEY_WARNING_MB, PhotoSpaceRepository.DEFAULT_WARNING_MB)
                .takeIf { it in PhotoSpaceRepository.WARNING_MB_CHOICES }
                ?: PhotoSpaceRepository.DEFAULT_WARNING_MB,
        )
    override val warningMb: StateFlow<Int> = warning.asStateFlow()

    override fun setWarningMb(megabytes: Int) {
        if (megabytes !in PhotoSpaceRepository.WARNING_MB_CHOICES) return
        preferences.edit { putInt(KEY_WARNING_MB, megabytes) }
        warning.value = megabytes
    }

    private val _reducing = MutableStateFlow(false)
    override val reducing: StateFlow<Boolean> = _reducing.asStateFlow()

    override suspend fun status(): PhotoSpace =
        withContext(ioDispatcher) {
            val used =
                photoFolder
                    .listFiles()
                    .orEmpty()
                    .filter { it.isFile }
                    .sumOf { it.length() }
            val overLimit = exceedsWarning(used, warning.value)
            PhotoSpace(
                usedBytes = used,
                reducible = photosToReduce(dueBefore()).size,
                overLimit = overLimit,
                reducibleInOrder = if (overLimit) photosToReduce(before = null).size else 0,
            )
        }

    override suspend fun reduceDue(): Int = whileReducing { reduceAll(photosToReduce(dueBefore())) }

    override suspend fun reduceInOrder(): Int = whileReducing { reduceAll(photosToReduce(before = null)) }

    override suspend fun reduceReceipts(ids: Set<Long>): Int =
        whileReducing {
            receipts
                .observeReceipts()
                .first()
                .filter { it.id in ids }
                .flatMap { it.photoFiles() }
                .filter { it.isFile && longSide(it) > ARCHIVE_SIDE_PX }
                .count { reduce(it) }
        }

    /** One reduction at a time, off the main thread, with [reducing] telling the other screens. */
    private suspend fun whileReducing(block: suspend () -> Int): Int =
        withContext(ioDispatcher) {
            photoFiles.withLock {
                _reducing.value = true
                try {
                    block()
                } finally {
                    _reducing.value = false
                }
            }
        }

    private suspend fun reduceAll(files: List<File>): Int =
        files.count { file -> reduce(file).also { done -> if (!done) failed += file.name } }

    /** Purchases made before this day are older than the months chosen by the user. */
    private fun dueBefore(): LocalDate =
        now().atZone(ZoneId.systemDefault()).minusMonths(months.value.toLong()).toLocalDate()

    /** Photos of receipts in order (made before [before], if given) and not reduced yet. */
    private suspend fun photosToReduce(before: LocalDate?): List<File> {
        val zone = ZoneId.systemDefault()
        return receipts
            .observeReceipts()
            .first()
            .filter { it.mayReducePhotos(before, zone) }
            .flatMap { it.photoFiles() }
            .filter { it.name !in failed && it.isFile && longSide(it) > ARCHIVE_SIDE_PX }
    }

    /** The photos of every piece of a receipt (a long receipt has several). */
    private fun Receipt.photoFiles(): List<File> =
        pieces.mapNotNull { piece ->
            piece.photoUri?.let { uri ->
                try {
                    File(URI(uri)).takeIf { it.parentFile == photoFolder }
                } catch (_: IllegalArgumentException) {
                    null
                }
            }
        }

    private suspend fun stillInUse(file: File): Boolean =
        file.isFile && receipts.observeReceipts().first().any { file in it.photoFiles() }

    /** Replaces the photo with a small JPEG. On any problem the photo stays as it was. */
    @Suppress("TooGenericExceptionCaught") // A photo that cannot be reduced is simply kept whole.
    private suspend fun reduce(file: File): Boolean {
        val partial = File(file.path + PARTIAL_SUFFIX)
        return try {
            val bitmap =
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    val scale = ARCHIVE_SIDE_PX.toDouble() / maxOf(info.size.width, info.size.height)
                    decoder.setTargetSize(
                        (info.size.width * scale).roundToInt().coerceAtLeast(1),
                        (info.size.height * scale).roundToInt().coerceAtLeast(1),
                    )
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                }
            val written =
                try {
                    FileOutputStream(partial).use { out ->
                        bitmap.compress(Bitmap.CompressFormat.JPEG, ARCHIVE_QUALITY, out).also { out.fd.sync() }
                    }
                } finally {
                    bitmap.recycle()
                }
            // The receipt or its photo may have been deleted meanwhile: never bring a deleted photo back.
            written && partial.length() > 0 && stillInUse(file) && partial.renameTo(file)
        } catch (e: CancellationException) {
            throw e
        } catch (_: IOException) {
            false
        } catch (_: OutOfMemoryError) {
            false
        } catch (_: RuntimeException) {
            false
        } finally {
            partial.delete()
        }
    }

    private companion object {
        const val PREFERENCES = "photo_space"
        const val KEY_MONTHS = "archive_months"
        const val KEY_WARNING_MB = "warning_mb"

        // Same folder as PhotoStore.
        const val PHOTO_FOLDER = "receipt_photos"

        // Enough to look at the receipt again; about 150-250 KB.
        const val ARCHIVE_SIDE_PX = 1600
        const val ARCHIVE_QUALITY = 75
    }
}

/** The long side of a photo from its header only; 0 if it cannot be read. */
private fun longSide(file: File): Int {
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, options)
    return maxOf(options.outWidth, options.outHeight).coerceAtLeast(0)
}
