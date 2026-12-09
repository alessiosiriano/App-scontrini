package io.github.alessiosiriano.scontrini.core.ocr

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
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

        /**
         * The fragments as if the receipt had been photographed upright and flat. Three steps:
         * - the whole photo is turned by the direction most lines run in (a photo taken sideways or tilted);
         * - lines running across the others (the edge of another receipt in the photo, a logo printed sideways)
         *   are left out, because a box standing on end spans many rows and glues them together;
         * - each fragment is moved up or down to where its row starts on the left, following the slope of the long
         *   lines around it. A folded or rolled receipt slopes differently in different places, so one angle for
         *   the whole photo is not enough: on a curved part the price at the right edge sits almost a row lower
         *   than the start of its name, and would end up next to the following product.
         */
        fun upright(fragments: List<TiltedFragment>): List<TextFragment> {
            val usable = fragments.filter { it.corners.size == CORNERS }
            val tilt = typicalAngle(usable.map { it.angleDegrees })
            val turn = if (abs(tilt) < MIN_TILT_DEGREES) 0.0 else Math.toRadians(-tilt)
            val turnedTilt = if (turn == 0.0) tilt else 0.0
            val placed =
                usable
                    .map { fragment -> Placed(fragment.text, fragment.corners.map { it.rotated(turn) }) }
                    .filter { abs(difference(it.angle, turnedTilt)) <= MAX_ANGLE_FROM_TYPICAL_DEGREES }
            val left = placed.minOfOrNull { it.minX } ?: 0.0
            val flattened = placed.map { it to it.centerY - it.centerX.minus(left) * localSlope(it, placed) }
            // Moving fragments can make coordinates negative: shift everything back into positive pixels.
            val minX = left
            val minY = flattened.minOfOrNull { (fragment, rowY) -> rowY - fragment.height / 2 } ?: 0.0
            return flattened.map { (fragment, rowY) ->
                TextFragment(
                    text = fragment.text,
                    left = (fragment.minX - minX).roundToInt(),
                    top = (rowY - fragment.height / 2 - minY).roundToInt(),
                    right = (fragment.maxX - minX).roundToInt(),
                    bottom = (rowY + fragment.height / 2 - minY).roundToInt(),
                )
            }
        }

        /**
         * The slope of the printed rows around [fragment]: the median slope of the long lines (mostly product names,
         * whose two ends give a reliable direction) whose centre is within a few rows above or below it. A short
         * fragment such as a price is too short to tell its own slope.
         */
        private fun localSlope(
            fragment: Placed,
            all: List<Placed>,
        ): Double {
            val reach = fragment.height * NEIGHBOUR_ROWS
            val slopes =
                all
                    .filter { it.isLong && abs(it.centerY - fragment.centerY) <= reach }
                    .map { it.slope }
                    .sorted()
            return if (slopes.isEmpty()) 0.0 else slopes[slopes.size / 2]
        }

        /** A fragment after turning the photo, with what the rows are rebuilt from. */
        private class Placed(
            val text: String,
            corners: List<Point>,
        ) {
            private val dx = corners[1].x - corners[0].x
            private val dy = corners[1].y - corners[0].y

            /** Height of the text itself, not of the box around a sloping line, which grows with its length. */
            val height: Double = hypot(corners[3].x - corners[0].x, corners[3].y - corners[0].y)
            val width: Double = hypot(dx, dy)
            val angle: Double = Math.toDegrees(atan2(dy, dx))
            val slope: Double = if (dx == 0.0) 0.0 else dy / dx
            val minX: Double = corners.minOf { it.x }
            val maxX: Double = corners.maxOf { it.x }
            val centerX: Double = corners.sumOf { it.x } / corners.size
            val centerY: Double = corners.sumOf { it.y } / corners.size
            val isLong: Boolean get() = width >= height * LONG_LINE_RATIO && dx > 0
        }

        /**
         * A line more than this off the receipt's direction runs across it: text on the edge of another receipt
         * or of the paper roll, a logo printed sideways.
         */
        private const val MAX_ANGLE_FROM_TYPICAL_DEGREES = 30.0

        /** How many rows (in text heights) above and below a fragment the slope of its row is taken from. */
        private const val NEIGHBOUR_ROWS = 3.0

        /** A line at least this many times longer than high tells its slope reliably. */
        private const val LONG_LINE_RATIO = 4.0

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
            val differences = degrees.map { difference(it, mean) }.sorted()
            return mean + differences[differences.size / 2]
        }

        /** From [b] to [a] the short way round, between -180° and 180°. */
        private fun difference(
            a: Double,
            b: Double,
        ): Double = ((a - b) % FULL_TURN + FULL_TURN + HALF_TURN) % FULL_TURN - HALF_TURN

        private fun Point.rotated(radians: Double): Point =
            if (radians == 0.0) {
                this
            } else {
                Point(x * cos(radians) - y * sin(radians), x * sin(radians) + y * cos(radians))
            }
    }
}
