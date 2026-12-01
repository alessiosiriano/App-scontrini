package io.github.alessiosiriano.scontrini.data.photo

import android.graphics.Bitmap
import android.graphics.Matrix
import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import kotlin.math.roundToInt

private const val DEGREES_PER_TURN = 90f

/**
 * The bitmap turned and cropped as the user chose; the same bitmap when there is nothing to do. Bitmaps made along
 * the way are recycled, the original is left to the caller.
 */
fun Bitmap.framed(frame: PhotoFrame): Bitmap {
    val turned =
        if (frame.quarterTurns == 0) {
            this
        } else {
            val matrix = Matrix().apply { postRotate(frame.quarterTurns * DEGREES_PER_TURN) }
            Bitmap.createBitmap(this, 0, 0, width, height, matrix, true)
        }
    val crop = frame.crop
    return if (crop == null) {
        turned
    } else {
        turned.cropped(crop).also { if (turned !== this && turned !== it) turned.recycle() }
    }
}

private fun Bitmap.cropped(crop: Crop): Bitmap {
    val left = (crop.left * width).roundToInt().coerceIn(0, width - 1)
    val top = (crop.top * height).roundToInt().coerceIn(0, height - 1)
    val right = (crop.right * width).roundToInt().coerceIn(left + 1, width)
    val bottom = (crop.bottom * height).roundToInt().coerceIn(top + 1, height)
    return Bitmap.createBitmap(this, left, top, right - left, bottom - top)
}
