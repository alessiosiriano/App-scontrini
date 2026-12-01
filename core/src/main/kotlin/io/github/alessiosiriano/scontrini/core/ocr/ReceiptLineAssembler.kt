package io.github.alessiosiriano.scontrini.core.ocr

import kotlin.math.abs

/**
 * Rebuilds the printed rows of a receipt from OCR fragments.
 *
 * OCR engines group text in blocks, so on a receipt the product names and the price column often come out as
 * separate blocks ("LATTE", "PANE", ... followed by "1,29", "2,10", ...). This puts each fragment back on the
 * row where it was printed, reading rows top to bottom and fragments left to right, so that every output line
 * looks like the printed one ("LATTE 1,29").
 */
object ReceiptLineAssembler {
    /**
     * A fragment joins a row when its vertical centre is closer to the row's centre than this fraction of the
     * taller of the two (row average height or fragment height). Half a line keeps neighbouring rows apart
     * while tolerating a slightly tilted photo; using the taller one keeps small punctuation and big
     * double-height text (e.g. "TOTALE") on their row.
     */
    private const val SAME_ROW_TOLERANCE = 0.5

    fun assemble(fragments: List<TextFragment>): List<String> {
        // Fragments are visited top to bottom, so each one can only belong to the last row opened.
        val rows = mutableListOf<MutableList<TextFragment>>()
        for (fragment in fragments.filter { it.text.isNotBlank() }.sortedBy { it.centerY }) {
            val row = rows.lastOrNull()
            if (row != null && row.belongsTogetherWith(fragment)) {
                row += fragment
            } else {
                rows += mutableListOf(fragment)
            }
        }
        return rows.map { row -> row.sortedBy { it.left }.joinToString(" ") { it.text.trim() } }
    }

    private fun List<TextFragment>.belongsTogetherWith(fragment: TextFragment): Boolean {
        val rowCenter = sumOf { it.centerY } / size
        val rowHeight = sumOf { it.height }.toDouble() / size
        val reference = maxOf(rowHeight, fragment.height.toDouble(), 1.0)
        return abs(fragment.centerY - rowCenter) <= reference * SAME_ROW_TOLERANCE
    }
}
