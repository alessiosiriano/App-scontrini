package io.github.alessiosiriano.scontrini.core.category

import io.github.alessiosiriano.scontrini.core.receipt.WeighedRows
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlin.math.ln

/**
 * Recognises the product a receipt line stands for among the names of real products sold in Italy (from the open
 * product databases): "R LENTI P.COTTO GRIGL" -> "Lenti Prosciutto cotto alla griglia". Unlike [NameExpander], which
 * reads the line word by word, it looks for a product whose words fit all the words of the line at once and in
 * order, so a short word is read in the context of the others ("P." before "COTTO" is "prosciutto"). It answers
 * only with names that exist; a product missing from the databases is not found.
 */
class ProductCatalog internal constructor(
    private val products: List<Entry>,
) {
    /** A product of the databases: how many of them share this name, its category, its first brand and its name. */
    class Entry(
        val count: Int,
        val category: DefaultCategory?,
        val brand: String,
        val name: String,
    ) {
        internal val brandWords: List<Piece> = pieces(brand).take(MAX_BRAND_WORDS)
        internal val nameWords: List<Piece> = pieces(name)
    }

    /** The recognised product: its readable [name], its [category], and whether no other product fits nearly as well. */
    class Match(
        val name: String,
        val category: DefaultCategory?,
        val sure: Boolean,
        val score: Double,
    )

    /** A word of a name, as plain capitals, and where it stands in the name. */
    internal class Piece(
        val plain: String,
        val start: Int,
        val end: Int,
    )

    /** Every plain word of the names and brands, sorted, with the products that hold it. */
    private val vocabulary: Array<String>
    private val postings: Array<IntArray>

    /** Words by their first two consonants, for lines that drop the vowels ("PRSCTT"). */
    private val byConsonants: Map<String, List<Int>>

    init {
        val holders = HashMap<String, MutableList<Int>>()
        products.forEachIndexed { index, entry ->
            (entry.brandWords + entry.nameWords).map { it.plain }.distinct().forEach { word ->
                holders.getOrPut(word) { mutableListOf() } += index
            }
        }
        vocabulary = holders.keys.sorted().toTypedArray()
        postings = Array(vocabulary.size) { holders.getValue(vocabulary[it]).toIntArray() }
        byConsonants =
            vocabulary.indices.groupBy { index -> consonants(vocabulary[index]).take(INDEX_LETTERS) }
    }

    val size: Int get() = products.size

    /** The product [printed] stands for, or null when none fits enough of its words. */
    fun match(printed: String): Match? {
        if (WeighedRows.isRowName(printed)) return null
        val tokens = NameExpander.tokens(printed).map { it.text }
        if (tokens.isEmpty() || tokens.none { it.length >= MIN_LONG_TOKEN }) return null
        val ranked =
            candidates(tokens)
                .mapNotNull { index -> score(products[index], tokens) }
                .sortedByDescending { it.score }
        val best = ranked.firstOrNull() ?: return null
        val runnerUp = ranked.firstOrNull { it.name.lowercase() != best.name.lowercase() }
        val sure = best.score >= SURE_SCORE && (runnerUp == null || best.score - runnerUp.score >= SURE_MARGIN)
        return Match(best.name, best.category, sure, best.score)
    }

    /** The products that hold a word fitting most of [tokens], the likeliest first. */
    private fun candidates(tokens: List<String>): List<Int> {
        val hits = HashMap<Int, Int>()
        tokens.forEachIndexed { position, token ->
            if (token.length < MIN_LONG_TOKEN) return@forEachIndexed
            val holders = HashSet<Int>()
            words(token, last = position == tokens.lastIndex).forEach { word -> postings[word].forEach(holders::add) }
            holders.forEach { hits.merge(it, 1, Int::plus) }
        }
        // Two-letter words are often what is left of a cut word ("RIUTIL.NI"): they need not be found.
        val long = tokens.count { it.length >= MIN_LONG_TOKEN }
        val needed = if (long <= 2) long else long - 1
        return hits.entries
            .filter { it.value >= needed }
            .sortedWith(
                compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { products[it.key].count },
            ).take(MAX_SCORED)
            .map { it.key }
    }

    /** The words of the vocabulary that [token] may stand for: itself, a word it starts, or a word it is the consonants of. */
    private fun words(
        token: String,
        last: Boolean,
    ): List<Int> {
        val found = mutableListOf<Int>()
        var index = vocabulary.binarySearch(token).let { if (it < 0) -it - 1 else it }
        while (index < vocabulary.size && vocabulary[index].startsWith(token)) {
            // Any word it starts: receipts cut words anywhere, the last one most of all.
            if (last || vocabulary[index].length - token.length <= MAX_CUT_LETTERS || token.length >= MIN_LONG_TOKEN) {
                found += index
            }
            index++
        }
        if (token.length >= MIN_SKELETON && token.none { it in VOWELS }) {
            byConsonants[token.take(INDEX_LETTERS)].orEmpty().filterTo(found) {
                consonants(vocabulary[it]).startsWith(token) && vocabulary[it].first() == token.first()
            }
        }
        return found
    }

    private class Scored(
        val name: String,
        val category: DefaultCategory?,
        val score: Double,
    )

    /**
     * How well [entry] fits [tokens]: every token should be a word of the name, in order, or of the brand, anywhere.
     * Words of the name skipped between them cost (the receipt prints them all), small joining words do not.
     */
    private fun score(
        entry: Entry,
        tokens: List<String>,
    ): Scored? {
        var position = 0
        var brandUsed = false
        var brandFirst = false
        var matched = 0
        var unmatched = 0
        var shortUnmatched = 0
        var skipped = 0
        var exact = 0
        var firstName = -1
        var lastName = -1
        tokens.forEachIndexed { tokenIndex, token ->
            val brand = if (brandUsed) -1 else entry.brandWords.indexOfFirst { fits(token, it.plain) }
            val ahead = nextFitting(entry, position, token)
            when {
                ahead != null -> {
                    skipped += (position until ahead).count { entry.nameWords[it].plain !in JOINING }
                    if (entry.nameWords[ahead].plain == token) exact++
                    if (firstName < 0) firstName = ahead
                    lastName = ahead
                    position = ahead + 1
                    matched++
                }

                brand >= 0 -> {
                    brandUsed = true
                    brandFirst = tokenIndex == 0
                    if (entry.brandWords[brand].plain == token) exact++
                    matched++
                }

                // A short word left over from a cut ("NI") costs less than a word that fits nothing.
                token.length < MIN_LONG_TOKEN -> {
                    shortUnmatched++
                }

                else -> {
                    unmatched++
                }
            }
        }
        if (lastName < 0 || unmatched > MAX_UNMATCHED || (unmatched + shortUnmatched) * 2 >= tokens.size) return null
        val tail = entry.nameWords.size - lastName - 1
        val score =
            matched - UNMATCHED_COST * unmatched - SHORT_UNMATCHED_COST * shortUnmatched - SKIP_COST * skipped +
                EXACT_BONUS * exact -
                TAIL_COST * minOf(tail, MAX_TAIL) + POPULARITY * ln(entry.count.toDouble())
        return Scored(readable(entry, lastName, brandUsed, brandFirst), entry.category, score / tokens.size)
    }

    /**
     * The first word of the name from [position] on that [token] stands for, skipping at most [MAX_SKIP] words that
     * are not small joining words.
     */
    private fun nextFitting(
        entry: Entry,
        position: Int,
        token: String,
    ): Int? {
        var skipped = 0
        for (index in position until entry.nameWords.size) {
            val word = entry.nameWords[index].plain
            if (fits(token, word) || looselyFits(token, word)) return index
            if (word !in JOINING && ++skipped > MAX_SKIP) return null
        }
        return null
    }

    /** The name up to its last word on the line and a couple more, without weights; the brand where the line has it. */
    private fun readable(
        entry: Entry,
        lastName: Int,
        brandUsed: Boolean,
        brandFirst: Boolean,
    ): String {
        // Words the receipt had no room for: small joining words and [MORE_WORDS] more, up to a weight.
        var end = lastName
        var more = 0
        while (end + 1 < entry.nameWords.size && !QUANTITY.matches(entry.nameWords[end + 1].plain)) {
            val joining = entry.nameWords[end + 1].plain in JOINING
            if (!joining && more == MORE_WORDS) break
            if (!joining) more++
            end++
        }
        while (end > lastName && entry.nameWords[end].plain in JOINING) end--
        val name = entry.name.substring(0, entry.nameWords[end].end).let(::lowerIfShouting)
        val brand = if (brandUsed) lowerIfShouting(entry.brand.substringBefore(',').trim()) else ""
        val joined =
            when {
                brand.isEmpty() -> name
                brandFirst -> "$brand $name"
                else -> "$name $brand"
            }
        return joined.replaceFirstChar { it.uppercase() }
    }

    /** Writes the catalog; [read] reads it back. */
    fun write(output: OutputStream) {
        GZIPOutputStream(output).bufferedWriter().use { writer ->
            products.forEach { writer.write("${it.count}\t${it.category?.key.orEmpty()}\t${it.brand}\t${it.name}\n") }
        }
    }

    companion object {
        private const val RESOURCE = "/scontrini-product-names.bin"
        private const val INDEX_LETTERS = 2
        private const val MIN_SKELETON = 3
        private const val MIN_LONG_TOKEN = 3
        private const val MAX_CUT_LETTERS = 12
        private const val MAX_BRAND_WORDS = 3
        private const val MAX_SCORED = 400
        private const val MAX_SKIP = 2
        private const val MAX_UNMATCHED = 1
        private const val UNMATCHED_COST = 1.0
        private const val SHORT_UNMATCHED_COST = 0.3
        private const val MIN_LOOSE = 5
        private const val SKIP_COST = 0.4
        private const val EXACT_BONUS = 0.15
        private const val TAIL_COST = 0.03
        private const val MAX_TAIL = 10
        private const val POPULARITY = 0.05
        private const val MORE_WORDS = 1
        private const val SURE_SCORE = 0.9
        private const val SURE_MARGIN = 0.1
        private const val VOWELS = "AEIOU"
        private val QUANTITY = Regex("[0-9]+(?:G|GR|KG|ML|CL|L|LT|PZ|X)")
        private val JOINING =
            setOf(
                "DI",
                "DA",
                "DEL",
                "DELLA",
                "DELLE",
                "DEI",
                "AL",
                "ALLA",
                "ALLE",
                "AI",
                "A",
                "E",
                "CON",
                "IN",
                "IL",
                "LA",
            )

        /** The catalog shipped with the app, or `null` when the APK has none. */
        val shipped: ProductCatalog? by lazy {
            ProductCatalog::class.java.getResourceAsStream(RESOURCE)?.use(::read)
        }

        fun read(input: InputStream): ProductCatalog {
            val entries = mutableListOf<Entry>()
            GZIPInputStream(input.buffered()).bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val fields = line.split('\t', limit = FIELDS)
                    if (fields.size == FIELDS) {
                        entries += Entry(fields[0].toInt(), DefaultCategory.ofKey(fields[1]), fields[2], fields[3])
                    }
                }
            }
            return ProductCatalog(entries)
        }

        fun of(entries: List<Entry>): ProductCatalog = ProductCatalog(entries)

        private const val FIELDS = 4

        /** A word of the line stands for a word of a name when it is the word, its start, or its consonants. */
        private fun fits(
            token: String,
            word: String,
        ): Boolean =
            word.startsWith(token) ||
                (
                    token.length >= MIN_SKELETON &&
                        token.none { it in VOWELS } &&
                        word.first() == token.first() &&
                        consonants(word).startsWith(token)
                )

        /** A long word misread by one letter ("RUIUTIL" for "RIUTIL..."): the start of the word, one edit away. */
        private fun looselyFits(
            token: String,
            word: String,
        ): Boolean =
            token.length >= MIN_LOOSE &&
                word.first() == token.first() &&
                (-1..1).any { delta ->
                    val length = token.length + delta
                    length <= word.length && oneEdit(token, word.substring(0, length))
                }

        private fun oneEdit(
            first: String,
            second: String,
        ): Boolean {
            if (first == second) return true
            val (short, long) = if (first.length <= second.length) first to second else second to first
            if (long.length - short.length > 1) return false
            var i = 0
            while (i < short.length && short[i] == long[i]) i++
            return if (short.length == long.length) {
                short.substring(i + 1) == long.substring(i + 1)
            } else {
                short.substring(i) == long.substring(i + 1)
            }
        }

        private fun consonants(word: String): String = word.filter { it !in VOWELS }

        private fun lowerIfShouting(text: String): String =
            if (text.none { it.isLowerCase() }) text.lowercase() else text

        internal fun pieces(text: String): List<Piece> =
            Regex("[\\p{L}0-9]+")
                .findAll(text)
                .map {
                    Piece(
                        NameExpander.plain(it.value),
                        it.range.first,
                        it.range.last + 1,
                    )
                }.toList()
    }
}
