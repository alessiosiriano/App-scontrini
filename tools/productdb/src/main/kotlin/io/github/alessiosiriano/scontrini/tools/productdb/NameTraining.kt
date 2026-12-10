package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import java.io.File
import kotlin.random.Random

private const val NAME_SEED = 20261211
private const val NAME_HOLD_OUT = 20
private const val MIN_COUNT = 3
private const val MAX_WORDS = 60_000
private const val MAX_PAIRS = 150_000
private const val NAME_SAMPLES = 60
private const val NAME_KB = 1024

/** The words of a product name, in lower case with accents kept: what a readable name is made of. */
internal fun nameWords(name: String): List<String> =
    name
        .lowercase()
        .split(Regex("[^\\p{L}]+"))
        .filter { it.length >= 2 }

/** Counts the words and word pairs of [names] and keeps those seen at least three times. */
internal fun wordLists(names: List<String>): Pair<Map<String, Int>, Map<String, Int>> {
    val words = HashMap<String, Int>()
    val pairs = HashMap<String, Int>()
    names.forEach { name ->
        val list = nameWords(name)
        list.forEach { words.merge(it, 1, Int::plus) }
        list.zipWithNext().forEach { (first, second) -> pairs.merge("$first $second", 1, Int::plus) }
    }

    fun HashMap<String, Int>.top(max: Int) =
        entries
            .filter { it.value >= MIN_COUNT }
            .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key })
            .take(max)
            .associate { it.key to it.value }
    return words.top(MAX_WORDS) to pairs.top(MAX_PAIRS)
}

/**
 * Builds the word lists of [NameExpander] from the names of [products] and writes them to [output]. Measured first on
 * lists built without a twentieth of the products, on receipt-like lines of those: the report says how often the
 * readable name comes back.
 */
fun buildNames(
    products: List<Product>,
    output: File,
    corpus: File,
): String {
    val (held, train) = products.partition { CategoryModel.slot(ProductKey.of(it.name).value, NAME_HOLD_OUT) == 0 }
    // One trial per name: a product sold under many barcodes counts once.
    val test = held.distinctBy { ProductKey.of(it.name) }
    val (trainWords, trainPairs) = wordLists(train.map { it.name })
    val measured = NameExpander.of(trainWords, trainPairs)
    val abbreviator = ReceiptAbbreviator(Random(NAME_SEED))
    val trials =
        test.map { product ->
            val line = abbreviator.line(product.name, "")
            Triple(product.name, line, measured.expand(line))
        }
    val answered = trials.filter { it.third != null }
    val right = answered.count { (name, _, expanded) -> sameWords(name, expanded.orEmpty()) }

    val (words, pairs) = wordLists(products.map { it.name })
    val shipped = NameExpander.of(words, pairs)
    output.outputStream().use(shipped::write)
    return buildString {
        appendLine()
        appendLine("## Nomi leggibili (espansore di parole)")
        appendLine()
        append("Parole: ${words.size}, coppie di parole: ${pairs.size}. ")
        appendLine("File: ${output.length() / NAME_KB} KB.")
        appendLine()
        append("Prova su ${trials.size} righe abbreviate di prodotti mai visti: nome proposto per ")
        append("${percent(answered.size, trials.size)}, ")
        appendLine("con le parole giuste in ${percent(right, answered.size)} di quelli.")
        appendLine()
        appendLine("Esempi (riga abbreviata -> nome proposto; nome vero):")
        appendLine()
        trials.take(NAME_SAMPLES).forEach { (name, line, expanded) ->
            appendLine("- $line -> ${expanded ?: "-"}; $name")
        }
        appendLine()
        appendLine("Scontrini di prova (${corpus.path}):")
        appendLine()
        corpus
            .listFiles { file -> file.extension == "txt" }
            .orEmpty()
            .sortedBy { it.name }
            .flatMap { ReceiptParser.parse(it.readText()).items }
            .map { it.description }
            .distinct()
            .forEach { appendLine("- $it -> ${shipped.expand(it) ?: "-"}") }
    }
}

/**
 * Whether [expanded] reads as the start of [name]: the receipt may have cut the last words, and the last word
 * printed may be cut too.
 */
internal fun sameWords(
    name: String,
    expanded: String,
): Boolean {
    val reference = nameWords(name).map(NameExpander::plain)
    val got = nameWords(expanded).map(NameExpander::plain)
    return got.isNotEmpty() && got.size <= reference.size && got.indices.all { got[it] == reference[it] }
}
