package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.CategoryDictionary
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
    fun `a pair keeps the readable words still on the line, accents included`() {
        val random = Random(5)
        repeat(30) {
            val (line, name) = checkNotNull(ReceiptAbbreviator(random).pair("Caffè macinato per moka", "Lavazza"))
            val words = name.lowercase().split(' ')

            assertTrue(words.all { it in setOf("caffè", "macinato", "per", "moka", "lavazza") }, name)
            assertEquals(line.split(' ').size, words.size, "$line -> $name")
        }
    }

    @Test
    fun `a pair copies the name as written, apostrophes and brand capitals included`() {
        val random = Random(9)
        val names = List(40) { ReceiptAbbreviator(random).pair("PASTA ALL'UOVO", "Barilla")?.second }.toSet()

        assertTrue("Pasta all'uovo" in names || "Barilla pasta all'uovo" in names, names.toString())
        assertTrue(names.filterNotNull().all { "all uovo" !in it }, names.toString())
    }

    @Test
    fun `store style lines carry the store marks, never the readable name`() {
        val abbreviator = ReceiptAbbreviator(Random(11), storeStyle = true)
        val pairs = List(300) { checkNotNull(abbreviator.pair("Prosciutto cotto senza polifosfati", "Rovagnati")) }
        val marks = Regex("^(?:R |R|OFF\\. ?|NS )")

        assertTrue(pairs.count { (line, _) -> line.startsWith("R ") } > 50)
        assertTrue(pairs.any { (line, _) -> line.startsWith("OFF.") })
        assertTrue(pairs.any { (line, _) -> "S/" in line })
        pairs.forEach { (line, name) ->
            assertTrue(line.replace(marks, "").length <= STORE_WIDTH, line)
            assertTrue(name.split(' ').none { it.uppercase() in setOf("R", "OFF", "NS") }, name)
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

    @Test
    fun `no made-up product type contradicts the built-in dictionary`() {
        val conflicts =
            NonFoodCatalog.load().sections.flatMap { (category, section) ->
                section.types.mapNotNull { type ->
                    val dictionary = CategoryDictionary.categoryOf(ProductKey.of(type))
                    "$type: $category, dictionary $dictionary".takeIf {
                        dictionary != null && dictionary != category && type !in DICTIONARY_WRONG
                    }
                }
            }

        assertEquals(emptyList(), conflicts)
    }

    private companion object {
        /**
         * Types where the dictionary reads one word alone and is wrong ("SALE" is pantry, but dishwasher salt is
         * household): the made-up names teach the model the right category.
         */
        val DICTIONARY_WRONG =
            setOf(
                "sale lavastoviglie",
                "sacchetti gelo",
                "sacchetti freezer",
                "deodorante ambiente",
                "latte detergente",
                "burrocacao",
            )

        const val MAX_WIDTH = 30
        const val STORE_WIDTH = 22
    }
}
