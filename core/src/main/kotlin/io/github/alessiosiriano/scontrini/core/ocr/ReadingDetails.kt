package io.github.alessiosiriano.scontrini.core.ocr

import kotlin.math.roundToInt

/**
 * The details of a reading: every line the OCR engine found, with its four corners in the image that was read
 * (the photo as framed and turned by the user, possibly scaled down), exactly what the rows are rebuilt from.
 * Kept next to each photo and added to the backup (choice of Alessio, 2026-12-09), so that a receipt read badly can be checked again
 * on a computer exactly as the phone saw it, without the photo: how the rows are rebuilt depends on where the
 * text is, which the text alone does not tell.
 *
 * One line per fragment: the eight corner coordinates in whole pixels, a tab, then the text.
 */
object ReadingDetails {
    fun write(fragments: List<TiltedFragment>): String =
        fragments.joinToString("") { fragment ->
            val corners = fragment.corners.joinToString(" ") { "${it.x.roundToInt()} ${it.y.roundToInt()}" }
            "$corners\t${fragment.text.replace(BREAKS, " ")}\n"
        }

    /** The fragments written by [write]; lines that cannot be read are skipped. */
    fun read(text: String): List<TiltedFragment> =
        text.lines().mapNotNull { line ->
            val (numbers, words) = line.split('\t', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
            val values = numbers.split(' ').mapNotNull { it.toDoubleOrNull() }
            if (values.size != COORDINATES) return@mapNotNull null
            TiltedFragment(words, values.chunked(2) { (x, y) -> TiltedFragment.Point(x, y) })
        }

    private const val COORDINATES = 8
    private val BREAKS = Regex("""[\t\r\n]+""")
}
