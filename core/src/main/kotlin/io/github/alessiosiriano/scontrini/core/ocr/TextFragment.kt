package io.github.alessiosiriano.scontrini.core.ocr

/**
 * A piece of text found by the OCR engine, with its bounding box in image pixels
 * (origin in the top-left corner, y growing downwards).
 */
data class TextFragment(
    val text: String,
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    init {
        require(right >= left && bottom >= top) { "Invalid bounding box: ($left, $top, $right, $bottom)" }
    }

    val height: Int get() = bottom - top

    val centerY: Double get() = (top + bottom) / 2.0
}
