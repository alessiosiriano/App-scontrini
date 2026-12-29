package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.SimilarText

/**
 * Repairs product names printed by a till with a dead column: the same place of every line comes out broken, and
 * the reader sees a gap with a wrong letter on either side ("SCAN SRZA AFFUMICATA" for "SCAMORZA AFFUMICATA",
 * "POLL ) INTERO" for "POLLO INTERO").
 *
 * The receipt must show the fault: most names have the gap at the same position, and several of them become a known
 * word of real product names once the letters around the gap are put right. On any other receipt nothing changes. A
 * name whose word is not known stays as it was read.
 */
internal object BrokenColumn {
    fun repair(
        receipt: ParsedReceipt,
        /** Looked up only for a receipt that shows the fault: the first use loads the words. */
        dictionary: () -> NameExpander? = { NameExpander.shipped },
    ): ParsedReceipt {
        // The same product bought five times is one name, not five names broken at the same place.
        val names = receipt.items.map { it.description }.distinct()
        val gaps = columnOf(names)?.let { column -> names.associateWith { Gap.at(it, column) } }
        val words = if (gaps == null) null else dictionary()
        val repaired =
            if (words == null) {
                emptyMap()
            } else {
                gaps.orEmpty().mapNotNull { (name, gap) -> gap?.let { fix(it, words) }?.let { name to it } }.toMap()
            }
        if (repaired.size < MIN_REPAIRED) return receipt
        return receipt.copy(
            items = receipt.items.map { it.copy(description = repaired[it.description] ?: it.description) },
        )
    }

    /** The position where most names have a gap, if any. */
    private fun columnOf(names: List<String>): Int? {
        val enough = maxOf(MIN_NAMES, (names.size * MOST_NAMES).toInt())
        return COLUMNS
            .map { column -> column to names.count { Gap.at(it, column) != null } }
            .filter { (_, count) -> count >= enough }
            .maxByOrNull { (_, count) -> count }
            ?.first
    }

    /** The name with the broken word replaced by the known word that fits best, or null when there is none. */
    private fun fix(
        gap: Gap,
        words: NameExpander,
    ): String? {
        // "GRAN SUGO": a real space at that position, followed by a word of its own.
        val rightStands =
            (gap.right.length >= MIN_WORD || gap.right in SHORT_WORDS) && words.namesWith(gap.right) >= COMMON
        val soundPair = gap.right in SHORT_WORDS && words.namesWith(gap.left) >= COMMON
        if (rightStands || soundPair) return null
        val start = gap.left.dropLast(1)
        val end = gap.right.drop(1)
        val word =
            words
                .wordsLike(start, end)
                .filter { it.length == gap.left.length + gap.right.length && words.namesWith(it) >= MIN_NAMES_WITH }
                .mapNotNull { word -> gap.mistakes(word)?.let { word to it } }
                .minWithOrNull(compareBy({ it.second }, { -words.namesWith(it.first) }))
                ?.first
        return word?.let { (it + " " + gap.rest).trim() }
    }

    /** A name split at the gap: [left] and [right] are the two halves of the broken word, [rest] the words after. */
    private class Gap(
        val left: String,
        val right: String,
        val rest: String,
    ) {
        /** Letters around the gap read differently from [word], or null when the last one before it cannot be so. */
        fun mistakes(word: String): Int? {
            val before = cost(left.last(), word[left.length - 1])
            val after = cost(right.first(), word[left.length])
            return if (before == UNLIKE) null else before + after
        }

        private fun cost(
            read: Char,
            printed: Char,
        ): Int =
            when {
                read == printed -> 0
                (read to printed) in SimilarText.CONFUSABLE -> 1
                else -> UNLIKE
            }

        companion object {
            fun at(
                name: String,
                column: Int,
            ): Gap? {
                val left = name.take(column).uppercase()
                val broken =
                    name.trimEnd().length > column && left.all { it.isLetter() } && !name[column].isLetterOrDigit()
                if (!broken) return null
                // "POLL) INTERO": no space, the sign itself is what is left of the letter.
                val after = name.substring(column).trimStart()
                return Gap(left, after.substringBefore(' ').uppercase(), after.substringAfter(' ', ""))
            }
        }
    }

    /** Words that follow a whole one in a product name ("FIOR DI LATTE", "PASTA AL PESTO"). */
    private val SHORT_WORDS = setOf("DI", "DA", "AI", "AL", "IN", "CON", "E", "PER")

    /** Before the third letter too little of the word is left to recognise it. */
    private val COLUMNS = 3..15
    private const val MIN_NAMES = 5
    private const val MOST_NAMES = 0.7
    private const val MIN_REPAIRED = 3
    private const val MIN_WORD = 3

    /** Product names holding a word for it to be common, and for it to be known at all. */
    private const val COMMON = 50
    private const val MIN_NAMES_WITH = 3
    private const val UNLIKE = 2
}
