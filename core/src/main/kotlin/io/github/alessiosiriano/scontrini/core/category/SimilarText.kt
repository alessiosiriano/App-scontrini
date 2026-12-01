package io.github.alessiosiriano.scontrini.core.category

/**
 * How far apart two product keys are, for finding a product the user already corrected when a new receipt reads it
 * a little differently. Mistakes typical of the reader are cheap: letters it often confuses ("MOZZARFLLA" for
 * "MOZZARELLA", "SCOTTFX" for "SCOTTEX") and a space added or lost ("SOTTI LETTE"). Any other difference is
 * expensive and at most one is allowed, because that is how variants of a product differ ("COTTO" and "CRUDO",
 * "PESCA" and "PERA").
 */
internal object SimilarText {
    /** Keys shorter than this are matched only by [ProductKey.isCloseTo]: a few letters say too little. */
    private const val MIN_LENGTH = 8

    private const val CHEAP = 1
    private const val FULL = 4

    /** Cheap mistakes allowed on top of one full one: one every [LETTERS_PER_CHEAP] letters, at most [MAX_CHEAP]. */
    private const val LETTERS_PER_CHEAP = 5
    private const val MAX_CHEAP = 3

    /** Pairs of letters a receipt printer and the reader mix up. */
    private val CONFUSABLE: Set<Pair<Char, Char>> =
        listOf("EF", "IL", "IT", "OD", "OQ", "OC", "CG", "UV", "MN", "HN", "BE", "BR", "PR", "KX")
            .flatMap { listOf(it[0] to it[1], it[1] to it[0]) }
            .toSet()

    /**
     * Distance between [a] and [b] (a cheap mistake is 1, any other 4), or null when they are too different to be
     * the same product, or too short to tell.
     */
    fun distance(
        a: ProductKey,
        b: ProductKey,
    ): Int? {
        val x = a.value
        val y = b.value
        val longest = maxOf(x.length, y.length)
        val shortest = minOf(x.length, y.length)
        val allowed = FULL + minOf(longest / LETTERS_PER_CHEAP, MAX_CHEAP) * CHEAP
        // Each letter of length difference costs at least a cheap mistake: skip the comparison when it is too much.
        val worthComparing = shortest >= MIN_LENGTH && (longest - shortest) * CHEAP <= allowed
        return if (worthComparing) weightedDistance(x, y).takeIf { it <= allowed } else null
    }

    private fun weightedDistance(
        x: String,
        y: String,
    ): Int {
        var previous = IntArray(y.length + 1)
        var current = IntArray(y.length + 1)
        for (j in 1..y.length) previous[j] = previous[j - 1] + indel(y[j - 1])
        for (i in 1..x.length) {
            current[0] = previous[0] + indel(x[i - 1])
            for (j in 1..y.length) {
                val replace = previous[j - 1] + substitution(x[i - 1], y[j - 1])
                current[j] = minOf(replace, previous[j] + indel(x[i - 1]), current[j - 1] + indel(y[j - 1]))
            }
            val swap = previous
            previous = current
            current = swap
        }
        return previous[y.length]
    }

    private fun indel(c: Char): Int = if (c == ' ') CHEAP else FULL

    private fun substitution(
        p: Char,
        q: Char,
    ): Int =
        when {
            p == q -> 0
            (p to q) in CONFUSABLE -> CHEAP
            else -> FULL
        }
}
