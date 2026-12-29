package io.github.alessiosiriano.scontrini.core.category

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CategoryDictionaryTest {
    private fun categoryOf(description: String) = CategoryDictionary.categoryOf(ProductKey.of(description))

    @Test
    fun `every entry is valid and belongs to one category only`() {
        val texts = CategoryDictionary.allEntries.map { it.first.trimStart('*', '~').removeSuffix("=") }
        val duplicated = texts.groupBy { it }.filterValues { it.size > 1 }.keys
        assertEquals(emptySet(), duplicated, "Entries in more than one place")
        CategoryDictionary.allEntries.forEach { (entry, _) ->
            assertTrue(Regex("""^[*~]?[A-Z]{2,}(=)?( [A-Z]+=?)*$""").matches(entry), "Invalid entry '$entry'")
        }
    }

    @Test
    fun `every category has entries`() {
        assertEquals(DefaultCategory.entries.toSet(), CategoryDictionary.allEntries.map { it.second }.toSet())
    }

    @Test
    fun `first known word decides`() {
        assertEquals(DefaultCategory.PANTRY, categoryOf("PASSATA DI POMODORO"))
        assertEquals(DefaultCategory.FRUIT_VEGETABLES, categoryOf("POMODORINI FF G400"))
        assertEquals(DefaultCategory.PANTRY, categoryOf("OLIO SEMI VINACCIOLO"))
    }

    /** Reported by Alessio on v0.13.2 (2026-12-29): a wine in a plastic bottle was pet food. */
    @Test
    fun `PET is a bottle unless it says pet food`() {
        assertEquals(DefaultCategory.ALCOHOL, categoryOf("SANGIOVESE 11 PET 3"))
        assertEquals(DefaultCategory.PETS, categoryOf("PET FOOD MANZO"))
    }

    @Test
    fun `longest entry wins on the same word`() {
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("PANETTONE CLASSICO"))
        assertEquals(DefaultCategory.BREAD_PASTA_RICE, categoryOf("PANE DI TIPO 0 LIEV."))
        assertEquals(DefaultCategory.WATER_SOFT_DRINKS, categoryOf("ARANCIATA 1,5L"))
        assertEquals(DefaultCategory.FRUIT_VEGETABLES, categoryOf("ARANCE TAROCCO"))
        assertEquals(DefaultCategory.PANTRY, categoryOf("PANE GRATTUGIATO"))
    }

    @Test
    fun `whole word entries do not match longer words`() {
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("TE VERDE"))
        assertEquals(null, categoryOf("TERMOS"))
    }

    @Test
    fun `anywhere entries win over the first word`() {
        assertEquals(DefaultCategory.FROZEN, categoryOf("PISELLI FINI SURG."))
        assertEquals(DefaultCategory.PETS, categoryOf("BOCCONCINI MANZO GATTO"))
        assertEquals(DefaultCategory.PERSONAL_CARE, categoryOf("DETERGENTE INTIMO"))
        assertEquals(DefaultCategory.HOUSEHOLD, categoryOf("DETERGENTE PAVIMENTI"))
    }

    @Test
    fun `products that look like another category`() {
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("LINGUE DI GATTO"))
        assertEquals(DefaultCategory.FISH, categoryOf("FILETTO DI MERLUZZO"))
        assertEquals(DefaultCategory.MEAT, categoryOf("FILETTO DI MAIALE"))
        assertEquals(DefaultCategory.MEAT, categoryOf("BOCCONCINI DI POLLO"))
        assertEquals(DefaultCategory.DAIRY_EGGS, categoryOf("BOCCONCINI BUFALA"))
        assertEquals(DefaultCategory.PANTRY, categoryOf("POMODORI PELATI"))
        assertEquals(DefaultCategory.BREAD_PASTA_RICE, categoryOf("PANINI AL LATTE"))
        assertEquals(DefaultCategory.BREAD_PASTA_RICE, categoryOf("CANNELLONI"))
        assertEquals(DefaultCategory.FRUIT_VEGETABLES, categoryOf("PANNOCCHIE"))
        assertEquals(DefaultCategory.PERSONAL_CARE, categoryOf("ACQUA MICELLARE"))
        assertEquals(DefaultCategory.PERSONAL_CARE, categoryOf("PASTA DEL CAPITANO"))
    }

    @Test
    fun `a brand decides only when no product word is known`() {
        assertEquals(DefaultCategory.PANTRY, categoryOf("BARILLA PESTO GENOVESE"))
        assertEquals(DefaultCategory.BREAD_PASTA_RICE, categoryOf("BARILLA N.5"))
        assertEquals(DefaultCategory.BREAKFAST_SWEETS, categoryOf("ALTU.LAVAZZA250GN2"))
    }

    @Test
    fun `brands that sell one kind of product win over flavour words`() {
        assertEquals(DefaultCategory.HOUSEHOLD, categoryOf("SVELTO LIMONE"))
        assertEquals(DefaultCategory.FROZEN, categoryOf("FINDUS PISELLI"))
        assertEquals(DefaultCategory.PERSONAL_CARE, categoryOf("NIVEA LATTE CORPO"))
        assertEquals(DefaultCategory.DAIRY_EGGS, categoryOf("EMMENTHAL"))
    }

    @Test
    fun `a cold cuts maker whose name starts like lentils`() {
        assertEquals(DefaultCategory.COLD_CUTS, categoryOf("R LENTI GRAN FESA TACCH"))
        assertEquals(DefaultCategory.PANTRY, categoryOf("LENTICCHIE LENTI"))
    }

    @Test
    fun `unknown words give no category`() {
        assertEquals(null, categoryOf("GUSTOSO XYZ"))
        assertEquals(null, categoryOf(""))
    }
}
