package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductCatalog
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import java.io.File
import kotlin.random.Random

private const val CATALOG_SEED = 20261213
private const val CATALOG_TRIALS = 3000
private const val CATALOG_SAMPLES = 40
private const val CATALOG_KB = 1024
private const val MAX_NAME = 80
private val BARCODE = Regex("[0-9]{5,}")

/**
 * Builds the [ProductCatalog] shipped in the app: every product with an Italian name, once per brand and name, with
 * how many products share them and the category most of them have, plus the plain types of the non-food list
 * ("Guanti riutilizzabili"), which the databases lack. Measured on receipt-like lines of its own products: how often
 * the product comes back.
 */
fun buildCatalog(
    products: List<Product>,
    output: File,
    corpus: File,
): String {
    val groups =
        products
            .filter { it.italianName.isNotBlank() && it.italianName.length <= MAX_NAME }
            .filterNot { BARCODE.containsMatchIn(it.italianName) }
            .groupBy { key(firstBrand(it.brands), it.italianName) }
    val entries =
        groups.values.map { group ->
            val category =
                group
                    .groupingBy { it.category }
                    .eachCount()
                    .maxBy { it.value }
                    .key
            val name =
                group
                    .groupingBy { it.italianName.trim() }
                    .eachCount()
                    .maxBy { it.value }
                    .key
            ProductCatalog.Entry(group.size, category, clean(firstBrand(group.first().brands)), clean(name))
        } + nonFoodTypes()
    val sorted = entries.sortedWith(compareByDescending<ProductCatalog.Entry> { it.count }.thenBy { it.name })
    val catalog = ProductCatalog.of(sorted)
    output.outputStream().use(catalog::write)

    val abbreviator = ReceiptAbbreviator(Random(CATALOG_SEED), storeStyle = true)
    val trials =
        sorted.shuffled(Random(CATALOG_SEED)).take(CATALOG_TRIALS).mapNotNull { entry ->
            abbreviator.pair(entry.name, entry.brand)?.let { (line, readable) ->
                Triple(line, readable, catalog.match(line))
            }
        }
    val answered = trials.filter { it.third != null }
    val sure = answered.filter { it.third?.sure == true }
    val right = { list: List<Triple<String, String, ProductCatalog.Match?>> ->
        list.count { (_, readable, match) -> startsTheSame(readable, match?.name.orEmpty()) }
    }
    return buildString {
        appendLine()
        appendLine("## Catalogo dei prodotti (nomi riconosciuti)")
        appendLine()
        appendLine("Prodotti: ${sorted.size}. File: ${output.length() / CATALOG_KB} KB.")
        appendLine()
        append("Prova su ${trials.size} righe abbreviate di prodotti del catalogo: un prodotto per ")
        append("${percent(answered.size, trials.size)} (giusto in ${percent(right(answered), answered.size)}), ")
        appendLine("sicuro per ${percent(sure.size, trials.size)} (giusto in ${percent(right(sure), sure.size)}).")
        appendLine()
        trials.take(CATALOG_SAMPLES).forEach { (line, readable, match) ->
            appendLine("- $line -> ${match?.name ?: "-"}${if (match?.sure == true) " (sicuro)" else ""}; $readable")
        }
        append(corpusMatches(catalog, corpus))
    }
}

/** What the catalog recognises on the receipts of [corpus]. */
private fun corpusMatches(
    catalog: ProductCatalog,
    corpus: File,
): String =
    buildString {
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
            .forEach { line ->
                val match = catalog.match(line)
                appendLine("- $line -> ${match?.name ?: "-"}${if (match?.sure == true) " (sicuro)" else ""}")
            }
    }

private fun nonFoodTypes(): List<ProductCatalog.Entry> =
    NonFoodCatalog.load().sections.flatMap { (category: DefaultCategory, section) ->
        section.types.map { ProductCatalog.Entry(1, category, "", it) }
    }

private fun firstBrand(brands: String): String = brands.substringBefore(',').trim()

/** Tabs and line breaks would break the catalog's lines. */
private fun clean(text: String): String = text.replace(Regex("[\\t\\r\\n]+"), " ").trim()

private fun key(
    brand: String,
    name: String,
): String = NameExpander.plain(brand).trim() + "\t" + nameWords(name).joinToString(" ") { NameExpander.plain(it) }

/** Whether the words of [found] begin like the words of [expected] (the line may show only the first ones). */
internal fun startsTheSame(
    expected: String,
    found: String,
): Boolean {
    val want = nameWords(expected).map(NameExpander::plain).toSet()
    val got = nameWords(found).map(NameExpander::plain)
    return got.isNotEmpty() && want.isNotEmpty() && want.all { it in got }
}
