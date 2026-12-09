package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import io.github.alessiosiriano.scontrini.core.category.ProductRule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlannerTest {
    private val dairy = UserCategory(5, "Latticini e uova")
    private val pantry = UserCategory(7, "Dispensa")

    private fun rule(
        printed: String,
        name: String?,
        category: Long?,
        at: Long = 1,
    ) = ProductRule(ProductKey.of(printed), "Lidl", name, category, at)

    private fun data(
        rules: List<ProductRule>,
        lines: List<RealLine>,
    ) = UserData(
        categories = listOf(dairy, pantry),
        defaults = mapOf(DefaultCategory.DAIRY_EGGS to dairy.id, DefaultCategory.PANTRY to pantry.id),
        rules = rules,
        lines = lines,
    )

    @Test
    fun `a line the user sorted is replayed without the user's correction of that text`() {
        val rules =
            listOf(
                rule("ZXQW.KLMB", "Zxqw klmb", pantry.id),
                rule("ZXQWAA.KLM", "Zxqwaa klmbaa", pantry.id),
                rule("ZXQWZZ ALTRO", "Prodotto diverso", pantry.id),
                rule("ZXQWBB KLM", "Zxqwbb klm", pantry.id),
            )
        val line = RealLine("ZXQW.KLMB", "Lidl", "Zxqw klmb", pantry.id)
        val task = Planner.plan(data(rules, listOf(line))).single()
        assertTrue(task.hasUserAnswer)
        assertEquals("Dispensa", task.ownCategoryName)
        // Only names the line can abbreviate are offered; the line's own correction never is.
        assertEquals(listOf("Zxqwaa klmbaa"), task.nameCandidates)
        assertEquals(3, task.categoryExamples.size)
        // An example is only useful when its name spells out its text: "Prodotto diverso" does not, "Zxqwbb klm" is a
        // copy of its text.
        assertEquals(listOf(Example("ZXQWAA KLM", "Zxqwaa klmbaa")), task.nameExamples)
    }

    @Test
    fun `a saved text with a weight is still an example`() {
        val rules = listOf(rule("MOZZ.FDL 125G", "Mozzarella fior di latte 125 g", dairy.id))
        val line = RealLine("MOZZ.FDL", "Lidl", null, dairy.id)
        val task = Planner.plan(data(rules, listOf(line))).single()
        assertEquals(listOf("Mozzarella fior di latte 125 g"), task.nameExamples.map { it.answer })
    }

    @Test
    fun `unrelated products are never examples`() {
        val rules = listOf(rule("CUKI VASCHETTA", "Cuki vaschetta alluminio", pantry.id))
        val line = RealLine("PAN.TIPO 0", "Lidl", "Pane tipo 0", pantry.id)
        val task = Planner.plan(data(rules, listOf(line))).single()
        assertTrue(task.nameExamples.isEmpty())
        assertTrue(task.nameCandidates.isEmpty())
    }

    @Test
    fun `a correction of the same text read differently is left out too`() {
        val rules = listOf(rule("ZXQW KLMRUA", null, pantry.id))
        val line = RealLine("ZXQW KLMBUA", "Lidl", null, pantry.id)
        val task = Planner.plan(data(rules, listOf(line))).single()
        assertTrue(task.askCategory)
    }

    @Test
    fun `a sorted product bought at two stores counts once`() {
        val lines = listOf(RealLine("ZUQAKLMB", "Lidl", null, pantry.id), RealLine("ZUQAKLMB", "Coop", null, pantry.id))
        assertEquals(1, Planner.plan(data(emptyList(), lines)).size)
    }

    @Test
    fun `lines the app already sorts are not asked`() {
        val known = RealLine("MOZZARELLA", "Lidl", null, null)
        assertTrue(Planner.plan(data(emptyList(), listOf(known))).isEmpty())
    }

    @Test
    fun `an unknown line is asked for its category, an abbreviated one also for its name`() {
        val plain = RealLine("ZUQAKLMB", null, null, null)
        val short = RealLine("ZXQ.KLMB", null, null, null)
        val tasks = Planner.plan(data(emptyList(), listOf(plain, short))).associateBy { it.line.printed }
        assertTrue(tasks.getValue("ZUQAKLMB").askCategory)
        assertFalse(tasks.getValue("ZUQAKLMB").askName)
        assertTrue(tasks.getValue("ZXQ.KLMB").askName)
        assertNull(tasks.getValue("ZXQ.KLMB").todayCategory)
    }

    @Test
    fun `the same product at the same store is asked once, preferring the line the user sorted`() {
        val left = RealLine("ZXQWKLMB", "Lidl", null, null)
        val sorted = RealLine("ZXQWKLMB", "Lidl", null, pantry.id)
        val task = Planner.plan(data(emptyList(), listOf(left, sorted))).single()
        assertEquals(pantry.id, task.line.ownCategoryId)
    }

    @Test
    fun `abbreviations are a dot inside a word or a word without vowels`() {
        assertTrue(Planner.looksAbbreviated("MOZZ.FDL"))
        assertTrue(Planner.looksAbbreviated("GRAN PZZ"))
        assertTrue(Planner.looksAbbreviated("LAT. PS"))
        assertFalse(Planner.looksAbbreviated("MOZZARELLA 125G"))
        assertFalse(Planner.looksAbbreviated("ACQUA 1,5L"))
    }
}
