package io.github.alessiosiriano.scontrini.tools.productdb

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductWordTable
import java.io.File
import java.util.zip.GZIPOutputStream
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProductDbTest {
    @Test
    fun `the first matching rule wins and globs match any text`() {
        val rules =
            CategoryRules.parse(
                """
                [food]
                en:frozen-foods frozen
                en:vegetables fruit_vegetables
                [nonfood]
                *detergent* household
                """.trimIndent(),
            )

        val food = checkNotNull(rules["food"])
        assertEquals(DefaultCategory.FROZEN, food.categoryOf(listOf("en:vegetables", "en:frozen-foods")))
        assertNull(food.categoryOf(listOf("en:laundry-detergents")))
        assertEquals(
            DefaultCategory.HOUSEHOLD,
            checkNotNull(rules["nonfood"]).categoryOf(listOf("fr:laundry-detergents")),
        )
    }

    @Test
    fun `the shipped rules load`() {
        val rules = CategoryRules.load()
        assertEquals(setOf("food", "nonfood"), rules.keys)
        assertEquals(DefaultCategory.PANTRY, rules.getValue("food").categoryOf(listOf("en:canned-fishes", "en:fishes")))
    }

    @Test
    fun `words without numbers and with enough products in one category make the table`() {
        val counter = WordCounter()
        repeat(5) { counter.add(listOf("Lenticchie secche 500g sgusciate"), "Valle Verde", DefaultCategory.PANTRY) }
        counter.add(listOf("Filetti di sgombro"), "", DefaultCategory.FISH)
        counter.add(listOf("Filetti di pollo"), "", DefaultCategory.MEAT)

        val lines = counter.tableLines()

        assertTrue("LENTICCHIE\tpantry\t5\t5" in lines)
        assertTrue("SECCHE\tpantry\t5\t5" in lines)
        assertTrue("~VALLE VERDE\tpantry\t5\t5" in lines)
        // Only the first two words name the product; numbers and words on fewer than 5 products are left out.
        assertTrue(lines.none { it.startsWith("SGUSCIATE") || it.startsWith("SOOG") || it.startsWith("FILETTI") })
    }

    @Test
    fun `a tiny export becomes a table and a report`() {
        val dir = createTempDirectory().toFile()
        val columns = "code\tproduct_name\tbrands\tcategories_tags\tcountries_tags"
        val food =
            gz(
                dir,
                "food",
                columns,
                List(5) { "$it\tLenticchie giganti\tValle Verde\ten:legumes,en:dried-legumes\ten:italy" } +
                    "9\tLentilles\tX\ten:dried-legumes\ten:france",
            )
        val beauty = gz(dir, "beauty", columns, List(5) { "$it\tBagnoschiuma idratante\tNeutro\t\ten:italy" })
        val empty = gz(dir, "empty", columns, emptyList())
        val corpus = File(dir, "corpus").apply { mkdirs() }
        File(corpus, "a.txt").writeText("LENT.GIGANTI VVERDEB 1,98 B\nTOTALE 1,98\n")
        val table = File(dir, "table.txt")
        val report = File(dir, "report.md")

        main(
            arrayOf(
                table.path,
                report.path,
                corpus.path,
                "FOOD=${food.path}",
                "BEAUTY=${beauty.path}",
                "PET_FOOD=${empty.path}",
                "PRODUCTS=${empty.path}",
                "--min-food-products=1",
            ),
        )

        val parsed = ProductWordTable.parse(table.readLines().asSequence())
        assertEquals(DefaultCategory.PANTRY, parsed.categoryOf(ProductKey.of("LENT.GIGANTI")))
        assertEquals(DefaultCategory.PERSONAL_CARE, parsed.categoryOf(ProductKey.of("BAGNOSC.")))
        assertNull(parsed.categoryOf(ProductKey.of("LENTILLES")))
        assertTrue(report.readText().contains("Open Food Facts | 6 | 5 | 5"))
    }

    @Test
    fun `an export without the needed columns stops the job`() {
        val dir = createTempDirectory().toFile()
        val food = gz(dir, "food", "code\tproduct_name", listOf("1\tLenticchie"))
        val corpus = File(dir, "corpus").apply { mkdirs() }

        assertFailsWith<IllegalStateException> {
            main(arrayOf(File(dir, "t").path, File(dir, "r").path, corpus.path, "FOOD=${food.path}"))
        }
    }

    private fun gz(
        dir: File,
        name: String,
        header: String,
        rows: List<String>,
    ): File =
        File(dir, "$name.csv.gz").also { file ->
            val text = (listOf(header) + rows).joinToString("\n")
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(text) }
        }
}
