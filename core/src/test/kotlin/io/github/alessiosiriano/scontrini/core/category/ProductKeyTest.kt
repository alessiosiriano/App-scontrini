package io.github.alessiosiriano.scontrini.core.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ProductKeyTest {
    @Test
    fun `punctuation, case and accents do not matter`() {
        assertEquals(ProductKey.of("MOZZ FDL"), ProductKey.of("mozz.fdl"))
        assertEquals("CAFFE", ProductKey.of("Caffè").value)
    }

    @Test
    fun `digits read as letters inside words`() {
        assertEquals("OLIO SEMI", ProductKey.of("0LIO SEMI").value)
    }

    @Test
    fun `close keys tolerate one character for longer texts only`() {
        assertTrue(ProductKey.of("POMODORINI").isCloseTo(ProductKey.of("POMODORlNI")))
        assertFalse(ProductKey.of("MELE").isCloseTo(ProductKey.of("MELA")))
        assertFalse(ProductKey.of("POMODORINI").isCloseTo(ProductKey.of("POMODORI")))
    }
}
