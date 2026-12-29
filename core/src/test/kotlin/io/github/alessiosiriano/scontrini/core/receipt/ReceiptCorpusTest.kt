package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * Pins the parser on the invented receipts in `src/test/resources/corpus`. They copy the layout and the OCR errors
 * of real receipts (one per store format collected so far) with made-up products, prices, addresses and numbers.
 * The real receipts, with their own tests, are kept in a private repository: see `core/src/test/resources/corpus/
 * README.md`.
 */
class ReceiptCorpusTest {
    private fun read(name: String): String =
        checkNotNull(javaClass.getResource("/corpus/$name.txt")) { "Missing corpus file $name" }.readText()

    private fun parseCorpus(name: String): ParsedReceipt = ReceiptParser.parse(read(name))

    /** A long receipt photographed in pieces, joined as the app joins them. */
    private fun parsePieces(name: String): ParsedReceipt {
        val pieces = listOf(1, 2).map { piece -> read("$name-$piece").lines() }
        return ReceiptParser.parse(PieceMerger.merge(pieces).joinToString("\n"))
    }

    private fun euro(text: String) = checkNotNull(EuroAmount.parse(text))

    @Test
    fun `Lidl documento commerciale`() {
        val receipt = parseCorpus("esempio-lidl")

        assertEquals("Lidl", receipt.store)
        assertEquals(LocalDate.of(2026, 10, 5), receipt.date)
        assertEquals(LocalTime.of(18, 42), receipt.time)
        assertEquals(euro("17,05"), receipt.total)
        assertEquals(
            listOf(
                ParsedItem("BISCOTTI FROLLINI", euro("3,58"), Quantity.Pieces(2, euro("1,79"))),
                // OCR read the price as "e,49": the euros are lost, so the price is unknown rather than guessed.
                ParsedItem("FILONE INTEGRALE", null),
                ParsedItem("SPUGNE CUCINA 3PZ-1234567", euro("1,99")),
                ParsedItem("R CACCIAVITE SET RIC-7654321", euro("9,99")),
            ),
            receipt.items,
        )
        assertEquals(SumCheck.Differs(euro("1,49"), unreadableAmounts = 1), receipt.sumCheck)
    }

    @Test
    fun `Coop item lines with discounts and VAT letters`() {
        val receipt = parseCorpus("esempio-coop")

        assertNull(receipt.store)
        assertNull(receipt.date)
        assertNull(receipt.total)
        assertEquals(13, receipt.items.size)
        // "2,05 8": the VAT letter B read as 8 must not change the price.
        assertEquals(ParsedItem("BANANE BIO EC", euro("2,05")), receipt.items[4])
        assertEquals(ParsedItem("SPAGHETTI N.5", euro("1,19"), discounts = listOf(euro("-0,36"))), receipt.items[7])
        assertEquals(
            ParsedItem("CAFFE MACINATO 250G", euro("4,99"), discounts = listOf(euro("-1,50"))),
            receipt.items[9],
        )
        assertEquals(2, receipt.items.count { it.description == "PASSATA POMODORO 700" })
        assertEquals(euro("19,55"), receipt.itemsSum)
        assertEquals(SumCheck.MissingTotal, receipt.sumCheck)
    }

    @Test
    fun `Italmark noisy receipt is flagged instead of trusted`() {
        val receipt = parseCorpus("esempio-italmark")

        // "1TALMARK": the digit 1 read for the letter I.
        assertEquals("Italmark", receipt.store)
        assertEquals(LocalDate.of(2014, 3, 12), receipt.date)
        assertEquals(LocalTime.of(17, 5), receipt.time)
        // The OCR lost the leading 1 of 18,34: the check must report a mismatch.
        assertEquals(euro("8,34"), receipt.total)
        // Many names have their price on another line, so only some items are complete. Pinned in full so that any
        // change of behaviour on a noisy receipt shows up in review.
        assertEquals(
            listOf(
                ParsedItem("OFF.CARTA CUCINA X2", euro("2,10")),
                ParsedItem("FORMAGG1O SPALM ES", null, discounts = listOf(euro("-0,39"))),
                ParsedItem("Off.0L10 EXTRAV. 1L", euro("4,50")),
                ParsedItem("ZUCCHER0 SEMOLATO 1KG", euro("0,89")),
                ParsedItem("BISCOTTI SECCHI 500G", euro("1,79")),
                ParsedItem("DFF.SAPONE LIQ.MANI", euro("1,20")),
                ParsedItem("SHAMP0 NUTRIENTE", euro("2,30")),
            ),
            receipt.items,
        )
        // "Bucno Sconto 3.00" is larger than the item above: a voucher on the whole receipt.
        assertEquals(listOf(euro("-3,00")), receipt.receiptDiscounts)
        assertEquals(SumCheck.Differs(euro("-1,44"), unreadableAmounts = 1), receipt.sumCheck)
    }

