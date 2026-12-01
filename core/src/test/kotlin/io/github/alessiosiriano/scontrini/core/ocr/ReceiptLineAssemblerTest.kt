package io.github.alessiosiriano.scontrini.core.ocr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

class ReceiptLineAssemblerTest {
    private fun fragment(
        text: String,
        left: Int,
        top: Int,
        width: Int = 100,
        height: Int = 20,
    ) = TextFragment(text, left, top, left + width, top + height)

    @Test
    fun `puts names and prices from separate blocks back on the same row`() {
        // The engine returns the name column first, then the price column.
        val fragments =
            listOf(
                fragment("LATTE PS 1L", left = 10, top = 100),
                fragment("PANE COMUNE", left = 10, top = 130),
                fragment("1,29", left = 400, top = 101),
                fragment("2,10", left = 400, top = 131),
            )

        assertEquals(listOf("LATTE PS 1L 1,29", "PANE COMUNE 2,10"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `keeps rows in reading order whatever order the fragments come in`() {
        val fragments =
            listOf(
                fragment("TOTALE", left = 10, top = 300),
                fragment("SUPERMERCATO", left = 50, top = 10),
                fragment("12,50", left = 400, top = 302),
            )

        assertEquals(listOf("SUPERMERCATO", "TOTALE 12,50"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `tolerates a slightly tilted photo`() {
        val fragments =
            listOf(
                fragment("ACQUA", left = 10, top = 100),
                fragment("0,45", left = 400, top = 108),
                fragment("BANANE", left = 10, top = 130),
                fragment("1,80", left = 400, top = 138),
            )

        assertEquals(listOf("ACQUA 0,45", "BANANE 1,80"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `keeps small punctuation on its row`() {
        val fragments =
            listOf(
                fragment("PANE", left = 10, top = 100),
                fragment("*", left = 120, top = 112, width = 5, height = 6),
                fragment("1,00", left = 400, top = 100),
                fragment("LATTE", left = 10, top = 130),
            )

        assertEquals(listOf("PANE * 1,00", "LATTE"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `keeps double height text on the row of its normal height price`() {
        // "TOTALE" is printed twice as tall; both sit on the same baseline.
        val fragments =
            listOf(
                fragment("TOTALE", left = 10, top = 200, height = 40),
                fragment("12,50", left = 400, top = 220),
                fragment("CONTANTE", left = 10, top = 250),
            )

        assertEquals(listOf("TOTALE 12,50", "CONTANTE"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `orders fragments on the same height from left to right`() {
        val fragments = listOf(fragment("B", left = 300, top = 10), fragment("A", left = 10, top = 10))

        assertEquals(listOf("A B"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `handles a zero height fragment`() {
        val fragments = listOf(fragment("X", left = 10, top = 10, height = 0))

        assertEquals(listOf("X"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `ignores blank fragments and trims spaces`() {
        val fragments = listOf(fragment("  UOVA ", left = 10, top = 10), fragment(" ", left = 200, top = 10))

        assertEquals(listOf("UOVA"), ReceiptLineAssembler.assemble(fragments))
    }

    @Test
    fun `returns no lines when nothing was found`() {
        assertEquals(emptyList(), ReceiptLineAssembler.assemble(emptyList()))
    }

    @Test
    fun `rejects an impossible bounding box`() {
        assertFailsWith<IllegalArgumentException> { TextFragment("X", left = 10, top = 0, right = 5, bottom = 10) }
    }
}
