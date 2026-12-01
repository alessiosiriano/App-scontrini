package io.github.alessiosiriano.scontrini.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class EuroAmountTest {
    @Test
    fun `parses amounts with comma as decimal separator`() {
        assertEquals(EuroAmount(199), EuroAmount.parse("1,99"))
        assertEquals(EuroAmount(123_450), EuroAmount.parse("1234,50"))
        assertEquals(EuroAmount(5), EuroAmount.parse("0,05"))
    }

    @Test
    fun `parses amounts with dot as decimal separator`() {
        assertEquals(EuroAmount(1_230), EuroAmount.parse("12.30"))
    }

    @Test
    fun `parses negative amounts such as discounts`() {
        assertEquals(EuroAmount(-50), EuroAmount.parse("-0,50"))
    }

    @Test
    fun `ignores whitespace introduced by OCR`() {
        assertEquals(EuroAmount(199), EuroAmount.parse("  1 ,99 "))
    }

    @Test
    fun `rejects text that is not an amount`() {
        listOf("", "abc", "1,9", "1,999", "1.234,50", ",99", "1,", "--1,00").forEach { text ->
            assertNull(EuroAmount.parse(text), "'$text' should not be parsed")
        }
    }

    @Test
    fun `formats amounts like an Italian receipt`() {
        assertEquals("1,99", EuroAmount(199).toString())
        assertEquals("0,05", EuroAmount(5).toString())
        assertEquals("-0,80", EuroAmount(-80).toString())
        assertEquals("1234,50", EuroAmount(123_450).toString())
    }

    @Test
    fun `adds and subtracts exactly`() {
        val total = EuroAmount(10) + EuroAmount(20)
        assertEquals(EuroAmount(30), total)
        assertEquals(EuroAmount(-10), EuroAmount(10) - EuroAmount(20))
        assertEquals(EuroAmount.ZERO, EuroAmount(199) - EuroAmount(199))
    }
}
