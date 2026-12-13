package io.github.alessiosiriano.scontrini.core.category

import io.github.alessiosiriano.scontrini.core.receipt.WeighedRows
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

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

    /**
     * The recognised product: its readable [name], its [category], and whether it is [sure], meaning that it fits
     * well and no other product fits nearly as well.
     */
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

    /** How many names, and how many brands, hold each plain word. */
    private val nameCounts = HashMap<String, Int>()
    private val brandCounts = HashMap<String, Int>()

    init {
        products.forEach { entry ->
            entry.nameWords
                .map { it.plain }
                .distinct()
                .forEach { nameCounts.merge(it, 1, Int::plus) }
            entry.brandWords
                .map { it.plain }
                .distinct()
                .forEach { brandCounts.merge(it, 1, Int::plus) }
        }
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

    private val scorer = ProductScorer(nameCounts, brandCounts)

    val size: Int get() = products.size

    /** The product [printed] stands for, or null when none fits enough of its words. */
    fun match(printed: String): Match? {
        // A scale row ("1,130 kg × 1,00 €/kg") has no name to read.
        val tokens =
            if (WeighedRows.isRowName(printed)) emptyList() else withoutGluedMark(NameExpander.tokens(printed, true))
        val ranked =
            if (tokens.none { it.text.length >= MIN_LONG_TOKEN }) {
                emptyList()
            } else {
                // Only a line as long as the receipt's name field may have lost words at the end.
                val cut = printed.trim().length >= CUT_LENGTH
                candidates(tokens.map { it.text })
                    .mapNotNull { index -> scorer.score(products[index], tokens, cut) }
                    .sortedByDescending { it.score }
            }
        return ranked.firstOrNull()?.let { best ->
            val runnerUp = ranked.firstOrNull { it.name.lowercase() != best.name.lowercase() }
            val alone = runnerUp == null || best.score - runnerUp.score >= SURE_MARGIN
            val sure = best.score >= SURE_SCORE && !best.gaps && alone
            Match(best.name, best.category, sure, best.score)
        }
    }

    /** "RFROSTA" is "R FROSTA" read without the space: the mark of a store's own products glued to an unknown word. */
    private fun withoutGluedMark(tokens: List<NameExpander.Token>): List<NameExpander.Token> {
        val first = tokens.firstOrNull() ?: return tokens
        val glued =
            first.text.length > MIN_LONG_TOKEN + 1 && first.text.startsWith("R") && first.text !in nameCounts &&
                first.text !in brandCounts && first.text.drop(1).let { it in nameCounts || it in brandCounts }
        return if (glued) listOf(NameExpander.Token(first.text.drop(1), first.shortened)) + tokens.drop(1) else tokens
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
        val needed = maxOf(1, long - 1)
        return hits.entries
            .filter { it.value >= needed }
            .sortedWith(
                compareByDescending<Map.Entry<Int, Int>> { it.value }.thenByDescending { products[it.key].count },
            ).take(MAX_SCORED)
            .map { it.key }
    }

    /** The words of the vocabulary that [token] may stand for: itself, a word it starts, or whose consonants it is. */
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

    /** Writes the catalog; [read] reads it back. */
    fun write(output: OutputStream) {
        GZIPOutputStream(output).bufferedWriter().use { writer ->
            products.forEach { writer.write("${it.count}\t${it.category?.key.orEmpty()}\t${it.brand}\t${it.name}\n") }
        }
    }

    companion object {
        private const val RESOURCE = "/scontrini-product-names.bin"
        private const val INDEX_LETTERS = 2
        private const val MAX_CUT_LETTERS = 12
        private const val MAX_BRAND_WORDS = 3
        private const val MAX_SCORED = 400
        private const val CUT_LENGTH = 18
        private const val SURE_SCORE = 0.9
        private const val SURE_MARGIN = 0.1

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
                        entries +=
                            Entry(fields[0].toInt(), DefaultCategory.ofKey(fields[1]), fields[2], fields[NAME_FIELD])
                    }
                }
            }
            return ProductCatalog(entries)
        }

        fun of(entries: List<Entry>): ProductCatalog = ProductCatalog(entries)

        private const val FIELDS = 4
        private const val NAME_FIELD = 3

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
