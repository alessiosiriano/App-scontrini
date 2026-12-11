package io.github.alessiosiriano.scontrini.tools.productdb

import java.text.Normalizer
import kotlin.random.Random

/**
 * Writes a product name the way a supermarket receipt prints it, read by the phone: upper case, brand often first,
 * cut to the width of the receipt, words shortened ("LENT.GIGANTI"), vowels dropped ("PRSCTT"), and a few letters
 * misread by the reader (O as 0, E as F). Used to teach [io.github.alessiosiriano.scontrini.core.category.CategoryModel]
 * what receipts look like, since no public database has receipt texts.
 *
 * With [storeStyle] the lines also carry what real receipts show and the plain style leaves out, learnt from the
 * receipts of the private archive: a mark before the name ("R " for a store's own products, "OFF." for an offer,
 * "NS "), the name field cut at about 20 letters wherever it falls, a shortened word glued to the next one ("FIL.DI",
 * "P.COTTO"), single initials and "S/" for "senza". Only the examples for the name model use it, so the category
 * classifier keeps learning from the same lines as before.
 */
class ReceiptAbbreviator(
    private val random: Random,
    private val storeStyle: Boolean = false,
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
        val shortened =
            ordered.mapIndexed { index, word ->
                if (storeStyle) storeShorten(word, first = index == 0) else shorten(word, first = index == 0)
            }
        val width = if (storeStyle) STORE_WIDTHS.random(random) else WIDTHS.random(random)
        val separators = separators(shortened)
        val full = buildString { shortened.forEachIndexed { i, word -> append(word).append(separators[i]) } }.trimEnd()
        val joined = if (full.length > width) full.take(width).trimEnd() else full
        // Words that start before the cut are on the line, even when cut themselves.
        var start = 0
        val shown =
            shortened.indices.count { i ->
                (start < joined.length).also { start += shortened[i].length + separators[i].length }
            }
        val kept =
            readableOrder
                ?.takeIf { it.size == ordered.size }
                ?.take(shown)
                .orEmpty()
        return (if (storeStyle) mark() else "") + misread(joined) to kept
    }

    /** What a store prints before the name, outside the name field: mostly nothing. */
    private fun mark(): String {
        val roll = random.nextDouble()
        return when {
            roll < MARK_OWN -> if (random.nextDouble() < MARK_GLUED) "R" else "R "

            // The archive's offers are mostly glued to the name ("OFF.IGIENIDA"), its own products mostly not ("R LENTI",
            // but also "RFROSTA FIL.DI PLATESS").
            roll < MARK_OWN + MARK_OFFER -> if (random.nextDouble() < MARK_GLUED) "OFF. " else "OFF."

            roll < MARK_OWN + MARK_OFFER + MARK_NS -> "NS "

            else -> ""
        }
    }

    private fun storeShorten(
        word: String,
        first: Boolean,
    ): String {
        val initial = !first && word.length > KEEP_SHORT && word.none { it.isDigit() }
        return when {
            word == "SENZA" || word == "CON" -> if (random.nextDouble() < SLASH) word.first() + "/" else word
            initial && random.nextDouble() < INITIAL -> word.first() + "."
            else -> shorten(word, first)
        }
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
            roll < keep -> {
                word
            }

            roll < keep + CUT -> {
                word.take(random.nextInt(MIN_CUT, minOf(MAX_CUT, word.length - 1) + 1)) +
                    if (random.nextDouble() < DOT) "." else ""
            }

            else -> {
                withoutVowels(word)
            }
        }
    }

    /** What follows each word: a space, or in store style nothing, always after "S/" and often after a dot. */
    private fun separators(words: List<String>): List<String> =
        words.map { word ->
            when {
                !storeStyle -> " "
                word.endsWith("/") || (word.endsWith(".") && random.nextDouble() < GLUE) -> ""
                else -> " "
            }
        }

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

        // Widths of the name field on the receipts of the private archive: nearly all 20 or 21.
        val STORE_WIDTHS = listOf(19, 20, 20, 20, 21, 21, 21, 22)
        const val MARK_OWN = 0.3
        const val MARK_OFFER = 0.06
        const val MARK_NS = 0.03
        const val MARK_GLUED = 0.1
        const val GLUE = 0.5
        const val INITIAL = 0.05
        const val SLASH = 0.7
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
