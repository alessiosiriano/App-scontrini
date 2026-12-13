package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.category.CategoryModel
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.NameExpander
import io.github.alessiosiriano.scontrini.core.category.ProductCatalog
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
    private val expander = NameExpander.of(mapOf("mozzarella" to 10, "bufala" to 5), emptyMap())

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

    private fun task(
        line: RealLine,
        askName: Boolean = false,
    ) = LineTask(
        line = line,
        todayCategory = null,
        todayName = null,
        ownCategoryName = null,
        askCategory = true,
        askName = askName,
        nameCandidates = emptyList(),
        categoryExamples = emptyList(),
        nameExamples = emptyList(),
    )

    @Test
    fun `a sure guess becomes the user's category and is checked`() {
        val line = RealLine("MOZZARELLA", null, null, dairy.id)
        val result = task(line).classify(TrainedModels(model("MOZZARELLA", 1f), expander), data) { 0L }

        assertEquals(dairy, result.category)
        assertEquals(Verdict.RIGHT, result.categoryVerdict)
        assertNull(result.nameVerdict)
        assertTrue(result.guess.orEmpty().startsWith("Latticini e uova"), result.guess)
    }

    @Test
    fun `an unsure guess is shown but counts as no answer`() {
        val line = RealLine("MOZZARELLA", null, null, dairy.id)
        val result = task(line).classify(TrainedModels(model("MOZZARELLA", 0.05f), expander), data) { 0L }

        assertNull(result.category)
        assertEquals(Verdict.NO_ANSWER, result.categoryVerdict)
        assertTrue(result.guess != null)
    }

    @Test
    fun `the expander writes the name when the line needs one`() {
        val line = RealLine("MOZZ. BUF.", null, "Mozzarella bufala", dairy.id)
        val result = task(line, askName = true).classify(TrainedModels(model("MOZZARELLA", 1f), expander), data) { 0L }

        assertEquals("Mozzarella bufala", result.writtenName)
        assertEquals(Verdict.RIGHT, result.nameVerdict)
    }

    @Test
    fun `a trained name model writes first, and its name is checked against the line`() {
        val line = RealLine("MOZZ. BUF.", null, "Mozzarella di bufala", dairy.id)
        val good =
            task(
                line,
                askName = true,
            ).classify(TrainedModels(model("X", 1f), expander, { "Mozzarella di bufala" }), data) { 0L }
        val invented =
            task(
                line,
                askName = true,
            ).classify(TrainedModels(model("X", 1f), expander, { "Burrata pugliese" }), data) { 0L }

        assertEquals("Mozzarella di bufala", good.writtenName)
        assertEquals(Verdict.RIGHT, good.nameVerdict)
        assertEquals("Burrata pugliese", invented.rejectedName)
        assertEquals("Mozzarella bufala", invented.writtenName)
    }

    @Test
    fun `a name without the store marks is kept`() {
        val line = RealLine("OFF.MOZZ. BUF.", null, "Mozzarella bufala", dairy.id)
        val result =
            task(
                line,
                askName = true,
            ).classify(TrainedModels(model("X", 1f), expander, { "Mozzarella bufala" }), data) { 0L }

        assertNull(result.rejectedName)
        assertEquals("Mozzarella bufala", result.writtenName)
    }

    @Test
    fun `a product the catalog is sure of names the line and gives the category`() {
        val catalog =
            ProductCatalog.of(
                listOf(
                    ProductCatalog.Entry(5, DefaultCategory.DAIRY_EGGS, "Granarolo", "Mozzarella di bufala campana"),
                    ProductCatalog.Entry(2, DefaultCategory.MEAT, "", "Polpette di manzo"),
                ),
            )
        val line = RealLine("R MOZZ.DI BUFALA CAMP", null, null, null)
        val result =
            task(line, askName = true).classify(
                TrainedModels(model("X", 0.05f), expander, { "Burrata pugliese" }, catalog),
                data,
            ) { 0L }

        assertEquals("Mozzarella di bufala campana", result.writtenName)
        assertEquals(NameSource.CATALOG_SURE, result.nameSource)
        assertEquals(dairy, result.category)
        assertTrue(result.rawAnswers.isEmpty())
    }

    @Test
    fun `the name question is the line alone`() {
        assertEquals("PROSC.CRUDO", nameQuestion("  PROSC.CRUDO ").text)
        assertEquals("LENTI P.COTTO GRIGL.R", nameQuestion("R LENTI P.COTTO GRIGL.R").text)
        assertEquals("IGIENIDA SCOTTEX", nameQuestion("OFF.IGIENIDA SCOTTEX").text)
        assertEquals("RISO", nameQuestion("RISO").text)
        assertEquals("OFF.", nameQuestion("OFF.").text)
    }
}
