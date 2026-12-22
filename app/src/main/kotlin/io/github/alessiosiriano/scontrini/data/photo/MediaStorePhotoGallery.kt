package io.github.alessiosiriano.scontrini.data.photo

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.os.Environment
import android.provider.MediaStore
import io.github.alessiosiriano.scontrini.domain.photo.PhotoGallery
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.OutputStream
import java.net.URI

/**
 * Saves into Pictures/Scontrini. An app may add its own images there without any permission. The image stays hidden
 * (pending) until it is complete, and is removed if anything goes wrong.
 */
class MediaStorePhotoGallery(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher,
) : PhotoGallery {
    private val resolver = context.applicationContext.contentResolver

    @Suppress("TooGenericExceptionCaught") // Whatever the gallery or the decoder reports becomes a message.
    override suspend fun save(
        photoUri: String,
        frame: PhotoFrame,
        name: String,
    ): Boolean =
        withContext(ioDispatcher) {
            try {
                val photo = File(URI(photoUri))
                val whole = frame.quarterTurns == 0 && frame.crop == null
                if (whole) {
                    // Exactly the photo the app keeps, in its own format.
                    insert(name, mimeTypeOf(photo)) { out -> photo.inputStream().use { it.copyTo(out) } > 0 }
                } else {
                    insert(name, JPEG) { out -> writeFramed(photo, frame, out) }
                }
            } catch (_: IOException) {
                false
            } catch (_: RuntimeException) {
                false
            } catch (_: OutOfMemoryError) {
                false
            }
        }

    private fun insert(
        name: String,
        mimeType: String,
        write: (OutputStream) -> Boolean,
    ): Boolean {
        val values =
            ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, mimeType)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/$ALBUM")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
        val images = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val target = resolver.insert(images, values) ?: return false
        var saved = false
        try {
            val written = resolver.openOutputStream(target)?.use(write) ?: false
            val visible = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
            saved = written && resolver.update(target, visible, null, null) > 0
        } finally {
            if (!saved) resolver.delete(target, null, null)
        }
        return saved
    }

    private fun writeFramed(
        photo: File,
        frame: PhotoFrame,
        out: OutputStream,
    ): Boolean {
        val whole =
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(photo)) { decoder, _, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        return whole.framed(frame).compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
    }

    private fun mimeTypeOf(photo: File): String {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(photo.path, options)
        return options.outMimeType ?: throw IOException("Not an image: ${photo.name}")
    }

    private companion object {
        const val ALBUM = "Scontrini"
        const val JPEG = "image/jpeg"
        const val JPEG_QUALITY = 95
    }
}
