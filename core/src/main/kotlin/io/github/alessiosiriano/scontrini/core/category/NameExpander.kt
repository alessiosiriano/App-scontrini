package io.github.alessiosiriano.scontrini.core.category

import io.github.alessiosiriano.scontrini.core.receipt.OcrText
import io.github.alessiosiriano.scontrini.core.receipt.WeighedRows
import java.io.InputStream
import java.io.OutputStream
import java.text.Normalizer
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.ln

/**
 * Turns an abbreviated receipt line into a readable name, word by word: "LENT.GIGANTI" -> "Lenticchie giganti",
 * "PRSCTT CRD" -> "Prosciutto crudo". Every word of the name comes from one word of the line, read as its start
 * ("LENT" -> "lenticchie") or as its consonants ("PRSCTT" -> "prosciutto"), so it cannot invent a product. Among the
 * words that fit, it picks the most common in product names and the pairs that go together ("prosciutto crudo",
 * not "prosciutto crudités"). Words it does not know stay as they are (often brands); a word that looks shortened
 * and fits no known word makes it give up.
 */
class NameExpander internal constructor(
    /** Word as written in product names (lower case, accents kept) -> how many names hold it. */
    private val words: Map<String, Int>,
    /** "first second" -> how many names hold the two words one after the other. */
    private val pairs: Map<String, Int>,
) {
    private val all: List<Candidate> =
        words.entries
            .map { Candidate(it.key, plain(it.key), ln(it.value.toDouble() + 1)) }
            .filter { it.plain.length >= MIN_WORD }
            .sortedByDescending { it.weight }

    private val byStart: Map<String, List<Candidate>> = all.groupBy { it.plain.take(INDEX_LETTERS) }

    /** By the first two consonants: "MZZRLL" is looked up under "MZ", where "mozzarella" is. */
    private val byConsonants: Map<String, List<Candidate>> =
        all.groupBy { word -> word.plain.filter { it !in VOWELS }.take(INDEX_LETTERS) }

    /** How many product names hold [word], however written: "bio" many, "pat" (a cut word) few. */
    fun namesWith(word: String): Int = countsByPlain[plain(word)] ?: 0

    /** The known words that begin with [start] and end with [end], written as [plain]. */
    internal fun wordsLike(
        start: String,
        end: String,
    ): List<String> =
        byStart[start.take(INDEX_LETTERS)]
            .orEmpty()
            .map { it.plain }
            .filter { it.startsWith(start) && it.endsWith(end) }
            .distinct()

    private val countsByPlain: Map<String, Int> by lazy {
        HashMap<String, Int>().also { counts ->
            words.forEach { (word, count) -> counts.merge(plain(word), count, Int::plus) }
        }
    }

    private class Candidate(
        val written: String,
        val plain: String,
        val weight: Double,
    )

    /** The readable name of [printed], or null when a shortened word fits no known word. */
    fun expand(printed: String): String? {
        // A scale row ("1,130 kg × 1,00 €/kg") has no name to read.
        val tokens = if (WeighedRows.isRowName(printed)) emptyList() else tokens(printed)
        val options = tokens.mapIndexedNotNull { index, token -> candidates(token, last = index == tokens.lastIndex) }
        if (tokens.isEmpty() || options.size < tokens.size) return null
        return best(options).joinToString(" ").replaceFirstChar { it.uppercase() }
    }

    /**
     * The words that [token] may stand for, best first. A known word without a dot stands for itself ("PANE" is not
     * "panettone"); otherwise the words it starts, or whose consonants it is. An unknown word that does not look
     * shortened stays as it is (often a brand), unless it is the [last] one: the receipt may have cut it.
     */
    private fun candidates(
        token: Token,
        last: Boolean,
    ): List<Candidate>? {
        val text = token.text
        val sameStart = byStart[text.take(INDEX_LETTERS)].orEmpty()
        val exact = sameStart.filter { it.plain == text }
        val fitting by lazy {
            val byLetters =
                sameStart.filter { word ->
                    word.plain == text || (word.plain.length > text.length && word.plain.startsWith(text))
                }
            val bySkeleton =
                if (text.none { it in VOWELS }) {
                    byConsonants[text.take(INDEX_LETTERS)].orEmpty().filter { isConsonantsOf(text, it.plain) }
                } else {
                    emptyList()
                }
            (byLetters + bySkeleton)
                .distinctBy { it.written }
                .sortedByDescending { it.weight }
                .take(MAX_CANDIDATES)
        }
        val unchanged = listOf(Candidate(text.lowercase(), text, 0.0))
        return when {
            exact.isNotEmpty() && !token.shortened -> exact.take(MAX_CANDIDATES)
            !token.shortened && !last -> unchanged
            fitting.isNotEmpty() -> fitting
            token.shortened -> null
            else -> unchanged
        }
    }

    /** "PRSCTT" are the first consonants of "PROSCIUTTO", in order, starting with its first letter. */
    private fun isConsonantsOf(
        text: String,
        word: String,
    ): Boolean {
        val consonants = word.filter { it !in VOWELS }
        return text.length >= MIN_SKELETON && consonants.startsWith(text)
    }

    /** The sequence of words with the best weights and pairs (dynamic programming over the line). */
    private fun best(options: List<List<Candidate>>): List<String> {
        var scores = options.first().map { it.weight }
        val back = mutableListOf<IntArray>()
        for (position in 1 until options.size) {
            val previous = options[position - 1]
            val current = options[position]
            val from = IntArray(current.size)
            scores =
                current.mapIndexed { index, word ->
                    val (bestFrom, bestScore) =
                        previous.indices
                            .map { it to scores[it] + PAIR_WEIGHT * pairWeight(previous[it], word) }
                            .maxBy { it.second }
                    from[index] = bestFrom
                    bestScore + word.weight
                }
            back += from
        }
        var index = scores.indices.maxBy { scores[it] }
        val chosen = mutableListOf(options.last()[index].written)
        for (position in options.size - 1 downTo 1) {
            index = back[position - 1][index]
            chosen += options[position - 1][index].written
        }
        return chosen.reversed()
    }

    private fun pairWeight(
        first: Candidate,
        second: Candidate,
    ): Double = ln((pairs["${first.written} ${second.written}"] ?: 0).toDouble() + 1)

    /** Writes the word lists; [read] reads them back. */
    fun write(output: OutputStream) {
        GZIPOutputStream(output).bufferedWriter().use { writer ->
            words.forEach { (word, count) -> writer.write("$word\t$count\n") }
            pairs.forEach { (pair, count) -> writer.write("$pair\t$count\n") }
        }
    }

    internal class Token(
        val text: String,
        val shortened: Boolean,
    )

    companion object {
        private const val RESOURCE = "/scontrini-name-words.bin"
        private const val INDEX_LETTERS = 2
        private const val MIN_WORD = 2
        private const val MIN_SKELETON = 3
        private const val MAX_CANDIDATES = 8
        private const val PAIR_WEIGHT = 1.5
        private const val VOWELS = "AEIOU"
        private val QUANTITY = Regex("[0-9]+[A-Z]{1,2}\\.?")

        /** Marks printed around the name: "OFF." is an offer, "NS" a store's own product, then units of quantity. */
        private val NOT_NAMES = setOf("OFF", "NS", "KG", "GR", "LT", "ML", "CL", "PZ", "CF", "X")

        /** The lists shipped with the app, or `null` when the APK has none. */
        val shipped: NameExpander? by lazy {
            NameExpander::class.java.getResourceAsStream(RESOURCE)?.use(::read)
        }

        fun read(input: InputStream): NameExpander {
            val words = HashMap<String, Int>()
            val pairs = HashMap<String, Int>()
            GZIPInputStream(input.buffered()).bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val (text, count) = line.split('\t', limit = 2)
                    if (' ' in text) pairs[text] = count.toInt() else words[text] = count.toInt()
                }
            }
            return NameExpander(words, pairs)
        }

        fun of(
            words: Map<String, Int>,
            pairs: Map<String, Int>,
        ): NameExpander = NameExpander(words, pairs)

        /** "0L10" is "OLIO" read badly: letters and only digits that look like letters, long enough to be a word. */
        private fun misreadWord(raw: String): Boolean {
            val text = raw.trimEnd('.')
            return text.length >= MIN_SKELETON + 1 && text.any(Char::isLetter) &&
                text.all { it.isLetter() || it in LETTER_LIKE_DIGITS }
        }

        private const val LETTER_LIKE_DIGITS = "0158"

        /** Upper case without accents, as the receipt prints it. */
        fun plain(word: String): String =
            Normalizer
                .normalize(word, Normalizer.Form.NFD)
                .replace(Regex("\\p{Mn}+"), "")
                .uppercase()

        /**
         * The words of a receipt line worth naming. Single letters ("R" for a store's own brand) and numbers (weights,
         * VAT) are left out, but with [initials] a letter followed by a dot ("P.COTTO") is kept. A word is shortened
         * when a dot follows it or it has no vowels.
         */
        internal fun tokens(
            printed: String,
            initials: Boolean = false,
        ): List<Token> {
            val plainLine = plain(printed)
            return Regex("[A-Z0-9]+\\.?")
                .findAll(plainLine)
                .map { it.value }
                // "125G" and "1KG" are weights, "0LIO" is "OLIO" read badly.
                .filter { raw ->
                    (raw.count(Char::isLetter) > raw.count(Char::isDigit) || misreadWord(raw)) &&
                        !QUANTITY.matches(raw)
                }.map { raw ->
                    val text = OcrText.words(raw).joinToString("")
                    Token(text, raw.endsWith('.') || (text.length >= MIN_SKELETON && text.none { it in VOWELS }))
                }.filter { (it.text.length >= MIN_WORD || (initials && it.shortened)) && it.text !in NOT_NAMES }
                .toList()
        }
    }
}
