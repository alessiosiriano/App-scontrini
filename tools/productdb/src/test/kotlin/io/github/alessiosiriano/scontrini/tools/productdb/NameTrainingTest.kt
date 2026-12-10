package io.github.alessiosiriano.scontrini.tools.productdb

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class NameTrainingTest {
    @Test
    fun `words and pairs seen at least three times are kept`() {
        val (words, pairs) = wordLists(List(3) { "Prosciutto crudo" } + "Prosciutto cotto")

        assertEquals(mapOf("prosciutto" to 4, "crudo" to 3), words)
        assertEquals(mapOf("prosciutto crudo" to 3), pairs)
    }

    @Test
    fun `a name cut by the receipt still counts as right, a different word does not`() {
        assertTrue(sameWords("Lenticchie giganti verdi", "Lenticchie giganti"))
        assertTrue(sameWords("Caffè macinato", "caffe"))
        assertFalse(sameWords("Lenticchie giganti", "Lenti giganti"))
        assertFalse(sameWords("Pane", "Pane bianco"))
    }

    @Test
    fun `names in other languages are not taught`() {
        assertTrue(looksItalian("Prosciutto crudo di Parma"))
        assertTrue(looksItalian("Caffè macinato per moka"))
        assertFalse(looksItalian("Pois chiches à l'huile"))
        assertFalse(looksItalian("Pâte à tartiner aux noisettes"))
        assertFalse(looksItalian("Skyr mit Heidelbeere"))
        assertFalse(looksItalian("Mixed fruit and nuts"))
    }
}
