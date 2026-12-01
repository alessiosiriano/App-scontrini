package io.github.alessiosiriano.scontrini.ui.common

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import androidx.compose.foundation.Image
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.net.toUri
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.data.photo.framed
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException

private const val PREVIEW_MAX_SIDE_PX = 1600

/**
 * Shows a saved photo turned and cropped as the user chose, decoded off the main thread at screen size. Says so if
 * the photo cannot be opened.
 */
@Composable
fun PhotoPreview(
    photoUri: String,
    contentDescription: String,
    modifier: Modifier = Modifier,
    frame: PhotoFrame = PhotoFrame.NONE,
) {
    val contentResolver = LocalContext.current.contentResolver
    // True once loading finished without a photo (deleted, damaged or not accessible).
    var failed by remember(photoUri) { mutableStateOf(false) }
    val bitmap by produceState<ImageBitmap?>(initialValue = null, photoUri, frame) {
        value =
            withContext(Dispatchers.IO) {
                decodePhoto(contentResolver, photoUri, PREVIEW_MAX_SIDE_PX)?.let { decoded ->
                    try {
                        decoded.framed(frame)
                    } catch (_: OutOfMemoryError) {
                        decoded
                    }.asImageBitmap()
                }
            }
        failed = value == null
    }
    if (failed) {
        Text(stringResource(R.string.photo_unavailable), style = MaterialTheme.typography.bodyMedium)
    }
    bitmap?.let {
        Image(
            bitmap = it,
            contentDescription = contentDescription,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    }
}

/**
 * Decodes a photo already rotated as it was taken, scaled down by a power of two until its long side is at most
 * [maxSide]. Null when it cannot be opened (deleted, damaged, unsupported or not accessible).
 */
fun decodePhoto(
    contentResolver: ContentResolver,
    photoUri: String,
    maxSide: Int,
): Bitmap? =
    try {
        val source = ImageDecoder.createSource(contentResolver, photoUri.toUri())
        ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            var sampleSize = 1
            while (maxOf(info.size.width, info.size.height) / sampleSize > maxSide) sampleSize *= 2
            decoder.setTargetSampleSize(sampleSize)
            // Turning and cropping read the pixels from the CPU.
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    } catch (_: SecurityException) {
        null
    }
