package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/** Where two pieces are joined: rows left out at the end of the upper piece and at the start of the lower one. */
internal data class Seam(
    val upperDrop: Int,
    val lowerDrop: Int,
    /** Found from prices alone, or past several spoiled edge rows: trusted only when the total confirms it. */
    val fromPrices: Boolean = false,
    /** Found from prices, but so many and so varied that no chance can explain them: needs no total to confirm it. */
    val certain: Boolean = false,
)

/**
 * The possible seams between two pieces, the most likely first: the rows read alike in both, then the runs of
 * equal prices (OCR reads prices much better than names, and still finds them when a name was moved to the wrong
 * price at the edge of a photo), and last no overlap at all.
 */
internal object PieceSeams {
    fun candidates(
        upper: List<String>,
        lower: List<String>,
    ): List<Seam> =
        (
            listOfNotNull(sameRows(upper, lower)) + samePrices(upper, lower) +
                pastSpoiledEdges(upper, lower) +
                Seam(0, 0)
        ).distinct()

    /**
     * Rows read alike in both photos, past several spoiled rows at the edges: where the paper bends or the photo cuts
     * it, the last rows of the upper photo and the first ones of the lower photo can be glued together, cut or moved
     * to the wrong price, while the rows just inside read well in both. Leaving out that many rows needs a longer
     * match, and the total must confirm it, so the few best matches are all offered to it.
     */
    private fun pastSpoiledEdges(
        upper: List<String>,
        lower: List<String>,
    ): List<Seam> =
        (minOf(MAX_ROWS_PAST_SPOILED_EDGES, upper.size, lower.size) downTo MIN_ROWS_PAST_SPOILED_EDGES)
            .asSequence()
            .flatMap { rows ->
                DEEP_CUTS
                    .asSequence()
                    .filter { (cutUpper, cutLower) -> rows + cutUpper <= upper.size && rows + cutLower <= lower.size }
                    .filter { (cutUpper, cutLower) ->
                        val end = upper.size - cutUpper
                        (0 until rows).all { i -> sameRow(upper[end - rows + i], lower[cutLower + i]) } &&
                            !extends(upper, lower, end, cutLower, rows)
                    }.map { (cutUpper, cutLower) -> Seam(cutUpper, cutLower + rows, fromPrices = true) }
            }.distinct()
            .take(MAX_PRICE_RUNS)
            .toList()

    /**
     * The longest run of rows ending [upper] (maybe before its last, cut row) that also starts [lower] (maybe after
     * its first, cut row). Leaving out a cut row needs at least two matching rows, so that one common row such as
     * "SUBTOTALE" is not taken for an overlap.
     */
    private fun sameRows(
        upper: List<String>,
        lower: List<String>,
    ): Seam? =
        (minOf(MAX_OVERLAP_ROWS, upper.size, lower.size) downTo 1).firstNotNullOfOrNull { rows ->
            CUTS
                .filter { (cutUpper, cutLower) -> cutUpper + cutLower == 0 || rows >= MIN_ROWS_WITH_CUT }
                .filter { (cutUpper, cutLower) -> rows + cutUpper <= upper.size && rows + cutLower <= lower.size }
                .firstOrNull { (cutUpper, cutLower) ->
                    val end = upper.size - cutUpper
                    (0 until rows).all { i -> sameRow(upper[end - rows + i], lower[cutLower + i]) }
                }?.let { (cutUpper, cutLower) -> Seam(upperDrop = cutUpper, lowerDrop = cutLower + rows) }
        }

    /**
     * Runs of at least two prices ending [upper] (maybe before a cut last price) that also start [lower] (maybe
     * after a cut first price), the longest first. A long run may have one price read differently. Each run gives two
     * seams: the rows of the run taken from the lower piece, then from the upper one. The edge of either photo may
     * be the one that bent and moved prices to the wrong names; the total decides which.
     */
    private fun samePrices(
        upper: List<String>,
        lower: List<String>,
    ): List<Seam> {
        val up = prices(upper)
        val low = prices(lower)
        val runs =
            (minOf(MAX_OVERLAP_ROWS, up.size, low.size) downTo MIN_PRICES).flatMap { rows ->
                CUTS
                    .filter { (cutUpper, cutLower) -> rows + cutUpper <= up.size && rows + cutLower <= low.size }
                    .filter { (cutUpper, cutLower) ->
                        val start = up.size - cutUpper - rows
                        val misread = (0 until rows).count { up[start + it].second != low[cutLower + it].second }
                        misread == 0 || (misread == 1 && rows >= MIN_PRICES_WITH_MISREAD)
                    }.map { (cutUpper, cutLower) ->
                        val start = up.size - cutUpper - rows
                        val values =
                            up
                                .subList(start, start + rows)
                                .map { it.second }
                                .distinct()
                                .size
                        PriceRun(start, cutLower, rows, certain = values >= CERTAIN_PRICES)
                    }
            }
        return runs
            .take(MAX_PRICE_RUNS)
            .flatMap { run -> listOf(lowerRows(upper, lower, up, low, run), upperRows(upper, up, low, run)) }
            .distinct()
    }

