package io.github.alessiosiriano.scontrini.core.ocr

import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * A line found by the OCR engine with its four corners in image pixels, in reading order: top-left, top-right,
 * bottom-right, bottom-left of the text as written. On a photo taken sideways or tilted, the text runs at an
 * angle, which the corners show and a plain bounding box hides.
 */
data class TiltedFragment(
    val text: String,
    val corners: List<Point>,
) {
    data class Point(
        val x: Double,
        val y: Double,
    )

    /** Direction of the text in degrees, clockwise from left-to-right: 90 when it runs downwards. */
    internal val angleDegrees: Double
        get() = Math.toDegrees(atan2(corners[1].y - corners[0].y, corners[1].x - corners[0].x))

    companion object {
        /**
         * Below this tilt the rows are rebuilt from the boxes as they are: turning them would only blur them. Above
         * it (a photo taken sideways, or clearly tilted), every fragment is turned upright first, otherwise the rows
         * become columns and a whole column of names ends up on one line.
         */
        private const val MIN_TILT_DEGREES = 10.0

        /** The fragments as if the receipt had been photographed upright. */
        fun upright(fragments: List<TiltedFragment>): List<TextFragment> {
            val usable = fragments.filter { it.corners.size == CORNERS }
            val tilt = typicalAngle(usable.map { it.angleDegrees })
            val turn = if (kotlin.math.abs(tilt) < MIN_TILT_DEGREES) 0.0 else Math.toRadians(-tilt)
            val turned = usable.map { fragment -> fragment.text to fragment.corners.map { it.rotated(turn) } }
            // Turning can make coordinates negative: shift everything back into positive pixels.
            val minX = turned.flatMap { it.second }.minOfOrNull { it.x } ?: 0.0
            val minY = turned.flatMap { it.second }.minOfOrNull { it.y } ?: 0.0
            return turned.map { (text, points) ->
                TextFragment(
                    text = text,
                    left = (points.minOf { it.x } - minX).roundToInt(),
                    top = (points.minOf { it.y } - minY).roundToInt(),
                    right = (points.maxOf { it.x } - minX).roundToInt(),
                    bottom = (points.maxOf { it.y } - minY).roundToInt(),
                )
            }
        }

        private const val CORNERS = 4
        private const val HALF_TURN = 180.0
        private const val FULL_TURN = 360.0

        /**
         * The direction most lines run in. The mean of directions (where -179° and 179° are close, not opposite) is
         * only a starting point; the median of each angle's difference from it decides, so that a few stray lines
         * (text in the margin, another sheet in the photo) do not tilt the whole receipt.
         */
        private fun typicalAngle(degrees: List<Double>): Double {
            if (degrees.isEmpty()) return 0.0
            val radians = degrees.map(Math::toRadians)
            val mean = Math.toDegrees(atan2(radians.sumOf { sin(it) }, radians.sumOf { cos(it) }))
            val differences = degrees.map { ((it - mean + FULL_TURN + HALF_TURN) % FULL_TURN) - HALF_TURN }.sorted()
            return mean + differences[differences.size / 2]
        }

        private fun Point.rotated(radians: Double): Point =
            if (radians == 0.0) {
                this
            } else {
                Point(x * cos(radians) - y * sin(radians), x * sin(radians) + y * cos(radians))
            }
    }
}
