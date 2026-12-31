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

    /** The till's ink was running out: the left column cannot be read, the prices can (Alessio, 2026-12-31). */
    private fun faded(
        header: String,
        total: String,
        vararg rows: String,
    ) = ReceiptParser.parse("ORTOFRUTTA ESEMPIO\nVIA DEGLI ESEMPI 1\n$header\n${rows.joinToString("\n")}\n$total")

    private val fadedRows = arrayOf("1,00 1, 20", "l:J 2,50 1,13", ". 0,75 1,50")

    @Test
    fun `rows whose weight cannot be read keep their price and the total is not a product`() {
        listOf("3 At. Tot 3. 83", "J A. T.r 3. 83", "3. 83", "TOTA E 3,83").forEach { total ->
            listOf("kg €/kg", "k €/kg", "xq").forEach { header ->
                val receipt = faded(header, total, *fadedRows)

                val label = "$header, $total"
                assertEquals(listOf(euro("1,20"), euro("1,13"), euro("1,50")), receipt.items.map { it.price }, label)
                assertEquals(euro("3,83"), receipt.total, label)
                assertEquals(SumCheck.Matches, receipt.sumCheck, label)
            }
        }
    }

    @Test
    fun `a row whose weight cannot be read says so in its name and goes to fruit and vegetables`() {
        val receipt = faded("kg €/kg", "Tot 3,83", *fadedRows)

        assertEquals("? kg × 2,50 €/kg", receipt.items[1].description)
        assertEquals(null, receipt.items[1].quantity)
        receipt.items.forEach {
            assertEquals(
                CategoryChoice.Suggested(DefaultCategory.FRUIT_VEGETABLES),
                Categorizer(emptyList()).classify(it.description, null).category,
            )
        }
    }

    @Test
    fun `rows with only the amount are read below the column titles`() {
        val receipt = faded("kg €/kg", "3,83", "1,20", "1, 13", "1,50")

        assertEquals(List(3) { "? kg × ? €/kg" }, receipt.items.map { it.description })
        assertEquals(euro("3,83"), receipt.total)
    }

    @Test
    fun `one spoiled row among good ones is not lost`() {
        listOf("0,4J0 2,50 1, 13", "0,480 2,50 1,13", "? 2,50 1,13").forEach { spoiled ->
            val receipt = ReceiptParser.parse(greengrocer.replace("0,450 2,50 1, 13", spoiled))

            assertEquals(ParsedItem("? kg × 2,50 €/kg", euro("1,13")), receipt.items[1], spoiled)
            assertEquals(SumCheck.Matches, receipt.sumCheck, spoiled)
        }
    }

    @Test
    fun `a row whose amount cannot be read is kept without a price`() {
        val receipt = ReceiptParser.parse(greengrocer.replace("0,450 2,50 1, 13", "0,450 2,50 1,J."))

        assertEquals(ParsedItem("0,450 kg × 2,50 €/kg", null, Quantity.Weight(450, euro("2,50"))), receipt.items[1])
        assertEquals(1, receipt.unreadableAmounts)
    }

    @Test
    fun `a last amount larger than every row is the total even when a row was misread`() {
        val receipt = faded("kg €/kg", "J A. T.r 3. 83", "1,00 1, 20", "l:J 2,50 1,18", ". 0,75 1,50")

        assertEquals(3, receipt.items.size)
        assertEquals(euro("3,83"), receipt.total)
        assertEquals(SumCheck.Differs(euro("3,83") - euro("3,88"), 0), receipt.sumCheck)
    }

    @Test
    fun `what is paid below an unreadable total is not a product`() {
        val receipt = faded("kg €/kg", "J A. T.r 3. 83\nCONTANTI 10,00\nRESTO 6,17", *fadedRows)

        assertEquals(3, receipt.items.size)
        assertEquals(euro("3,83"), receipt.total)
    }

    @Test
    fun `an ordinary receipt with numbers in its lines is not a scale receipt`() {
        val text = "NEGOZIO\nPANE 1,00 1,20\nLATTE 2,50 1,13\nMELE 0,75 1,50\nPERE 1,00 2,00"

        val names = ReceiptParser.parse(text).items.map { it.description }

        assertEquals(listOf("PANE 1,00", "LATTE 2,50", "MELE 0,75", "PERE 1,00"), names)
    }

    @Test
    fun `the VAT table below an ordinary receipt without column titles is not a scale receipt`() {
        val items = "CONAD\nVIA DEGLI ESEMPI 1\nPANE 1,20\nLATTE 1,30\nMELE 2,00\nACQUA 0,50"
        val tables = listOf("4,00% 1,92 0,08\n10,00% 2,73 0,27\n22,00% 0,41 0,09", "1,92 0,08\n2,73 0,27\n0,41 0,09")
        tables.forEach { table ->
            val receipt = ReceiptParser.parse("$items\nTOTALE COMPLESSIVO 5,00\nPAGAMENTO CONTANTE 5,00\n$table")

            assertEquals(4, receipt.items.size, table)
            assertEquals(SumCheck.Matches, receipt.sumCheck, table)
            val names = ReceiptParser.parse("$items\n$table").items.map { it.description }
            assertEquals(listOf("PANE", "LATTE", "MELE", "ACQUA"), names.take(4), table)
        }
        val mixed = ReceiptParser.parse("VINO ROSSO 3,00\n3,00 3,00\n1,00 1,00\n2,00 2,00\nPANE 1,00\nTOTALE 7,00")
        assertEquals("VINO ROSSO", mixed.items.first().description)
    }

    @Test
    fun `a date that looks like an amount is not a row`() {
        val receipt = faded("kg €/kg", "3,83\n02.11.26 13.18", "1,13", "1,20", "1,50")

        assertEquals(3, receipt.items.size)
        assertEquals(euro("3,83"), receipt.total)
    }
}
