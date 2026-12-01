package io.github.alessiosiriano.scontrini.ui.common

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class UserInputTest {
    @Test
    fun `amounts as people type them`() {
        assertEquals(EuroAmount(100), UserInput.amount("1"))
        assertEquals(EuroAmount(150), UserInput.amount("1,5"))
        assertEquals(EuroAmount(150), UserInput.amount("1.50"))
        assertEquals(EuroAmount(299), UserInput.amount(" 2,99 € "))
        assertEquals(EuroAmount(-50), UserInput.amount("-0,50"))
        assertNull(UserInput.amount("abc"))
        assertNull(UserInput.amount("1,555"))
        assertNull(UserInput.amount(""))
    }

    @Test
    fun `a discount is always negative`() {
        assertEquals(EuroAmount(-50), UserInput.discount("0,50"))
        assertEquals(EuroAmount(-50), UserInput.discount("-0,50"))
    }

    @Test
    fun `dates are day, month, year`() {
        assertEquals(LocalDate.of(2026, 1, 2), UserInput.date("2/1/2026"))
        assertEquals(LocalDate.of(2026, 11, 20), UserInput.date("20/11/2026"))
        assertNull(UserInput.date("31/02/2026"))
        assertNull(UserInput.date("2026-11-20"))
        assertEquals("20/11/2026", UserInput.formatDate(LocalDate.of(2026, 11, 20)))
    }

    @Test
    fun `pieces are whole and at least one`() {
        assertEquals(3, UserInput.pieces("3"))
        assertNull(UserInput.pieces("0"))
        assertNull(UserInput.pieces("1,5"))
    }
}
