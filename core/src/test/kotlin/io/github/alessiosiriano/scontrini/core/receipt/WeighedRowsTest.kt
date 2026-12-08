package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.category.Categorizer
import io.github.alessiosiriano.scontrini.core.category.CategoryChoice
import io.github.alessiosiriano.scontrini.core.category.DefaultCategory
import io.github.alessiosiriano.scontrini.core.category.ProductKey
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class WeighedRowsTest {
    private fun euro(text: String) = checkNotNull(EuroAmount.parse(text))

    private val greengrocer =
        """
        ORTOFRUTTA ESEMPIO
        VIA DEGLI ESEMPI 1
        01. 12.2026 10:15 I( 1)
        kg €/kg
        1, 200 1,00 1, 20
        0,450 2,50 1, 13
        2x 0,75 1,50
        3 At. Tot 3. 83
        """.trimIndent()

    @Test
    fun `scale rows with no names become products named by weight and price per kilo`() {
        val receipt = ReceiptParser.parse(greengrocer)

        assertEquals(
            listOf(
                ParsedItem("1,200 kg × 1,00 €/kg", euro("1,20"), Quantity.Weight(1200, euro("1,00"))),
                ParsedItem("0,450 kg × 2,50 €/kg", euro("1,13"), Quantity.Weight(450, euro("2,50"))),
                ParsedItem("2 × 0,75 €", euro("1,50"), Quantity.Pieces(2, euro("0,75"))),
            ),
            receipt.items,
        )
        assertEquals(euro("3,83"), receipt.total)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
        assertEquals(LocalDate.of(2026, 12, 1), receipt.date)
    }

    @Test
    fun `scale rows go to fruit and vegetables and teach nothing`() {
        val name = "1,200 kg × 1,00 €/kg"

        assertEquals("", ProductKey.of(name).value)
        assertEquals(
            CategoryChoice.Suggested(DefaultCategory.FRUIT_VEGETABLES),
            Categorizer(emptyList()).classify(name, null).category,
        )
    }

    @Test
    fun `numbers that are not weight times price are read as an ordinary receipt`() {
        val receipt = ReceiptParser.parse("LIDL\nDESCRIZIONE\n1,200 1,00 5,00\n0,450 2,50 9,99\nTOTALE 14,99")

        assertEquals(2, receipt.items.size)
        assertEquals("Lidl", receipt.store)
    }

    @Test
    fun `a named line among the scale rows is a product, and TOTALE is a total`() {
        val receipt = ReceiptParser.parse("1,200 1,00 1,20\n0,450 2,50 1,13\nSHOPPER 0,10\nTOTALE 2,43")

        assertEquals(listOf(euro("1,20"), euro("1,13"), euro("0,10")), receipt.items.map { it.price })
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }
}