    /** The run's rows from the lower piece. Rows before the first price of the upper piece (the header) stay. */
    private fun lowerRows(
        upper: List<String>,
        lower: List<String>,
        up: List<Pair<Int, EuroAmount>>,
        low: List<Pair<Int, EuroAmount>>,
        run: PriceRun,
    ): Seam {
        val keep = if (run.upperStart > 0) up[run.upperStart - 1].first + 1 else firstRowOf(upper, up.first().first)
        return Seam(
            upper.size - keep,
            firstRowOf(lower, low[run.lowerStart].first),
            fromPrices = true,
            certain = run.certain,
        )
    }

    /** The run's rows from the upper piece: the lower one starts after the run's last price. */
    private fun upperRows(
        upper: List<String>,
        up: List<Pair<Int, EuroAmount>>,
        low: List<Pair<Int, EuroAmount>>,
        run: PriceRun,
    ): Seam {
        val upperEnd = up[run.upperStart + run.rows - 1].first + 1
        val lowerEnd = low[run.lowerStart + run.rows - 1].first + 1
        return Seam(upper.size - upperEnd, lowerEnd, fromPrices = true, certain = run.certain)
    }

    private data class PriceRun(
        val upperStart: Int,
        val lowerStart: Int,
        val rows: Int,
        val certain: Boolean,
    )

    /** The row of a price, or the row before when the price stands alone below its name. */
    private fun firstRowOf(
        lines: List<String>,
        priceRow: Int,
    ): Int {
        val alone = lines[priceRow].none { it.isLetter() }
        return if (alone && priceRow > 0 && PricedLine.of(lines[priceRow - 1]).price == null) priceRow - 1 else priceRow
    }

    /** The rows with a readable price, with that price. */
    private fun prices(lines: List<String>): List<Pair<Int, EuroAmount>> =
        lines.mapIndexedNotNull { row, line ->
            // Only to find the seam: two stray letters after a price at a photo's edge ("6,49 RD"). The receipt
            // itself is never read this way, where "0,75 LT" is a size, not a price.
            (PricedLine.of(line).price ?: PricedLine.of(line.replace(EDGE_SPECKS, "")).price)?.let { row to it }
        }

    private val EDGE_SPECKS = Regex("""(?<=\d)\s+[A-Z]{2}$""")

    /** The same printed row read twice: equal ignoring case and spaces, or one OCR mistake apart if long enough. */
    fun sameRow(
        a: String,
        b: String,
    ): Boolean {
        val x = a.compact()
        val y = b.compact()
        val closeEnough = minOf(x.length, y.length) >= FUZZY_MIN_LENGTH && OcrText.editDistanceAtMostOne(x, y)
        return x.isNotEmpty() && (x == y || closeEnough)
    }

    private fun String.compact(): String = filterNot { it.isWhitespace() }.uppercase()

    /** Rows left out at the edges, tried in this order: none first. */
    private val CUTS = listOf(0 to 0, 1 to 0, 0 to 1, 1 to 1)

    /** Spoiled rows left out at either edge, fewest first, beyond the single cut row of [CUTS]. */
    private val DEEP_CUTS =
        (0..MAX_SPOILED_EDGE_ROWS)
            .flatMap { up -> (0..MAX_SPOILED_EDGE_ROWS).map { low -> up to low } }
            .filter { (up, low) -> maxOf(up, low) > 1 }
            .sortedBy { (up, low) -> up + low }

    private const val MAX_SPOILED_EDGE_ROWS = 10
    private const val MIN_ROWS_PAST_SPOILED_EDGES = 3

    /** Tried with every pair of [DEEP_CUTS]: kept low to stay quick; longer overlaps are found from their prices. */
    private const val MAX_ROWS_PAST_SPOILED_EDGES = 20
    private const val MAX_OVERLAP_ROWS = 60
    private const val MIN_ROWS_WITH_CUT = 2
    private const val FUZZY_MIN_LENGTH = 6
    private const val MIN_PRICES = 2
    private const val MIN_PRICES_WITH_MISREAD = 4
    private const val MAX_PRICE_RUNS = 3

    /** Different amounts in a run for it to be [Seam.certain]. */
    private const val CERTAIN_PRICES = 6
}

/**
 * Whether the match of [rows] rows ending at [end] in [upper] and starting at [start] in [lower] goes on towards
 * the edges: then it is only part of a longer overlap, the same join as a shorter cut, not spoiled rows.
 */
private fun extends(
    upper: List<String>,
    lower: List<String>,
    end: Int,
    start: Int,
    rows: Int,
): Boolean {
    val down = end < upper.size && start + rows < lower.size && PieceSeams.sameRow(upper[end], lower[start + rows])
    val up = start > 0 && end - rows > 0 && PieceSeams.sameRow(upper[end - rows - 1], lower[start - 1])
    return down || up
}
