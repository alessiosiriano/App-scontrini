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

    @Test
    fun `the non-food catalog makes products for every type, with known categories only`() {
        val catalog =
            NonFoodCatalog.parse(
                """
                # comment
                [household]
                types: guanti, spugna
                details: x10
                brands: Vileda
                [other]
                types: pile
                """.trimIndent(),
            )

        val products = catalog.products(Random(1), perType = 3)

        assertEquals(9, products.size)
        assertEquals(6, products.count { it.category == DefaultCategory.HOUSEHOLD })
        assertTrue(products.all { it.name.startsWith("guanti") || it.name.startsWith("spugna") || it.name == "pile" })
    }

    @Test
    fun `the shipped non-food catalog reads`() {
        val products = NonFoodCatalog.load().products(Random(1), perType = 1)

        assertTrue(products.any { it.category == DefaultCategory.PERSONAL_CARE })
        assertTrue(products.any { it.name.startsWith("guanti") && it.category == DefaultCategory.HOUSEHOLD })
    }

    private companion object {
        const val MAX_WIDTH = 30
    }
}
