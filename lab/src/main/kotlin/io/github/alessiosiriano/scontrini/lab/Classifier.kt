package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductCatalog
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.math.roundToInt

/** Below this probability the classifier's guess is shown but counted as "non so", as the receipts app would. */
const val CLASSIFIER_THRESHOLD = 0.8f

private const val PERCENT = 100

/** The models trained for the receipts; [nameModel] and [catalog] may be missing. */
class TrainedModels(
    val categories: CategoryModel,
    val expander: NameExpander,
    val nameModel: Answerer? = null,
    val catalog: ProductCatalog? = null,
)

/**
 * Asks the trained models about one line: the category classifier when the line has no category today, and for a
 * name, in order: the product the catalog recognises, the language model trained for names (if loaded, see
 * `tools/colab`), the word expander. When the classifier is unsure, a sure catalog
 * product gives the category. The classifier's guess is mapped to the user's category the same way the built-in
 * dictionary is; the guess and its probability are kept in [TaskResult.guess] also when it is too unsure to count.
 */
fun LineTask.classify(
    models: TrainedModels,
    data: UserData,
    clock: () -> Long,
): TaskResult {
    val start = clock()
    val prediction = if (askCategory) models.categories.predict(ProductKey.of(line.printed)) else null
    val guessed = prediction?.let { data.defaults[it.category]?.let(data::category) }
    val product = if (askName || askCategory) models.catalog?.match(line.printed) else null
    val fromCatalog =
        product?.takeIf { it.sure && askCategory }?.category?.let {
            data.defaults[it]?.let(
                data::category,
            )
        }
    val category = guessed?.takeIf { prediction.probability >= CLASSIFIER_THRESHOLD } ?: fromCatalog
    val name = if (askName) name(models, product) else NameAnswer()
    val guess =
        prediction?.let {
            val label = guessed?.name ?: it.category.key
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
        catalogGuess = product?.name?.takeIf { it != name.written },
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
    product: ProductCatalog.Match?,
): NameAnswer {
    if (product != null) {
        return NameAnswer(product.name, if (product.sure) NameSource.CATALOG_SURE else NameSource.CATALOG)
    }
    val question = nameQuestion(line.printed)
    val raw = models.nameModel?.answer(question)
    val written = raw?.let(Prompts::name)
    val modelName = written?.takeIf { NameCheck.isConsistent(question.text, it) }
    val rejected = written?.takeIf { modelName == null }
    val expanded by lazy { models.expander.expand(line.printed) }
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
