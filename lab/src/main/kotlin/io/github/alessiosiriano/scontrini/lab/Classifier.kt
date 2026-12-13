package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.LineRecognizer
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductCatalog
import io.github.alessiosiriano.scontrini.core.category.Recognition
import kotlin.math.roundToInt
import io.github.alessiosiriano.scontrini.core.category.NameSource as RecognizedName

private const val PERCENT = 100

/** The models trained for the receipts; [nameModel] and [catalog] may be missing. */
class TrainedModels(
    val categories: CategoryModel,
    val expander: NameExpander,
    val nameModel: Answerer? = null,
    val catalog: ProductCatalog? = null,
) {
    val recognizer = LineRecognizer(categories, expander, catalog)
}

/**
 * Asks the trained models about one line through the same [LineRecognizer] the private yardstick measures (catalog,
 * classifier, expander: data only). The language model trained for names (if loaded, see `tools/colab`) is asked only
 * when the catalog recognised no product, before the expander. The category is mapped to the user's category the same
 * way the built-in dictionary is; the classifier's guess and its probability are kept in [TaskResult.guess] also when
 * too unsure to count.
 */
fun LineTask.classify(
    models: TrainedModels,
    data: UserData,
    clock: () -> Long,
): TaskResult {
    val start = clock()
    val recognition = models.recognizer.recognize(line.printed)
    val category =
        recognition.category?.takeIf { askCategory }?.let { data.defaults[it]?.let(data::category) }
    val name = if (askName) name(models, recognition) else NameAnswer()
    val guess =
        recognition.guess?.takeIf { askCategory }?.let {
            val label = data.defaults[it.category]?.let(data::category)?.name ?: it.category.key
            "$label ${(it.probability * PERCENT).roundToInt()}%"
        }
    return TaskResult(
        task = this,
        category = category,
        chosenName = null,
        writtenName = name.written,
        rejectedName = name.rejected,
        rawAnswers = listOfNotNull(name.raw),
        millis = clock() - start,
        guess = guess,
        nameSource = name.source,
        catalogGuess = recognition.product?.name?.takeIf { it != name.written },
    )
}

private class NameAnswer(
    val written: String? = null,
    val source: NameSource? = null,
    val raw: String? = null,
    val rejected: String? = null,
)

/**
 * A product the catalog recognises names the line; otherwise the language model trained for names reads it (a name
 * that does not match the line's letters is thrown away), then the expander.
 */
private fun LineTask.name(
    models: TrainedModels,
    recognition: Recognition,
): NameAnswer {
    val fromCatalog =
        when (recognition.nameSource) {
            RecognizedName.CATALOG_SURE -> NameSource.CATALOG_SURE
            RecognizedName.CATALOG -> NameSource.CATALOG
            RecognizedName.EXPANDER, null -> null
        }
    return if (fromCatalog != null) NameAnswer(recognition.name, fromCatalog) else modelOrExpander(models, recognition)
}

/** The language model trained for names, when it answers with a name that fits the line; else the expander. */
private fun LineTask.modelOrExpander(
    models: TrainedModels,
    recognition: Recognition,
): NameAnswer {
    val question = nameQuestion(line.printed)
    val raw = models.nameModel?.answer(question)
    val written = raw?.let(Prompts::name)
    val modelName = written?.takeIf { NameCheck.isConsistent(question.text, it) }
    val rejected = written?.takeIf { modelName == null }
    val expanded = recognition.name
    return when {
        modelName != null -> NameAnswer(modelName, NameSource.MODEL, raw)
        else -> NameAnswer(expanded, NameSource.EXPANDER.takeIf { expanded != null }, raw, rejected)
    }
}

/**
 * Exactly what the model was trained on: the line alone, answered by the name alone (see tools/colab). Marks a store
 * prints before the name ("R " or "NS " for its own products, "OFF." for an offer) are left out: they are no part of
 * it, and the answer is checked against the same text. A line made only of marks is asked as printed.
 */
fun nameQuestion(printed: String): Question {
    val line = printed.trim()
    val name = line.replace(STORE_MARKS, "").trim()
    return Question(name.ifEmpty { line }, NAME_PATTERN, NAME_TOKENS)
}

private val STORE_MARKS = Regex("^(?:(?:R|NS)\\s+|OFF\\.\\s*)+", RegexOption.IGNORE_CASE)

private const val NAME_PATTERN = "[^\\n]{1,60}"
private const val NAME_TOKENS = 32
