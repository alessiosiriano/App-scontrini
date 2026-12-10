package io.github.alessiosiriano.scontrini.core.category

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NameExpanderTest {
    private val expander =
        NameExpander.of(
            words =
                mapOf(
                    "lenticchie" to 40,
                    "lenti" to 5,
                    "giganti" to 10,
                    "prosciutto" to 100,
                    "crudo" to 50,
                    "crudités" to 60,
                    "pane" to 30,
                    "panettone" to 300,
                    "mozzarella" to 80,
                    "olio" to 90,
                    "latte" to 70,
                ),
            pairs = mapOf("prosciutto crudo" to 40, "lenticchie giganti" to 5),
        )

    @Test
    fun `shortened words become the most common word they start`() {
        assertEquals("Lenticchie giganti", expander.expand("LENT.GIGANTI"))
    }

    @Test
    fun `words without vowels are read as consonants, and pairs that go together win`() {
        assertEquals("Prosciutto crudo", expander.expand("PRSCTT CRD"))
    }

    @Test
    fun `consonants find words that start with a vowel after the first letter`() {
        assertEquals("Mozzarella", expander.expand("MZZRLL"))
        assertEquals("Latte", expander.expand("LTT"))
    }

    @Test
    fun `units around a quantity are no part of the name`() {
        assertEquals("Olio", expander.expand("OLIO 1 LT"))
    }

    @Test
    fun `a whole known word stands for itself`() {
        assertEquals("Pane", expander.expand("PANE"))
    }

    @Test
    fun `unknown whole words stay, weights and single letters are left out`() {
        assertEquals("Mozzarella granarolo", expander.expand("R MOZZ. GRANAROLO 125G"))
    }

    @Test
    fun `an unknown word inside the line stays, only the last one may be cut`() {
        assertEquals("Set mozzarella", expander.expand("SET MOZZ"))
        assertEquals("Pane mozzarella", expander.expand("PANE MOZZARE"))
    }

    @Test
    fun `offer marks are no part of the name`() {
        assertEquals("Olio", expander.expand("OFF.OLIO"))
    }

    @Test
    fun `a digit read for a letter is read back`() {
        assertEquals("Olio", expander.expand("0LIO"))
    }

    @Test
    fun `a shortened word that fits nothing gives no name`() {
        assertNull(expander.expand("XQZ. GIGANTI"))
        assertNull(expander.expand("125G"))
        assertNull(expander.expand("1,130 kg × 1,00 €/kg"))
    }

    @Test
    fun `written lists read back the same`() {
        val bytes = ByteArrayOutputStream().also(expander::write).toByteArray()
        val back = NameExpander.read(ByteArrayInputStream(bytes))

        assertEquals(expander.expand("PRSCTT CRD"), back.expand("PRSCTT CRD"))
    }
}
