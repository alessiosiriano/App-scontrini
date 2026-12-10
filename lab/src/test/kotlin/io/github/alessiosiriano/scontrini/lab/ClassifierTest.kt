package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ClassifierTest {
    private val dairy = UserCategory(5, "Latticini e uova")
    private val data =
        UserData(listOf(dairy), mapOf(DefaultCategory.DAIRY_EGGS to dairy.id), emptyList(), emptyList())
    private val buckets = 64

    /** A model that puts [strength] on dairy for every piece of [word]. */
    private fun model(
        word: String,
        strength: Float,
    ): CategoryModel {
        val weights = FloatArray(buckets * CategoryModel.CLASSES)
        CategoryModel.Features.of(ProductKey.of(word)).forEach { piece ->
            weights[CategoryModel.slot(piece, buckets) * CategoryModel.CLASSES + DefaultCategory.DAIRY_EGGS.ordinal] +=
                strength
        }
        return CategoryModel.of(weights, FloatArray(CategoryModel.CLASSES))
    }

    private fun task(line: RealLine) =
        LineTask(
            line = line,
            todayCategory = null,
            todayName = null,
            ownCategoryName = null,
            askCategory = true,
            askName = true,
            nameCandidates = emptyList(),
            categoryExamples = emptyList(),
            nameExamples = emptyList(),
        )

    @Test
    fun `a sure guess becomes the user's category and is checked, the name is not asked`() {
        val line = RealLine("MOZZARELLA", null, null, dairy.id)
        val result = task(line).classify(model("MOZZARELLA", 1f), data) { 0L }

        assertEquals(dairy, result.category)
        assertEquals(Verdict.RIGHT, result.categoryVerdict)
        assertNull(result.nameVerdict)
        assertTrue(result.guess.orEmpty().startsWith("Latticini e uova"), result.guess)
    }

    @Test
    fun `an unsure guess is shown but counts as no answer`() {
        val line = RealLine("MOZZARELLA", null, null, dairy.id)
        val result = task(line).classify(model("MOZZARELLA", 0.05f), data) { 0L }

        assertNull(result.category)
        assertEquals(Verdict.NO_ANSWER, result.categoryVerdict)
        assertTrue(result.guess != null)
    }
}
