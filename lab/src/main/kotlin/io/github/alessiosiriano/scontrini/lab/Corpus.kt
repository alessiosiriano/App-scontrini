package io.github.alessiosiriano.scontrini.lab

import android.content.res.AssetManager
import android.os.SystemClock
import io.github.alessiosiriano.scontrini.core.category.Categorizer
import io.github.alessiosiriano.scontrini.core.category.CategoryChoice
import io.github.alessiosiriano.scontrini.core.receipt.ReceiptParser

/** A product line before the model has answered, with what the app would say today. */
data class PendingLine(
    val printed: String,
    val store: String?,
    val dictionaryCategory: String?,
    val doubtful: Boolean,
)

/**
 * The receipts of the test corpus (invented ones in this public repository), bundled as assets, read with the app's
 * own parser and dictionary.
 */
class Corpus(
    private val assets: AssetManager,
    /** The user's categories in DefaultCategory order. */
    private val categories: List<String>,
) {
    private val categorizer = Categorizer(emptyList())

    /** Every distinct product line of the corpus, receipt by receipt. Reads files: call it off the main thread. */
    fun lines(): List<PendingLine> =
        assets
            .list("")
            .orEmpty()
            .filter { it.endsWith(".txt") }
            .sorted()
            .flatMap { file ->
                val receipt = ReceiptParser.parse(assets.open(file).bufferedReader().use { it.readText() })
                receipt.items.map { lineOf(it.description, receipt.store) }
            }.distinctBy { it.printed.uppercase() }

    fun lineOf(
        printed: String,
        store: String?,
    ): PendingLine {
        val choice = categorizer.classify(printed, store).category
        val dictionary = (choice as? CategoryChoice.Suggested)?.let { categories.getOrNull(it.category.ordinal) }
        return PendingLine(printed, store, dictionary, LabPrompt.isDoubtful(printed, dictionary != null))
    }
}

/** Asks [model] about this line and measures how long it takes. Blocks: call it off the main thread. */
fun PendingLine.ask(
    model: ModelRunner,
    categories: List<String>,
): LineResult {
    val start = SystemClock.elapsedRealtime()
    val answer = model.answer(LabPrompt.build(printed, store, categories))
    val millis = SystemClock.elapsedRealtime() - start
    val suggestion = LabPrompt.parse(answer, categories)
    return LineResult(printed, store, dictionaryCategory, doubtful, suggestion, answer, millis)
}
