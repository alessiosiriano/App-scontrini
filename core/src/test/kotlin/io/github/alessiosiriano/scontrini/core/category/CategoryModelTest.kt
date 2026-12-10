package io.github.alessiosiriano.scontrini.core.category

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CategoryModelTest {
    private val buckets = 64

    private fun modelFor(
        word: String,
        category: DefaultCategory,
    ): CategoryModel {
        val weights = FloatArray(buckets * CategoryModel.CLASSES)
        CategoryModel.Features.of(ProductKey.of(word)).forEach { piece ->
            weights[CategoryModel.slot(piece, buckets) * CategoryModel.CLASSES + category.ordinal] = 1f
        }
        return CategoryModel.of(weights, FloatArray(CategoryModel.CLASSES))
    }

    @Test
    fun `features include whole words, prefixes and letter triples`() {
        val pieces = CategoryModel.Features.of(ProductKey.of("MOZZ. FDL"))

        assertTrue("F=MOZZ" in pieces, pieces.toString())
        assertTrue("W=FDL" in pieces, pieces.toString())
        assertTrue("P3=MOZ" in pieces, pieces.toString())
        assertTrue(pieces.any { it.startsWith("T=") }, pieces.toString())
    }

    @Test
    fun `an empty line has no prediction`() {
        assertNull(modelFor("LATTE", DefaultCategory.entries.first()).predict(ProductKey.of("")))
    }

    @Test
    fun `the category with the strongest pieces wins`() {
        val category = DefaultCategory.entries.last()
        val prediction = modelFor("PROSCIUTTO", category).predict(ProductKey.of("PROSCIUTTO"))

        assertEquals(category, prediction?.category)
    }

    @Test
    fun `probabilities sum to one`() {
        val probabilities = modelFor("LATTE", DefaultCategory.entries.first()).probabilities(ProductKey.of("LATTE"))

        assertEquals(1f, probabilities.sum(), 1e-4f)
    }

    @Test
    fun `a written model reads back with the same predictions`() {
        val model = modelFor("PROSCIUTTO", DefaultCategory.entries[2])
        val bytes = ByteArrayOutputStream().also(model::write).toByteArray()
        val back = CategoryModel.read(ByteArrayInputStream(bytes))
        val key = ProductKey.of("PROSCIUTTO CRUDO")

        assertEquals(model.predict(key)?.category, back.predict(key)?.category)
        assertContentEquals(model.features(key), back.features(key))
    }

    @Test
    fun `a file that is not a model is refused`() {
        val bytes =
            ByteArrayOutputStream().also {
                java.util.zip.GZIPOutputStream(it).use { gz ->
                    gz.write(ByteArray(8))
                }
            }

        assertFailsWith<IllegalArgumentException> { CategoryModel.read(ByteArrayInputStream(bytes.toByteArray())) }
    }

    @Test
    fun `slots stay inside the table`() {
        listOf(
            "",
            "A",
            "W=PROSCIUTTO",
            "T=<MO",
        ).forEach { assertTrue(CategoryModel.slot(it, buckets) in 0 until buckets) }
    }
}
