package io.github.alessiosiriano.scontrini.core.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SimilarTextTest {
    private fun distance(
        a: String,
        b: String,
    ) = SimilarText.distance(ProductKey.of(a), ProductKey.of(b))

    @Test
    fun `letters the reader confuses are a cheap mistake`() {
        assertEquals(1, distance("MOZZARFLLA S.LUCIA", "MOZZARELLA S.LUCIA"))
        assertEquals(1, distance("OFF.IGIENIDA SCOTTFX", "OFF.IGIENIDA SCOTTEX"))
    }

    @Test
    fun `a space added or lost is a cheap mistake`() {
        assertEquals(1, distance("SOTTI LETTE LE CREMOSE", "SOTTILETTE LE CREMOSE"))
    }

    @Test
    fun `one other difference is allowed, two are not`() {
        assertEquals(4, distance("MOZZARELLA S.LUCIA", "MOZZARELLA S.LUCIO"))
        assertNull(distance("POMODORINI DATTERINI", "POMODORINI DATTERIXX"))
    }

    @Test
    fun `different products stay apart`() {
        assertNull(distance("YOGURT BIANCO", "YOGURT FRAGOLA"))
        assertNull(distance("PROSC.COTTO", "PROSC.CRUDO"))
        assertNull(distance("SUCCO PERA", "SUCCO MELA"))
    }

    @Test
    fun `variants of a product stay apart on long lines too`() {
        assertNull(distance("PROSCIUTTO COTTO ALTA QUALITA", "PROSCIUTTO CRUDO ALTA QUALITA"))
        assertNull(distance("ACQUA SAN BENEDETTO NAT", "ACQUA SAN BENEDETTO FRIZ"))
        assertNull(distance("YOGURT MULLER CREMOSO PESCA", "YOGURT MULLER CREMOSO PERA"))
        assertNull(distance("PASTA BARILLA PENNE", "PASTA BARILLA PENNETTE"))
    }

    @Test
    fun `short lines are left to the exact match`() {
        assertNull(distance("MELE", "MELA"))
    }
}
