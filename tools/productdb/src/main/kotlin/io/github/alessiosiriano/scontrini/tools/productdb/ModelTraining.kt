package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser
import java.io.File
import kotlin.random.Random

/** Receipt-like lines written for each product, besides its plain name. */
private const val VARIANTS = 4

/** One product in this many is kept out of training, to measure the model on lines it never saw. */
private const val HOLD_OUT = 20

private const val SEED = 20261210

/** Probabilities from which the app would use the model's answer, shown in the report. */
private val THRESHOLDS = listOf(0.5f, 0.6f, 0.7f, 0.8f, 0.9f)

/**
 * Trains the category model on [databaseProducts] and made-up non-food products, writes it to [output] and returns
 * the report section.
 */
fun trainModel(
    databaseProducts: List<Product>,
    output: File,
    corpus: File,
): String {
    val random = Random(SEED)
    val abbreviator = ReceiptAbbreviator(random)
    val nonFood = NonFoodCatalog.load().products(Random(SEED))
    // Split by name, not by position: the same product sold under many barcodes must not be on both sides. Made-up
    // products are near-copies of each other, so they only train: the test measures real products.
    val (test, fromDatabases) =
        databaseProducts.partition { CategoryModel.slot(ProductKey.of(it.name).value, HOLD_OUT) == 0 }
    val train = fromDatabases + nonFood

    fun examples(list: List<Product>) =
        list.flatMap { product ->
            listOf(Example(product.name, product.category)) +
                List(VARIANTS) { Example(abbreviator.line(product.name, product.brands), product.category) }
        }
    val trainExamples = examples(train)
    println("Training the category model on ${trainExamples.size} lines")
    val model = CategoryTrainer().train(trainExamples)
    output.outputStream().use(model::write)
    // Measured on the stored model, with its 8-bit weights, as the app will read it.
    val stored = output.inputStream().use(CategoryModel::read)
    val testExamples =
        test.flatMap { product ->
            List(2) { Example(abbreviator.line(product.name, product.brands), product.category) }
        }
    return buildString {
        appendLine()
        appendLine("## Modello delle categorie")
        appendLine()
        append("Righe di addestramento: ${trainExamples.size} (da ${train.size} prodotti, ")
        append("di cui ${nonFood.size} non alimentari inventati da non-food-products.txt). ")
        appendLine("File: ${output.length() / KB} KB.")
        appendLine()
        appendLine("Prova su ${testExamples.size} righe abbreviate di prodotti mai visti:")
        appendLine()
        appendLine("| Soglia | Righe con risposta | Giuste tra quelle |")
        appendLine("|---|---|---|")
        val predictions = testExamples.map { it to stored.predict(ProductKey.of(it.line)) }
        THRESHOLDS.forEach { threshold ->
            val answered = predictions.filter { (it.second?.probability ?: 0f) >= threshold }
            val right = answered.count { it.second?.category == it.first.category }
            appendLine(
                "| $threshold | ${percent(answered.size, predictions.size)} | ${percent(right, answered.size)} |",
            )
        }
        appendLine()
        appendLine("Esempi (riga abbreviata: categoria vera -> modello):")
        appendLine()
        predictions.take(SAMPLE_LINES).forEach { (example, prediction) ->
            appendLine("- ${example.line}: ${example.category.key} -> ${prediction.label()}")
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
            .forEach { appendLine("- $it: ${stored.predict(ProductKey.of(it)).label()}") }
    }
}

private fun CategoryModel.Prediction?.label(): String =
    if (this == null) "-" else "${category.key} (${(probability * PERCENT).toInt()}%)"

internal fun percent(
    part: Int,
    whole: Int,
): String = if (whole == 0) "-" else "${part * PERCENT / whole}%"

private const val KB = 1024
private const val PERCENT = 100
private const val SAMPLE_LINES = 60
