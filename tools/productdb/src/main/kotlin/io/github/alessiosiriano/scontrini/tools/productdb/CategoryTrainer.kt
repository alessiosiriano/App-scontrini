package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.math.sqrt
import kotlin.random.Random

/** One training example: a receipt-like line and its category. */
class Example(
    val line: String,
    val category: DefaultCategory,
)

/**
 * Trains [CategoryModel]: multinomial logistic regression on hashed word pieces, by stochastic gradient descent with
 * per-weight step sizes (AdaGrad). Categories with few products weigh more, so that the many sweets of the databases
 * do not swallow the meat.
 */
class CategoryTrainer(
    private val buckets: Int = DEFAULT_BUCKETS,
    private val epochs: Int = DEFAULT_EPOCHS,
    private val seed: Int = 1,
) {
    private val classes = CategoryModel.CLASSES

    fun train(examples: List<Example>): CategoryModel {
        val weights = FloatArray(buckets * classes)
        val squares = FloatArray(buckets * classes) { INITIAL_SQUARE }
        val bias = FloatArray(classes)
        val classWeight = classWeights(examples)
        val encoded = examples.map { slots(it.line) to it.category.ordinal }.filter { it.first.isNotEmpty() }
        val random = Random(seed)
        repeat(epochs) {
            for ((features, target) in encoded.shuffled(random)) {
                val logits = bias.copyOf()
                for (slot in features) for (c in 0 until classes) logits[c] += weights[slot * classes + c]
                val probabilities = CategoryModel.softmax(logits)
                val weight = classWeight[target]
                for (c in 0 until classes) {
                    val gradient = (probabilities[c] - if (c == target) 1f else 0f) * weight
                    if (gradient == 0f) continue
                    bias[c] -= BIAS_RATE * gradient
                    for (slot in features) {
                        val index = slot * classes + c
                        val g = gradient + L2 * weights[index]
                        squares[index] += g * g
                        weights[index] -= RATE * g / sqrt(squares[index])
                    }
                }
            }
        }
        return CategoryModel.of(weights, bias)
    }

    private fun slots(line: String): IntArray =
        CategoryModel.Features
            .of(ProductKey.of(line))
            .map { CategoryModel.slot(it, buckets) }
            .distinct()
            .toIntArray()

    private fun classWeights(examples: List<Example>): FloatArray {
        val counts = IntArray(classes)
        examples.forEach { counts[it.category.ordinal]++ }
        val median =
            counts
                .filter { it > 0 }
                .sorted()
                .let { it[it.size / 2] }
                .toFloat()
        return FloatArray(classes) { c ->
            if (counts[c] ==
                0
            ) {
                1f
            } else {
                sqrt(median / counts[c]).coerceIn(MIN_WEIGHT, MAX_WEIGHT)
            }
        }
    }

    companion object {
        const val DEFAULT_BUCKETS = 1 shl 17
        const val DEFAULT_EPOCHS = 3
        private const val RATE = 0.2f
        private const val BIAS_RATE = 0.01f
        private const val L2 = 1e-6f
        private const val INITIAL_SQUARE = 0.1f
        private const val MIN_WEIGHT = 0.3f
        private const val MAX_WEIGHT = 3f
    }
}
