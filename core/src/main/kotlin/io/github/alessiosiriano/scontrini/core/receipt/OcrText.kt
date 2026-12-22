package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/**
 * Helpers that undo the most common OCR confusions on receipts, where thermal print makes letters and digits
 * look alike ("O" for "0", "I" for "1", "1TALMARK" for "ITALMARK").
 */
internal object OcrText {
    private val LETTER_TO_DIGIT = mapOf('O' to '0', 'o' to '0', 'D' to '0', 'Q' to '0', 'I' to '1', 'l' to '1')
    private val DIGIT_TO_LETTER = mapOf('0' to 'O', '1' to 'I', '5' to 'S', '8' to 'B')

    /** Characters that may stand for a digit inside a price. */
    const val DIGIT_LIKE = "0-9OoDQIl"

    /**
     * A price at the end of a line: optional minus, integer part, comma or dot, two decimals, with the stray
     * spaces OCR adds around the separator ("39, 95"). The integer part may be missing (",85"), in which case the
     * price is unreadable. The decimals must contain at least one real digit. Thousands are separated by a dot
     * ("1.299,00"), and the price is never the tail of a longer number ("1.299,00" is not "299,00").
     */
    val TRAILING_PRICE =
        Regex(
            """(-\s?)?(?<![$DIGIT_LIKE])(?<!\d[.,])(\d{1,3}(?:\.\d{3})+|[$DIGIT_LIKE]{1,5})?""" +
                """\s?[,.]\s?(\d[$DIGIT_LIKE]|[$DIGIT_LIKE]\d)$""",
        )

    /** Parses digits that may contain look-alike letters ("D.00" is "0,00"). */
    fun toDigits(text: String): String = text.map { LETTER_TO_DIGIT[it] ?: it }.joinToString("")

    fun amount(
        negative: Boolean,
        euros: String,
        cents: String,
    ): EuroAmount? {
        val digits = toDigits(euros.replace(".", "")) + "," + toDigits(cents)
        val parsed = EuroAmount.parse(digits) ?: return null
        return if (negative) EuroAmount(-parsed.cents) else parsed
    }

    /** Uppercase words with digits read as the letters they resemble, for keyword matching. */
    fun words(line: String): List<String> =
        line
            .uppercase()
            .map { DIGIT_TO_LETTER[it] ?: it }
            .joinToString("")
            .split(Regex("[^A-Z]+"))
            .filter { it.isNotEmpty() }

    /** True when [word] is [keyword], allowing one OCR mistake for keywords of five letters or more. */
    fun looksLike(
        word: String,
        keyword: String,
    ): Boolean =
        if (keyword.length < FUZZY_MIN_LENGTH) {
            word == keyword
        } else {
            editDistanceAtMostOne(word, keyword)
        }

    const val FUZZY_MIN_LENGTH = 5

    /** Inserted, deleted or replaced characters between [a] and [b]. */
    fun editDistance(
        a: String,
        b: String,
    ): Int {
        var previous = IntArray(b.length + 1) { it }
        for (i in a.indices) {
            val current = IntArray(b.length + 1)
            current[0] = i + 1
            for (j in b.indices) {
                val replaced = previous[j] + if (a[i] == b[j]) 0 else 1
                current[j + 1] = minOf(replaced, previous[j + 1] + 1, current[j] + 1)
            }
            previous = current
        }
        return previous[b.length]
    }

    /** True when [a] and [b] differ by at most one inserted, deleted or replaced character. */
    fun editDistanceAtMostOne(
        a: String,
        b: String,
    ): Boolean {
        val (short, long) = if (a.length <= b.length) a to b else b to a
        if (long.length - short.length > 1) return false
        // Skip the common prefix; what follows the first difference must match after one edit.
        val i = short.indices.firstOrNull { short[it] != long[it] } ?: short.length
        val skipInShort = if (short.length == long.length) 1 else 0
        return i >= short.length || short.substring(i + skipInShort) == long.substring(i + 1)
    }
}
