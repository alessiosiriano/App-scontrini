package io.github.alessiosiriano.scontrini.tools.productdb

import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.random.Random

private const val PAIRS_SEED = 20261212
private const val PAIR_VARIANTS = 3
private const val PAIR_SAMPLES = 30
private const val PAIR_KB = 1024

/**
 * Writes the examples that teach a small language model to read receipt lines: one line per example, the
 * receipt-like line and the readable name separated by a tab, compressed. Only products with an Italian name, plus the
 * made-up non-food products; a few variants each, without repeated lines.
 */
fun writeNamePairs(
    products: List<Product>,
    output: File,
): String {
    val abbreviator = ReceiptAbbreviator(Random(PAIRS_SEED))
    val italian =
        products.filter { it.italianName.isNotBlank() }.map { Product(it.italianName, it.brands, it.category) } +
            NonFoodCatalog.load().products(Random(PAIRS_SEED))
    val pairs =
        italian
            .flatMap { product -> List(PAIR_VARIANTS) { abbreviator.pair(product.name, product.brands) } }
            .filterNotNull()
            .filter { (line, name) -> '\t' !in line && '\t' !in name && '\n' !in name }
            .distinctBy { it.first }
    GZIPOutputStream(output.outputStream()).bufferedWriter().use { writer ->
        pairs.forEach { (line, name) -> writer.write("$line\t$name\n") }
    }
    return buildString {
        appendLine()
        appendLine("## Esempi per addestrare il modello dei nomi")
        appendLine()
        append("${pairs.size} righe da ${italian.size} prodotti con nome italiano. ")
        appendLine("File: ${output.length() / PAIR_KB} KB.")
        appendLine()
        pairs.take(PAIR_SAMPLES).forEach { (line, name) -> appendLine("- $line -> $name") }
    }
}