    @Test
    fun `Conad quantity before the name, decimal VAT rates and misread total`() {
        val receipt = parseCorpus("esempio-conad")

        assertEquals("Conad", receipt.store)
        assertEquals(LocalDate.of(2026, 10, 15), receipt.date)
        assertEquals(LocalTime.of(9, 30), receipt.time)
        // "TOTALE COHPLESSIO 12,20" is a misreading: subtotal and amount paid both say 12,29.
        assertEquals(euro("12,29"), receipt.total)
        assertEquals(
            listOf(
                ParsedItem(
                    "ACQUA NATURALE 1,5L",
                    euro("4,76"),
                    Quantity.Pieces(4, euro("0,89")),
                    discounts = listOf(euro("-1,20")),
                ),
                ParsedItem("RISO CARNAROLI 1KG", euro("3,20"), discounts = listOf(euro("-0,32"))),
                ParsedItem("PETTO DI POLLO FETT.", euro("5,10"), discounts = listOf(euro("-0,51"))),
                ParsedItem("YOGURT BIANCO X2", euro("1,40"), discounts = listOf(euro("-0,14"))),
            ),
            receipt.items,
        )
        assertEquals(euro("3,56"), receipt.items.first().paid)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `Conad photographed next to another receipt still finds the total`() {
        val receipt = parseCorpus("esempio-conad-misto")

        assertEquals("Conad", receipt.store)
        assertEquals(LocalDate.of(2026, 10, 15), receipt.date)
        assertEquals(euro("12,29"), receipt.total)
        assertEquals(4, receipt.items.size)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `Pewex long receipt with department lines and a voucher after the subtotal`() {
        val receipt = parsePieces("esempio-pewex-lungo")

        assertEquals(euro("22,44"), receipt.total)
        assertEquals(listOf(euro("-2,49")), receipt.receiptDiscounts)
        // The rows repeated in both photos are kept once, although the first photo moved a price to its own line.
        assertEquals(11, receipt.items.size)
        assertEquals(1, receipt.items.count { it.description.contains("ZUCCHINE") })
        // "MACELLERIA 7,50-", "GASTRONOMIA- 4,20 -", "PANE - 1,20-" repeat the amounts of the items below them.
        assertEquals(emptyList(), receipt.items.filter { it.description.startsWith("GASTRONOMIA") })
        assertEquals(emptyList(), receipt.items.single { it.description.startsWith("R MACINATO") }.discounts)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    /** Reported by Alessio on v0.13.2 (2026-12-29): a printer with a dead column, two photos with many common rows. */
    @Test
    fun `a dead print column spoils neither total, seam nor names`() {
        val receipt = parsePieces("esempio-discount-stampa-rotta")

        assertEquals(euro("22,13"), receipt.total)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
        assertEquals(12, receipt.items.size)
        // The amounts of the last product were read one row too low.
        assertEquals(euro("1,09"), receipt.items.last().price)
        assertEquals(listOf(euro("-0,11")), receipt.items.last().discounts)
        val names = receipt.items.map { it.description }
        assertEquals(
            listOf("BISCOTTI AL LATTE", "TONNO ALL OLIO", "YOGURT BIANCO", "BURRO FRESCO", "MOZZARELLA FRESCA"),
            names.filter { it.substringBefore(' ') in setOf("BISCOTTI", "TONNO", "YOGURT", "BURRO", "MOZZARELLA") },
        )
    }
}
