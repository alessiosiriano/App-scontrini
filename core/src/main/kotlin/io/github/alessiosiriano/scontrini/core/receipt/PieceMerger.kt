package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import kotlin.math.abs

/**
 * Joins the texts of a long receipt photographed in pieces, from the top down (scelta M1 di Alessio). Each photo
 * should repeat the last rows of the one before: the rows seen twice where two pieces meet are kept once.
 *
 * Where two pieces meet there are often several possible seams (the same rows read a little differently, prices
 * moved to the wrong name at the bottom edge of a photo). Every seam that [PieceSeams] finds is tried, and the
 * receipt's own total decides (scelta A di Alessio, 2026-12-01): the join whose items add up to the total, or come
 * closest, wins. Without a readable total the most likely seam is taken.
 */
object PieceMerger {
    fun merge(pieces: List<List<String>>): List<String> = join(pieces).lines

    fun join(pieces: List<List<String>>): JoinedPieces {
        val kept = pieces.map { lines -> lines.filter { it.isNotBlank() } }.filter { it.isNotEmpty() }
        return if (kept.size < 2) JoinedPieces(kept.flatten()) else joinAll(kept)
    }

    private fun joinAll(pieces: List<List<String>>): JoinedPieces {
        val seamChoices = pieces.zipWithNext { upper, lower -> PieceSeams.candidates(upper, lower) }
        // Without a total only many equal prices in a row can confirm a seam found from prices (two items at 0,85 in
        // photos that do not overlap): then that one, or the rows read alike, or else no overlap.
        val safeSeams =
            seamChoices.map { seams -> seams.firstOrNull { it.certain } ?: seams.first { !it.fromPrices } }
        val safe = assemble(pieces, safeSeams) ?: pieces.flatten()
        val total = ReceiptParser.parseAsRead(safe.joinToString("\n")).total
        if (total == null) return JoinedPieces(safe, withoutRepeats(pieces, seamChoices, safeSeams))
        val joins = combinations(seamChoices).mapNotNull { seams -> assemble(pieces, seams) }
        return JoinedPieces(closestTo(total, joins) ?: safe)
    }

    /**
     * With no total to decide, where [safeSeams] found no overlap but some prices are the same on both sides: the
     * pieces joined there, for the user to choose. Null when there is no doubt.
     */
    private fun withoutRepeats(
        pieces: List<List<String>>,
        seamChoices: List<List<Seam>>,
        safeSeams: List<Seam>,
    ): List<String>? {
        val likely =
            safeSeams.zip(seamChoices) { safe, seams ->
                if (safe == NO_OVERLAP) seams.firstOrNull { it.fromPrices } ?: safe else safe
            }
        return if (likely == safeSeams) null else assemble(pieces, likely)
    }

    /** The first join whose items match [total], else the closest one. */
    private fun closestTo(
        total: EuroAmount,
        joins: Sequence<List<String>>,
    ): List<String>? {
        var closest: Pair<List<String>, Long>? = null
        for (join in joins) {
            val gap = abs((ReceiptParser.parseAsRead(join.joinToString("\n")).itemsSum - total).cents)
            if (gap == 0L) return join
            if (closest == null || gap < closest.second) closest = join to gap
        }
        return closest?.first
    }

    /** Every piece cut by the seams on both its sides, or null when two seams overlap inside a piece. */
    private fun assemble(
        pieces: List<List<String>>,
        seams: List<Seam>,
    ): List<String>? {
        val parts =
            pieces.mapIndexed { i, piece ->
                val start = if (i > 0) seams[i - 1].lowerDrop else 0
                val end = piece.size - (if (i < seams.size) seams[i].upperDrop else 0)
                if (start > end) null else piece.subList(start, end)
            }
        return if (parts.any { it == null }) null else parts.flatMap { it.orEmpty() }
    }

    /**
     * One choice from each list, the most likely first: ordered by how far down their lists the choices are, so
     * that every seam gets its first alternatives tried before any far-fetched mix. At most [MAX_JOINS], since each
     * try reads the whole receipt again.
     */
    private fun combinations(choices: List<List<Seam>>): Sequence<List<Seam>> =
        (0..choices.sumOf { it.size - 1 })
            .asSequence()
            .flatMap { depth -> picks(choices.map { it.size }, depth) }
            .take(MAX_JOINS)
            .map { picks -> picks.mapIndexed { seam, pick -> choices[seam][pick] } }

    /** Every way to pick one index below each size, with indices adding up to [depth]; built lazily. */
    private fun picks(
        sizes: List<Int>,
        depth: Int,
    ): Sequence<List<Int>> =
        if (sizes.isEmpty()) {
            if (depth == 0) sequenceOf(emptyList()) else emptySequence()
        } else {
            (0..minOf(depth, sizes.first() - 1)).asSequence().flatMap { pick ->
                picks(sizes.drop(1), depth - pick).map { listOf(pick) + it }
            }
        }

    private const val MAX_JOINS = 64
    private val NO_OVERLAP = Seam(0, 0)
}

/** The text of a long receipt's pieces, joined by [PieceMerger]. */
data class JoinedPieces(
    val lines: List<String>,
    /**
     * Set when some of [lines] may be there twice and nothing on the receipt can tell: the text without them. The
     * user decides (scelta di Alessio, 2026-12-29).
     */
    val withoutRepeats: List<String>? = null,
)
