package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.math.roundToInt

/** Below this probability the classifier's guess is shown but counted as "non so", as the receipts app would. */
const val CLASSIFIER_THRESHOLD = 0.8f

private const val PERCENT = 100

/**
 * Asks the trained models about one line: the category classifier when the line has no category today, the
 * language model trained for names (if loaded, see `tools/colab`) or else the word expander when it needs a name.
 * The classifier's guess is mapped to the user's category the same way the built-in dictionary is; the guess and its
 * probability are kept in [TaskResult.guess] also when it is too unsure to count.
 */
fun LineTask.classify(
    model: CategoryModel,
    expander: NameExpander,
    data: UserData,
    nameModel: Answerer? = null,
    clock: () -> Long,
): TaskResult {
    val start = clock()
    val prediction = if (askCategory) model.predict(ProductKey.of(line.printed)) else null
    val guessed = prediction?.let { data.defaults[it.category]?.let(data::category) }
    val category = guessed?.takeIf { prediction.probability >= CLASSIFIER_THRESHOLD }
    // The language model trained for names reads the line first; a name that does not match the line's letters is
    // thrown away and the expander answers instead.
    val question = nameQuestion(line.printed)
    val raw = if (askName && nameModel != null) nameModel.answer(question) else null
    val modelName = raw?.let(Prompts::name)?.takeIf { NameCheck.isConsistent(question.text, it) }
    val rejected = raw?.let(Prompts::name)?.takeIf { modelName == null }
    val written = if (askName) modelName ?: expander.expand(line.printed) else null
    val guess =
        prediction?.let {
            val name = guessed?.name ?: it.category.key
            "$name ${(it.probability * PERCENT).roundToInt()}%"
        }
    return TaskResult(
        task = this,
        category = category,
        chosenName = null,
        writtenName = written,
        rejectedName = rejected,
        rawAnswers = listOfNotNull(raw),
        millis = clock() - start,
        guess = guess,
    )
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
