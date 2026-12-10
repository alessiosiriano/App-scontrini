package io.github.alessiosiriano.scontrini.tools.productdb

import java.text.Normalizer
import kotlin.random.Random

/**
 * Writes a product name the way a supermarket receipt prints it, read by the phone: upper case, brand often first,
 * cut to the width of the receipt, words shortened ("LENT.GIGANTI"), vowels dropped ("PRSCTT"), and a few letters
 * misread by the reader (O as 0, E as F). Used to teach [io.github.alessiosiriano.scontrini.core.category.CategoryModel]
 * what receipts look like, since no public database has receipt texts.
 */
class ReceiptAbbreviator(
    private val random: Random,
) {
    /** One receipt-like line for [name] of [brand] (may be blank). */
    fun line(
        name: String,
        brand: String,
    ): String {
        val nameWords = words(name)
        val brandWords = words(brand.substringBefore(',')).take(MAX_BRAND_WORDS)
        val ordered =
            when {
                brandWords.isEmpty() || nameWords.any { it in brandWords } -> nameWords
                random.nextDouble() < BRAND_FIRST -> brandWords + nameWords
                random.nextDouble() < BRAND_LAST -> nameWords + brandWords
                else -> nameWords
            }
        val shortened = ordered.mapIndexed { index, word -> shorten(word, first = index == 0) }
        val width = WIDTHS.random(random)
        val joined = shortened.joinToString(" ").let { if (it.length > width) it.take(width).trimEnd() else it }
        return misread(joined)
    }

    private fun shorten(
        word: String,
        first: Boolean,
    ): String {
        if (word.length <= KEEP_SHORT || word.any { it.isDigit() }) return word
        val roll = random.nextDouble()
        // The first word is the product: receipts shorten it less.
        val keep = if (first) KEEP_FIRST else KEEP_OTHER
        return when {
            roll < keep -> word
            roll < keep + CUT -> word.take(random.nextInt(MIN_CUT, minOf(MAX_CUT, word.length - 1) + 1)) + dot()
            else -> withoutVowels(word)
        }
    }

    private fun dot(): String = if (random.nextDouble() < DOT) "." else ""

    private fun withoutVowels(word: String): String =
        word.first() + word.drop(1).filter { it !in VOWELS }.take(random.nextInt(MIN_CUT, MAX_CUT + 1))

    private fun misread(text: String): String =
        String(
            CharArray(text.length) { index ->
                val char = text[index]
                val swaps = MISREADS[char]
                if (swaps != null && random.nextDouble() < MISREAD) swaps.random(random) else char
            },
        )

    private companion object {
        val WIDTHS = listOf(18, 20, 20, 22, 24, 30)
        const val MAX_BRAND_WORDS = 2
        const val BRAND_FIRST = 0.35
        const val BRAND_LAST = 0.3
        const val KEEP_SHORT = 4
        const val KEEP_FIRST = 0.6
        const val KEEP_OTHER = 0.35
        const val CUT = 0.45
        const val MIN_CUT = 3
        const val MAX_CUT = 6
        const val DOT = 0.6
        const val MISREAD = 0.03
        const val VOWELS = "AEIOU"
        val MISREADS =
            mapOf(
                'O' to listOf('0', 'D', 'Q'),
                'I' to listOf('1', 'L', 'T'),
                'E' to listOf('F', 'C'),
                'S' to listOf('5'),
                'B' to listOf('8'),
                'U' to listOf('V'),
                'N' to listOf('M'),
                'M' to listOf('N'),
                'L' to listOf('I'),
            )

        fun words(text: String): List<String> =
            Normalizer
                .normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .uppercase()
                .split(Regex("[^A-Z0-9,%]+"))
                .filter { it.isNotEmpty() }
    }
}
