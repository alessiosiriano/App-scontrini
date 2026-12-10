package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CategoryModelTrainingTest {
    @Test
    fun `abbreviated lines are upper case, short and repeatable with the same seed`() {
        val first = List(20) { ReceiptAbbreviator(Random(7)).line("Prosciutto crudo di Parma stagionato", "Rovagnati") }
        val second =
            List(20) { ReceiptAbbreviator(Random(7)).line("Prosciutto crudo di Parma stagionato", "Rovagnati") }

        assertEquals(first, second)
        first.forEach { line ->
            assertEquals(line.uppercase(), line)
            assertTrue(line.length <= MAX_WIDTH, line)
        }
    }

    @Test
    fun `the trainer learns to tell two kinds of products apart`() {
        val random = Random(3)
        val abbreviator = ReceiptAbbreviator(random)
        val meat = DefaultCategory.entries[1]
        val household = DefaultCategory.entries.last()
        val examples =
            List(200) {
                if (it % 2 == 0) {
                    Example(abbreviator.line("Prosciutto crudo affettato", ""), meat)
                } else {
                    Example(abbreviator.line("Detersivo piatti limone", ""), household)
                }
            }

        val model = CategoryTrainer(buckets = 1 shl 12, epochs = 3).train(examples)

        assertEquals(meat, model.predict(ProductKey.of("PROSC.CRUDO"))?.category)
        assertEquals(household, model.predict(ProductKey.of("DET.PIATTI"))?.category)
    }

    private companion object {
        const val MAX_WIDTH = 30
    }
}
