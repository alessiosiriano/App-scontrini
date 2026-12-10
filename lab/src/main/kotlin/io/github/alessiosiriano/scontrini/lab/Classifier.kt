package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.math.roundToInt

/** Below this probability the classifier's guess is shown but counted as "non so", as the receipts app would. */
const val CLASSIFIER_THRESHOLD = 0.8f

private const val PERCENT = 100

/**
 * Asks the trained models about one line: the category classifier when the line has no category today, the word
 * expander when it needs a name. The classifier's guess is mapped to the user's category the same way the built-in
 * dictionary is; the guess and its probability are kept in [TaskResult.guess] also when it is too unsure to count.
 */
fun LineTask.classify(
    model: CategoryModel,
    expander: NameExpander,
    data: UserData,
    clock: () -> Long,
): TaskResult {
    val start = clock()
    val prediction = if (askCategory) model.predict(ProductKey.of(line.printed)) else null
    val guessed = prediction?.let { data.defaults[it.category]?.let(data::category) }
    val category = guessed?.takeIf { prediction.probability >= CLASSIFIER_THRESHOLD }
    val written = if (askName) expander.expand(line.printed) else null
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
        rejectedName = null,
        rawAnswers = emptyList(),
        millis = clock() - start,
        guess = guess,
    )
}
