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
                "~PASQUA\talcohol\t25\t25",
                "PASQUA\tbreakfast_sweets\t170\t172",
                "~MULLER\tdairy_eggs\t120\t124",
                "MULLER\tdairy_eggs\t24\t40",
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
    fun `the first known word decides, even when it is ambiguous`() {
        // "FILETTI" is fish and meat: "SGOMBRO" after it only describes it, as "PROS" in "TORT.INI-PROS/CRUDO".
        assertNull(categoryOf("FILETTI DI SGOMBRO"))
        assertEquals(DefaultCategory.FISH, categoryOf("QWERTY SGOMBRO"))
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
    fun `a clear brand decides first, also a brand of several words`() {
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("ALTU.LAVAZZA 250G"))
        assertEquals(DefaultCategory.PANTRY, categoryOf("QWERTY VALLE VERDE"))
    }

    @Test
    fun `a brand whose name is a word of another category does not decide`() {
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("QWERTY PASQUA"))
        // An unclear word mostly of the brand's own category keeps the brand.
        assertEquals(DefaultCategory.DAIRY_EGGS, categoryOf("MULLER CREMOSO"))
    }

    @Test
    fun `a brand on products of every kind decides nothing`() {
        assertNull(categoryOf("QWERTY COOP"))
    }

    @Test
    fun `the shipped table knows thousands of words`() {
        assertTrue(ProductWordTable.shipped.size > MIN_SHIPPED_ENTRIES)
    }

    @Test
    fun `the shipped table on lines read from receipts`() {
        val shipped = ProductWordTable.shipped

        fun of(text: String) = shipped.categoryOf(ProductKey.of(text))
        assertEquals(DefaultCategory.PANTRY, of("LENT.GIGANTI VVERDEB"))
        assertEquals(DefaultCategory.PERSONAL_CARE, of("SPAZZ. DENTI"))
        assertEquals(DefaultCategory.FROZEN, of("R FROSTA BASTONCINI MER"))
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, of("R VERGANI TORRONCINI RI"))
        assertNull(of("R TORT.INI-PROS/CRUDO G"))
    }

    private companion object {
        const val MIN_SHIPPED_ENTRIES = 3000
    }
}
