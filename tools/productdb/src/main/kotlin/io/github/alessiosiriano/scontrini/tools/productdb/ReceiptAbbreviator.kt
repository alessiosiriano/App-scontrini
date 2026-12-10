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
    ): String = build(name, brand).first

    /**
     * A receipt-like line and the readable name it stands for: the words of [brand] and [name] that are still on the
     * line, in its order, in lower case with accents ("PROSC.CRUDO DI P" -> "Prosciutto crudo di parma"). Null when
     * the words cannot be matched back (a letter the receipt alphabet does not have).
     */
    fun pair(
        name: String,
        brand: String,
    ): Pair<String, String>? {
        val (line, kept) = build(name, brand)
        val readable = kept.takeIf { it.isNotEmpty() } ?: return null
        return line to readable.joinToString(" ").replaceFirstChar { it.uppercase() }
    }

    /** The line, and the readable words it still shows. */
    private fun build(
        name: String,
        brand: String,
    ): Pair<String, List<String>> {
        val nameWords = words(name)
        val brandWords = words(brand.substringBefore(',')).take(MAX_BRAND_WORDS)
        val nameReadable = readable(name).takeIf { it.size == nameWords.size }
        val brandReadable =
            readable(brand.substringBefore(',')).take(MAX_BRAND_WORDS).takeIf {
                it.size ==
                    brandWords.size
            }
        val (ordered, readableOrder) =
            when {
                brandWords.isEmpty() || nameWords.any { it in brandWords } -> {
                    nameWords to nameReadable
                }

                random.nextDouble() < BRAND_FIRST -> {
                    (brandWords + nameWords) to
                        brandReadable?.plus(nameReadable.orEmpty())
                }

                random.nextDouble() < BRAND_LAST -> {
                    (nameWords + brandWords) to
                        nameReadable?.plus(brandReadable.orEmpty())
                }

                else -> {
                    nameWords to nameReadable
                }
            }
        val shortened = ordered.mapIndexed { index, word -> shorten(word, first = index == 0) }
        val width = WIDTHS.random(random)
        val full = shortened.joinToString(" ")
        val joined = if (full.length > width) full.take(width).trimEnd() else full
        // Words that start before the cut are on the line, even when cut themselves.
        var start = 0
        val shown =
            shortened.count { word ->
                (start < joined.length).also { start += word.length + 1 }
            }
        val kept =
            readableOrder
                ?.takeIf { it.size == ordered.size }
                ?.take(shown)
                .orEmpty()
        return misread(joined) to kept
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

        /** The same words as [words], in lower case with accents kept. */
        fun readable(text: String): List<String> =
            text
                .lowercase()
                .split(Regex("[^\\p{L}0-9,%]+"))
                .filter { it.isNotEmpty() }

        fun words(text: String): List<String> =
            Normalizer
                .normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .uppercase()
                .split(Regex("[^A-Z0-9,%]+"))
                .filter { it.isNotEmpty() }
    }
}
