package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.math.roundToInt

/** Below this probability the classifier's guess is shown but counted as "non so", as the receipts app would. */
const val CLASSIFIER_THRESHOLD = 0.8f

private const val PERCENT = 100

/**
 * Asks the category classifier about one line. It only knows categories, so the name is never asked; its guess is
 * mapped to the user's category the same way the built-in dictionary is. The guess and its probability are kept in
 * [TaskResult.guess] also when it is too unsure to count.
 */
fun LineTask.classify(
    model: CategoryModel,
    data: UserData,
    clock: () -> Long,
): TaskResult {
    val start = clock()
    val prediction = model.predict(ProductKey.of(line.printed))
    val guessed = prediction?.let { data.defaults[it.category]?.let(data::category) }
    val category = guessed?.takeIf { prediction.probability >= CLASSIFIER_THRESHOLD }
    val guess =
        prediction?.let {
            val name = guessed?.name ?: it.category.key
            "$name ${(it.probability * PERCENT).roundToInt()}%"
        }
    return TaskResult(
        task = copy(askCategory = true, askName = false),
        category = category,
        chosenName = null,
        writtenName = null,
        rejectedName = null,
        rawAnswers = emptyList(),
        millis = clock() - start,
        guess = guess,
    )
}
