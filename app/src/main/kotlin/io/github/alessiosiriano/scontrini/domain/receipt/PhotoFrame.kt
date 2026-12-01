package io.github.alessiosiriano.scontrini.domain.receipt

/**
 * How the user turned and cropped a receipt photo. The photo file itself is never changed (choice of Alessio):
 * the frame is applied when the photo is shown and when its text is read, and can be undone at any time.
 *
 * [quarterTurns] is the clockwise rotation in steps of 90 degrees (0 to 3). [crop] is the part kept, measured on the
 * photo already turned, or null for the whole photo.
 */
data class PhotoFrame(
    val quarterTurns: Int = 0,
    val crop: Crop? = null,
) {
    init {
        require(quarterTurns in 0 until TURNS) { "quarterTurns must be 0 to 3, was $quarterTurns" }
    }

    val isNone: Boolean get() = quarterTurns == 0 && crop == null

    /** Turned a further 90 degrees clockwise; the crop turns with the photo and keeps the same part of it. */
    fun turnedClockwise(): PhotoFrame = PhotoFrame((quarterTurns + 1) % TURNS, crop?.turnedClockwise())

    companion object {
        const val TURNS = 4
        val NONE = PhotoFrame()
    }
}

/** A rectangle as fractions of the photo's width and height, from 0 (left or top) to 1 (right or bottom). */
data class Crop(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
) {
    init {
        require(left in 0f..1f && top in 0f..1f && right in 0f..1f && bottom in 0f..1f) { "Crop outside the photo" }
        require(right > left && bottom > top) { "Empty crop" }
    }

    val isWhole: Boolean get() = left == 0f && top == 0f && right == 1f && bottom == 1f

    /** A point (x, y) of the photo goes to (1 - y, x) when the photo turns clockwise. */
    fun turnedClockwise(): Crop = Crop(left = 1f - bottom, top = left, right = 1f - top, bottom = right)

    companion object {
        /** A crop from values that may be out of order or outside the photo, or null if nothing would remain. */
        fun of(
            left: Float,
            top: Float,
            right: Float,
            bottom: Float,
        ): Crop? {
            val l = minOf(left, right).coerceIn(0f, 1f)
            val r = maxOf(left, right).coerceIn(0f, 1f)
            val t = minOf(top, bottom).coerceIn(0f, 1f)
            val b = maxOf(top, bottom).coerceIn(0f, 1f)
            return if (r - l < MIN_SIZE || b - t < MIN_SIZE) null else Crop(l, t, r, b)
        }

        /** Below this a crop is surely a mistake: a few percent of the photo hold no readable receipt. */
        const val MIN_SIZE = 0.05f
    }
}
