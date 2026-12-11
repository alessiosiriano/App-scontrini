package io.github.alessiosiriano.scontrini.tools.productdb

import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.random.Random

private const val PAIRS_SEED = 20261212
private const val PAIR_VARIANTS = 3
private const val PAIR_SAMPLES = 30
private const val PAIR_KB = 1024
private val CODE = Regex("[0-9]{5,}")

/**
 * Writes the examples that teach a small language model to read receipt lines: one line per example, the
 * receipt-like line and the readable name separated by a tab, compressed. Only products with an Italian name, plus the
 * made-up non-food products; a few variants each, without repeated lines.
 */
fun writeNamePairs(
    products: List<Product>,
    output: File,
): String {
    val abbreviator = ReceiptAbbreviator(Random(PAIRS_SEED), storeStyle = true)
    val fromDatabases =
        products.filter { it.italianName.isNotBlank() }.map { Product(it.italianName, it.brands, it.category) }
    val italian = fromDatabases + NonFoodCatalog.load().products(Random(PAIRS_SEED))
    val pairs =
        italian
            .flatMap { product -> List(PAIR_VARIANTS) { abbreviator.pair(product.name, product.brands) } }
            .filterNotNull()
            .filter { (line, name) -> '\t' !in line && '\t' !in name && '\n' !in name }
            // A barcode in the name ("16000085 tabasco") is no part of what a receipt prints.
            .filterNot { (_, name) -> CODE.containsMatchIn(name) }
            .distinctBy { it.first }
    GZIPOutputStream(output.outputStream()).bufferedWriter().use { writer ->
        pairs.forEach { (line, name) -> writer.write("$line\t$name\n") }
    }
    return buildString {
        appendLine()
        appendLine("## Esempi per addestrare il modello dei nomi")
        appendLine()
        append("${pairs.size} righe da ${fromDatabases.size} prodotti con nome italiano ")
        append("e ${italian.size - fromDatabases.size} non alimentari inventati. ")
        appendLine("File: ${output.length() / PAIR_KB} KB.")
        appendLine()
        pairs.take(PAIR_SAMPLES).forEach { (line, name) -> appendLine("- $line -> $name") }
    }
}

/**
 * Whether a product name reads as Italian, for exports that do not say the language: no letters Italian does not use
 * and no common words of the other languages of the databases ("de", "und", "with").
 */
internal fun looksItalian(name: String): Boolean {
    val lower = name.lowercase()
    if (lower.any { it in FOREIGN_LETTERS }) return false
    return lower.split(Regex("[^\\p{L}]+")).none { it in FOREIGN_WORDS }
}

private const val FOREIGN_LETTERS = "çßñêûôâëïüöäåøæœãõ"
private val FOREIGN_WORDS =
    setOf(
        "de",
        "du",
        "des",
        "le",
        "les",
        "aux",
        "au",
        "et",
        "avec",
        "sans",
        "pour",
        "und",
        "mit",
        "der",
        "die",
        "das",
        "ohne",
        "the",
        "and",
        "with",
        "of",
        "for",
        "y",
        "el",
        "los",
        "las",
        "sin",
        "em",
        "com",
        "og",
        "en",
        "van",
        "het",
        "à",
        "très",
    )
