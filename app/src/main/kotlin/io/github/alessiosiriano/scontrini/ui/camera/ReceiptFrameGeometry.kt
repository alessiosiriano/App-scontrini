package io.github.alessiosiriano.scontrini.ui.camera

import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoSize

/** Where the receipt frame sits in a preview of the given size, in the preview's pixels. */
internal data class FrameRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
)

/**
 * The receipt frame drawn over the camera preview, and the crop it becomes on the photo (scelta G1 di Alessio). The
 * photo is saved whole: the crop only tells "Rileggi" and the viewer which part to use, and can be changed or removed.
 */
internal object ReceiptFrameGeometry {
    fun frame(
        width: Float,
        height: Float,
    ): FrameRect {
        val frameHeight = height * FRAME_HEIGHT_FRACTION
        // Receipt-shaped also in landscape: never wider than a receipt of that height.
        val frameWidth = minOf(width * FRAME_WIDTH_FRACTION, frameHeight / MIN_FRAME_ASPECT)
        return FrameRect((width - frameWidth) / 2, (height - frameHeight) / 2, frameWidth, frameHeight)
    }

    /**
     * The frame as a crop of the photo, with a small margin so that a receipt touching the frame is not cut. The
     * camera saves what the preview shows; should a phone save more than that (the preview cuts the sides of the
     * picture), the same fractions take a wider part of the photo, which still holds the whole frame.
     * Null when the preview has no size yet.
     */
    fun crop(
        width: Float,
        height: Float,
    ): Crop? {
        if (width <= 0f || height <= 0f) return null
        val frame = frame(width, height)
        return Crop.of(
            left = frame.left / width - MARGIN,
            top = frame.top / height - MARGIN,
            right = (frame.left + frame.width) / width + MARGIN,
            bottom = (frame.top + frame.height) / height + MARGIN,
        )
    }

    /**
     * The crop for a photo of [photo]'s size taken with a preview of the given size. The camera may save the photo
     * turned a quarter from the preview (auto-rotate locked, phone held flat): the frame is centred, so the crop then
     * only swaps its axes. No crop when the preview or the photo is nearly square, or the photo's size is unknown:
     * reading the whole photo is always safe.
     */
    fun cropForPhoto(
        previewWidth: Int,
        previewHeight: Int,
        photo: PhotoSize?,
    ): Crop? {
        if (photo == null || isNearlySquare(previewWidth, previewHeight) || isNearlySquare(photo.width, photo.height)) {
            return null
        }
        val sameWay = (previewHeight > previewWidth) == (photo.height > photo.width)
        return crop(previewWidth.toFloat(), previewHeight.toFloat())?.let { crop ->
            if (sameWay) crop else Crop(left = crop.top, top = crop.left, right = crop.bottom, bottom = crop.right)
        }
    }

    private fun isNearlySquare(
        width: Int,
        height: Int,
    ): Boolean {
        val short = minOf(width, height)
        return short <= 0 || maxOf(width, height).toFloat() / short < MIN_ORIENTED_RATIO
    }

    /** Below this ratio of long to short side it is unclear which way a picture is turned. */
    private const val MIN_ORIENTED_RATIO = 1.1f

    private const val FRAME_WIDTH_FRACTION = 0.8f
    private const val FRAME_HEIGHT_FRACTION = 0.9f
    private const val MIN_FRAME_ASPECT = 1.6f

    /** Fraction of the photo added on every side of the frame. */
    private const val MARGIN = 0.03f
}
