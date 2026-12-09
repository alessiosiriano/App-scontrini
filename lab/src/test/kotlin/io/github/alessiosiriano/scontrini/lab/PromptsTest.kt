package io.github.alessiosiriano.scontrini.lab

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PromptsTest {
    private val categories = listOf("Latticini e uova", "Casa e pulizia", "Altro")

    @Test
    fun `the category question lists the user's categories by number, with zero for don't know`() {
        val question =
            Prompts.category("MOZZ.FDL", "Lidl", categories, listOf(Example("MOZZ BUF", "Latticini e uova")))
        assertTrue("1. Latticini e uova\n2. Casa e pulizia\n3. Altro\n0. Non lo so" in question.text)
        assertTrue("\"MOZZ BUF\" → Latticini e uova" in question.text)
        assertTrue("Negozio: Lidl" in question.text)
        assertEquals("[0-9]{1,2}", question.answerPattern)
    }

    @Test
    fun `a number in range is the choice, zero and other numbers are no choice`() {
        assertEquals(2, Prompts.number("2", 3))
        assertEquals(1, Prompts.number(" 1.\n", 3))
        assertNull(Prompts.number("0", 3))
        assertNull(Prompts.number("7", 3))
        assertNull(Prompts.number("non so", 3))
    }

    @Test
    fun `the written name is the first line without quotes`() {
        assertEquals("Mozzarella fior di latte", Prompts.name("\"Mozzarella fior di latte\"\naltro"))
        assertEquals("Mozzarella", Prompts.name("Nome: Mozzarella"))
        assertNull(Prompts.name("   "))
        assertNull(Prompts.name("x".repeat(61)))
    }

    @Test
    fun `examples are left out when there are none`() {
        val question = Prompts.writeName("PANE", null, emptyList())
        assertTrue("Come l'utente" !in question.text)
        assertTrue("Negozio" !in question.text)
    }
}
