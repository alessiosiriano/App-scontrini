package io.github.alessiosiriano.scontrini.core.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProductWordTableTest {
    private val table =
        ProductWordTable.parse(
            sequenceOf(
                "# comment",
                "LENTICCHIE\tpantry\t40\t42",
                "LENTI\tpantry\t3\t3",
                "FILETTI\tfish\t10\t20",
                "SGOMBRO\tfish\t30\t31",
                "SALMONE\tfish\t50\t52",
                "SALAME\tcold_cuts\t60\t61",
                "SALATINI\tbreakfast_sweets\t60\t61",
                "RARO\tdairy_eggs\t2\t2",
                "~LAVAZZA\tbreakfast_sweets\t80\t81",
                "~VALLE VERDE\tpantry\t9\t10",
                "~COOP\tpantry\t100\t900",
            ),
        )

    private fun categoryOf(text: String) = table.categoryOf(ProductKey.of(text))

    @Test
    fun `a known word decides`() {
        assertEquals(DefaultCategory.FISH, categoryOf("SGOMBRO AL NATURALE"))
    }

    @Test
    fun `an abbreviation counts as the beginning of the words it starts`() {
        assertEquals(DefaultCategory.PANTRY, categoryOf("LENT.GIGANTI"))
    }

    @Test
    fun `an abbreviation shared by words of different categories decides nothing`() {
        assertNull(categoryOf("SALA. PICCANTE"))
    }

    @Test
    fun `an ambiguous word leaves the decision to the next word`() {
        assertEquals(DefaultCategory.FISH, categoryOf("FILETTI DI SGOMBRO"))
        assertNull(categoryOf("FILETTI QWERTY"))
    }

    @Test
    fun `a word seen on too few products decides nothing`() {
        assertNull(categoryOf("RARO"))
    }

    @Test
    fun `short words are ignored`() {
        assertNull(categoryOf("LEN"))
    }

    @Test
    fun `brands count only when no word decides, also brands of several words`() {
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("ALTU.LAVAZZA 250G"))
        assertEquals(DefaultCategory.PANTRY, categoryOf("QWERTY VALLE VERDE"))
        assertEquals(DefaultCategory.FISH, categoryOf("SALMONE LAVAZZA"))
    }

    @Test
    fun `a brand on products of every kind decides nothing`() {
        assertNull(categoryOf("QWERTY COOP"))
    }

    @Test
    fun `the shipped table loads`() {
        assertTrue(ProductWordTable.shipped.size >= 0)
    }
}
