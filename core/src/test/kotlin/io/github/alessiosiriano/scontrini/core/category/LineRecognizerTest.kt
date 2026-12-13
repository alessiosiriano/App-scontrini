package io.github.alessiosiriano.scontrini.core.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class LineRecognizerTest {
    private val buckets = 64

    /** A model that puts [strength] on [category] for every piece of [word]. */
    private fun model(
        word: String,
        category: DefaultCategory,
        strength: Float,
    ): CategoryModel {
        val weights = FloatArray(buckets * CategoryModel.CLASSES)
        CategoryModel.Features.of(ProductKey.of(word)).forEach { piece ->
            weights[CategoryModel.slot(piece, buckets) * CategoryModel.CLASSES + category.ordinal] += strength
        }
        return CategoryModel.of(weights, FloatArray(CategoryModel.CLASSES))
    }

    private val catalog =
        ProductCatalog.of(
            listOf(
                ProductCatalog.Entry(5, DefaultCategory.DAIRY_EGGS, "Granarolo", "Mozzarella di bufala campana"),
                ProductCatalog.Entry(1, DefaultCategory.FROZEN, "", "Piselli finissimi"),
                ProductCatalog.Entry(1, DefaultCategory.PANTRY, "", "Piselli fini"),
            ),
        )
    private val expander = NameExpander.of(mapOf("divella" to 3, "ditalini" to 10, "pat" to 1), emptyMap())

    @Test
    fun `a product the catalog is sure of gives name and category`() {
        val recognizer = LineRecognizer(model("X", DefaultCategory.MEAT, 1f), expander, catalog)

        val result = recognizer.recognize("GRANAROLO MOZZ.DI BUFALA CAMP")

        assertEquals("Granarolo mozzarella di bufala campana", result.name)
        assertEquals(NameSource.CATALOG_SURE, result.nameSource)
        assertEquals(DefaultCategory.DAIRY_EGGS, result.category)
        assertEquals(CategorySource.CATALOG_SURE, result.categorySource)
    }

    @Test
    fun `an unsure product gives its category only when the classifier agrees`() {
        val agreeing = LineRecognizer(model("PISELLI", DefaultCategory.FROZEN, 0.2f), expander, catalog)
        val disagreeing = LineRecognizer(model("PISELLI", DefaultCategory.PANTRY, 0.2f), expander, catalog)

        val agreed = agreeing.recognize("PISELLI FIN")
        assertEquals(NameSource.CATALOG, agreed.nameSource)
        assertEquals(DefaultCategory.FROZEN, agreed.category)
        assertEquals(CategorySource.AGREEMENT, agreed.categorySource)
        assertNull(disagreeing.recognize("PISELLI FIN").category)
    }

    @Test
    fun `the classifier alone counts only when sure enough`() {
        val sure = LineRecognizer(model("SCOTTEX", DefaultCategory.HOUSEHOLD, 3f), expander, catalog)
        val unsure = LineRecognizer(model("SCOTTEX", DefaultCategory.HOUSEHOLD, 0.1f), expander, catalog)

        assertEquals(DefaultCategory.HOUSEHOLD, sure.recognize("SCOTTEX").category)
        assertEquals(CategorySource.CLASSIFIER, sure.recognize("SCOTTEX").categorySource)
        assertNull(unsure.recognize("SCOTTEX").category)
    }

    @Test
    fun `without a product the expander names the line, without the stub of a cut word`() {
        val recognizer = LineRecognizer(null, expander, catalog)

        val result = recognizer.recognize("R DIVELLA DITALINI PAT")

        assertEquals("Divella ditalini", result.name)
        assertEquals(NameSource.EXPANDER, result.nameSource)
        assertNull(result.category)
    }
}
