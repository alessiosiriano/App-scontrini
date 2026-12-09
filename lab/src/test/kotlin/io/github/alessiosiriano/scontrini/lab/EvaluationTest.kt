package io.github.alessiosiriano.scontrini.lab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EvaluationTest {
    private val dairy = UserCategory(5, "Latticini e uova")
    private val pantry = UserCategory(7, "Dispensa")
    private val data = UserData(listOf(dairy, pantry), emptyMap(), emptyList(), emptyList())

    private fun task(
        line: RealLine,
        candidates: List<String> = emptyList(),
    ) = LineTask(
        line = line,
        todayCategory = null,
        todayName = null,
        ownCategoryName = null,
        askCategory = true,
        askName = true,
        nameCandidates = candidates,
        categoryExamples = emptyList(),
        nameExamples = emptyList(),
    )

    /** Answers questions in order, like a model would. */
    private fun answers(vararg replies: String): Answerer {
        val queue = ArrayDeque(replies.toList())
        return Answerer { queue.removeFirst() }
    }

    private val clock = { 0L }

    @Test
    fun `category and chosen name are checked against the user's choice`() {
        val line = RealLine("MOZZ.FDL", null, "Mozzarella fior di latte", dairy.id)
        val result = task(line, listOf("Burro", "Mozzarella fior di latte")).ask(answers("1", "2"), data, clock)
        assertEquals(dairy, result.category)
        assertEquals(Verdict.RIGHT, result.categoryVerdict)
        assertEquals("Mozzarella fior di latte", result.chosenName)
        assertEquals(Verdict.RIGHT, result.nameVerdict)
    }

    @Test
    fun `with no fitting candidate the model writes a name, kept only when it matches the line`() {
        val line = RealLine("LENT.GIGANTI", null, null, null)
        val kept = task(line, listOf("Burro")).ask(answers("2", "0", "Lenticchie giganti"), data, clock)
        assertEquals("Lenticchie giganti", kept.writtenName)
        assertEquals(Verdict.TO_JUDGE, kept.nameVerdict)
        val thrown = task(line).ask(answers("2", "Fagioli borlotti"), data, clock)
        assertNull(thrown.name)
        assertEquals("Fagioli borlotti", thrown.rejectedName)
        assertEquals(Verdict.NO_ANSWER, thrown.nameVerdict)
    }

    @Test
    fun `a copy of the line is no name`() {
        val result = task(RealLine("MOZZ.FDL", null, null, null)).ask(answers("0", "MOZZ FDL"), data, clock)
        assertNull(result.name)
        assertNull(result.rejectedName)
        assertEquals(Verdict.NO_ANSWER, result.categoryVerdict)
    }

    @Test
    fun `a short abbreviation spelled out is a name, not a copy`() {
        val result = task(RealLine("PNE", null, null, null)).copy(askCategory = false).ask(answers("Pane"), data, clock)
        assertEquals("Pane", result.writtenName)
    }

    @Test
    fun `a different category is wrong`() {
        val line = RealLine("ZXQW", null, null, dairy.id)
        val result = task(line).copy(askName = false).ask(answers("2"), data, clock)
        assertEquals(Verdict.WRONG, result.categoryVerdict)
        assertNull(result.nameVerdict)
    }

    @Test
    fun `the score counts each kind of answer`() {
        val right = task(RealLine("A", null, null, dairy.id)).copy(askName = false).ask(answers("1"), data, clock)
        val wrong = task(RealLine("B", null, null, dairy.id)).copy(askName = false).ask(answers("2"), data, clock)
        val none = task(RealLine("C", null, null, null)).copy(askName = false).ask(answers("0"), data, clock)
        val score = Score.of(listOf(right, wrong, none))
        assertEquals(1, score.categoryRight)
        assertEquals(1, score.categoryWrong)
        assertEquals(1, score.categoryNoAnswer)
    }

    @Test
    fun `names are the same ignoring case, accents and a typo, but not a different short word`() {
        assertTrue(sameName("Caffè Lavazza", "CAFFE LAVAZZA"))
        assertTrue(sameName("Mozzarella fior di latte", "Mozzarela fior di latte"))
        assertFalse(sameName("Pane", "Pera"))
        assertFalse(sameName("Uova", "Uva"))
    }
}
