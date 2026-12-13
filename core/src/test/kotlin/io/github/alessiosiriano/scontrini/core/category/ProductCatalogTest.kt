package io.github.alessiosiriano.scontrini.core.category

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProductCatalogTest {
    private fun entry(
        name: String,
        brand: String = "",
        count: Int = 3,
        category: DefaultCategory = DefaultCategory.COLD_CUTS,
    ) = ProductCatalog.Entry(count, category, brand, name)

    private val catalog =
        ProductCatalog.of(
            listOf(
                entry("Prosciutto cotto alla griglia", "Lenti"),
                entry("Prosciutto crudo disossato", "Beretta"),
                entry("Lenticchie giganti", "Verde Bontà", category = DefaultCategory.PANTRY),
                entry("Polpa di pomodoro a cubetti", "Valfrutta", category = DefaultCategory.PANTRY),
                entry("Filetti di platessa", "Frosta", category = DefaultCategory.FROZEN),
                entry("Guanti riutilizzabili", category = DefaultCategory.HOUSEHOLD),
            ),
        )

    @Test
    fun `the words of the line are read together, in the context of the product`() {
        val match = checkNotNull(catalog.match("R LENTI P.COTTO GRIGL.R"))

        assertEquals("Lenti prosciutto cotto alla griglia", match.name)
        assertEquals(DefaultCategory.COLD_CUTS, match.category)
        assertTrue(match.sure)
    }

    @Test
    fun `words the receipt had no room for are skipped, small joining words for free`() {
        assertEquals("Valfrutta polpa di pomodoro a cubetti", catalog.match("R VALFRUTTA POLPA G.CUB")?.name)
        assertEquals("Frosta filetti di platessa", catalog.match("R FROSTA FIL.DI PLATESS")?.name)
    }

    @Test
    fun `a line without vowels or with a misread letter still finds its product`() {
        assertEquals("Prosciutto crudo disossato", catalog.match("PRSCTT CRD DISOSSA")?.name)
        assertEquals("Guanti riutilizzabili", catalog.match("GUANTI RUIUTIL")?.name)
    }

    @Test
    fun `a line that fits no product, or a scale row, has no match`() {
        assertNull(catalog.match("CORNICE FOTO 15*20CM"))
        assertNull(catalog.match("1,130 kg × 1,00 €/kg"))
        assertNull(catalog.match("R"))
    }

    @Test
    fun `an unknown brand opening the line is kept, a known word fitting nothing is not`() {
        assertEquals("Consilia prosciutto crudo disossato", catalog.match("R CONSILIA PROSC.CRUDO DISOSSA")?.name)
        assertNull(catalog.match("LENTICCHIE PANE GIGANTI"))
    }

    @Test
    fun `a glued mark is read apart, title case becomes sentence case`() {
        val match = checkNotNull(catalog.match("RFROSTA FIL.DI PLATESS"))

        assertEquals("Frosta filetti di platessa", match.name)
    }

    @Test
    fun `a brand of two words printed whole is read across both tokens`() {
        val brands =
            ProductCatalog.of(
                listOf(
                    entry("Pan di stelle", "Mulino Bianco"),
                    entry("Pane bianco morbido", "Mulino Bianco"),
                    entry("Spaghetti n.5", "Barilla"),
                    entry("Vitamina C arancia", "Supradyn"),
                ),
            )

        assertEquals("Mulino Bianco pan di stelle", brands.match("MULINO BIANCO PAN DI STELLE")?.name)
        assertEquals("Mulino Bianco pane bianco", brands.match("MULINO BIANCO PANE")?.name)
        assertEquals("Barilla spaghetti", brands.match("BARILLA SPAGHETTI N.5")?.name)
        assertEquals("Supradyn vitamina C", brands.match("SUPRADYN VITAMINA C")?.name)
    }

    @Test
    fun `two products that fit as well make the match unsure`() {
        val twins = ProductCatalog.of(listOf(entry("Pasta di semola"), entry("Pasta di sesamo")))

        assertFalse(checkNotNull(twins.match("PASTA DI SE")).sure)
    }

    @Test
    fun `a written catalog reads back the same`() {
        val bytes = ByteArrayOutputStream().also(catalog::write).toByteArray()
        val read = ProductCatalog.read(ByteArrayInputStream(bytes))

        assertEquals(catalog.size, read.size)
        assertEquals(catalog.match("R LENTI P.COTTO GRIGL.R")?.name, read.match("R LENTI P.COTTO GRIGL.R")?.name)
    }
}
