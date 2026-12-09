package io.github.alessiosiriano.scontrini.lab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReceiptTextTest {
    @Test
    fun `a receipt of one photo is its text`() {
        assertEquals("LIDL\nPANE 1,00", ReceiptText.joined("LIDL\nPANE 1,00", emptyList()))
    }

    @Test
    fun `pieces not read yet are left out, and nothing read is no text`() {
        assertNull(ReceiptText.joined(null, listOf(null)))
        assertEquals("LIDL\nPANE 1,00", ReceiptText.joined(null, listOf("LIDL\nPANE 1,00", null)))
    }

    @Test
    fun `pieces are joined without the rows repeated where they meet`() {
        val joined = ReceiptText.joined("LIDL\nPANE 1,00\nLATTE 1,20", listOf("LATTE 1,20\nUOVA 2,00\nTOTALE 4,20"))
        assertEquals(1, joined.orEmpty().lines().count { it == "LATTE 1,20" })
    }
}
