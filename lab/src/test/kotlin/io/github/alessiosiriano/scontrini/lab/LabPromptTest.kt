package io.github.alessiosiriano.scontrini.lab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LabPromptTest {
    private val categories = listOf("Latticini e uova", "Casa e pulizia", "Altro")

    @Test
    fun `reads name and category from the first line with a bar`() {
        val answer = "Ecco:\nMozzarella Santa Lucia 125 g | latticini e uova.\nAltro testo"
        val expected = Suggestion("Mozzarella Santa Lucia 125 g", "Latticini e uova")
        assertEquals(expected, LabPrompt.parse(answer, categories))
    }

    @Test
    fun `an invented category is dropped, the name is kept`() {
        assertEquals(Suggestion("Pane", null), LabPrompt.parse("Pane | Panetteria", categories))
    }

    @Test
    fun `an answer without the format is not usable`() {
        assertNull(LabPrompt.parse("Non so cosa sia", categories))
        assertNull(LabPrompt.parse(" | ", categories))
    }

    @Test
    fun `the prompt lists the categories and ends with the line`() {
        val prompt = LabPrompt.build(" LAT.PS GRAN ", "Lidl", categories)
        assertTrue("Latticini e uova; Casa e pulizia; Altro" in prompt)
        assertTrue(prompt.endsWith("Riga: LAT.PS GRAN"))
    }

    @Test
    fun `doubtful lines have no category or look abbreviated`() {
        assertTrue(LabPrompt.isDoubtful("PENNE RIGATE", hasCategory = false))
        assertTrue(LabPrompt.isDoubtful("ALTU.LAVAZZA250GN2", hasCategory = true))
        assertTrue(LabPrompt.isDoubtful("PRSC CRUDO", hasCategory = true))
        assertFalse(LabPrompt.isDoubtful("PENNE RIGATE", hasCategory = true))
    }
}
