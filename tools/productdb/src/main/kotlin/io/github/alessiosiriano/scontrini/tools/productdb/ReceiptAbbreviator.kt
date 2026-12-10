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
        val readable = original(kept).takeIf { it.isNotEmpty() } ?: return null
        return line to readable.replaceFirstChar { it.uppercase() }
    }

    /** The line, and the readable words it still shows. */
    private fun build(
        name: String,
        brand: String,
    ): Pair<String, List<Piece>> {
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

    /** A word of a name or brand, where it stands in the text it comes from. */
    private class Piece(
        val text: String,
        val start: Int,
        val end: Int,
    )

    /**
     * The kept words as the database writes them, apostrophes and hyphens included ("Pasta all'uovo", "Coca-Cola"):
     * each run of words from the same text is copied whole. Names written in capitals only are put in lower case.
     */
    private fun original(kept: List<Piece>): String {
        val runs = mutableListOf<MutableList<Piece>>()
        kept.forEach { piece ->
            val last = runs.lastOrNull()?.last()
            if (last != null && last.text === piece.text && last.end <= piece.start) {
                runs.last() += piece
            } else {
                runs += mutableListOf(piece)
            }
        }
        return runs.joinToString(" ") { run ->
            val text = run.first().text.substring(run.first().start, run.last().end)
            if (text.none { it.isLowerCase() }) text.lowercase() else text
        }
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

        /** The same words as [words], with accents kept and where they stand in the text. */
        private fun readable(text: String): List<Piece> {
            val composed = Normalizer.normalize(text, Normalizer.Form.NFC)
            return Regex(
                "[\\p{L}0-9,%]+",
            ).findAll(composed).map { Piece(composed, it.range.first, it.range.last + 1) }.toList()
        }

        fun words(text: String): List<String> =
            Normalizer
                .normalize(text, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .uppercase()
                .split(Regex("[^A-Z0-9,%]+"))
                .filter { it.isNotEmpty() }
    }
}
