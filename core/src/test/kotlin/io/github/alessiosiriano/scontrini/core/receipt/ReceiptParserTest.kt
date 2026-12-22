package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import java.time.LocalTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ReceiptParserTest {
    private fun euro(text: String) = checkNotNull(EuroAmount.parse(text))

    private fun items(vararg lines: String) = ReceiptParser.parse(lines.joinToString("\n")).items

    @Test
    fun `reads name and price with VAT letter or rate`() {
        assertEquals(
            listOf(
                ParsedItem("LATTE", euro("1,29")),
                ParsedItem("PANE", euro("0,99")),
                ParsedItem("BURRO", euro("2,49")),
            ),
            items("LATTE 1,29 B", "PANE 4% 0,99", "BURRO 2.49"),
        )
    }

    @Test
    fun `tolerates spaces and look-alike letters inside prices`() {
        assertEquals(
            listOf(ParsedItem("UOVA", euro("39,95")), ParsedItem("OLIO", euro("1,00"))),
            items("UOVA 39, 95", "OLIO 1.D0"),
        )
    }

    @Test
    fun `price with missing euros is unknown, not guessed`() {
        assertEquals(listOf(ParsedItem("SOTTILETTE LE CREMO", null)), items("SOTTILETTE LE CREMO ,85"))
    }

    @Test
    fun `joins a name with the VAT and price printed on the next line`() {
        assertEquals(listOf(ParsedItem("GUAINE TERMORES", euro("2,99"))), items("GUAINE TERMORES", "22% 2,99"))
    }

    @Test
    fun `attaches discounts to the item above`() {
        assertEquals(
            listOf(ParsedItem("CAFFE", euro("8,99"), discounts = listOf(euro("-3,00"), euro("-1,00")))),
            items("CAFFE 8,99", "SCONTO SOCI -3,00", "Buono Sconto 1,00"),
        )
        assertEquals(euro("4,99"), items("CAFFE 8,99", "SCONTO SOCI -3,00", "Buono Sconto 1,00").single().paid)
    }

    @Test
    fun `a discount before any item or larger than it applies to the whole receipt`() {
        val before = ReceiptParser.parse("SCONTO -1,00\nLATTE 1,50\nTOTALE 0,50")
        assertEquals(listOf(ParsedItem("LATTE", euro("1,50"))), before.items)
        assertEquals(listOf(euro("-1,00")), before.receiptDiscounts)
        assertEquals(SumCheck.Matches, before.sumCheck)

        val voucher = ReceiptParser.parse("SAPONE 2,47\nBuono Sconto 3.00\nPANE 1,00\nTOTALE 0,47")
        assertEquals(euro("2,47"), voucher.items.first().paid)
        assertEquals(listOf(euro("-3,00")), voucher.receiptDiscounts)
        assertEquals(SumCheck.Matches, voucher.sumCheck)
    }

    @Test
    fun `discounts beyond what is left to pay for an item apply to the whole receipt`() {
        val receipt = ReceiptParser.parse("LATTE 2,00\nSCONTO -1,50\nSCONTO -1,50\nTOTALE -1,00")

        assertEquals(euro("0,50"), receipt.items.single().paid)
        assertEquals(listOf(euro("-1,50")), receipt.receiptDiscounts)
    }

    @Test
    fun `an unreadable discount makes the sum untrusted`() {
        val receipt = ReceiptParser.parse("LATTE 1,29\nSCONTO -,30\nPANE 0,99\nTOTALE 1,98")

        assertEquals(1, receipt.items.first().unreadableDiscounts)
        assertEquals(SumCheck.Differs(euro("-0,30"), unreadableAmounts = 1), receipt.sumCheck)
    }

    @Test
    fun `product names similar to noise or discount words are kept as products`() {
        assertEquals(
            listOf(
                ParsedItem("PUNTE DI ASPARAGI", euro("3,49")),
                ParsedItem("PUNTA DI PETTO", euro("7,20")),
                ParsedItem("ARTICOLO REGALO", euro("5,00")),
                ParsedItem("CONTO TERZI", euro("5,00")),
            ),
            items("PUNTE DI ASPARAGI 3,49", "PUNTA DI PETTO 7,20", "ARTICOLO REGALO 5,00", "CONTO TERZI 5,00"),
        )
    }

    @Test
    fun `reads prices with a thousands separator`() {
        val receipt = ReceiptParser.parse("TV 1.299,00\nTOTALE 1.299,00")

        assertEquals(listOf(ParsedItem("TV", euro("1299,00"))), receipt.items)
        assertEquals(euro("1299,00"), receipt.total)
    }

    @Test
    fun `partial totals are not the total`() {
        val receipt =
            ReceiptParser.parse(
                "LATTE 5,00\nSCONTO -1,00\nTOTALE SCONTI -1,00\nTOTALE IVA 0,15\nTOTALE COMPLESSIVO 4,00",
            )

        assertEquals(euro("4,00"), receipt.total)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `payment lines end the items even when the total is unreadable`() {
        assertEquals(listOf(ParsedItem("LATTE", euro("1,29"))), items("LATTE 1,29", "CONTANTE 5,00", "RESTO 3,71"))
        // One letter away from RESTO, but a product.
        assertEquals(3, items("LATTE 1,29", "PESTO GENOVESE 2,49", "TESTO UNICO 9,90", "RESTO 0,10").size)
    }

    @Test
    fun `a quantity line that does not fit the next item is dropped`() {
        assertEquals(
            listOf(ParsedItem("LATTE", euro("3,50")), ParsedItem("PANE", euro("0,99"))),
            items("LATTE 3,50", "2 x 1,50", "PANE 0,99"),
        )
    }

    @Test
    fun `quantity line variants are not counted as products`() {
        assertEquals(
            listOf(
                ParsedItem("SGOMBRO", euro("2,82"), Quantity.Pieces(2, euro("1,41"))),
                ParsedItem("TONNO", euro("2,82"), Quantity.Pieces(2, euro("1,41"))),
                ParsedItem("MELE", euro("1,37"), Quantity.Weight(550, euro("2,49"))),
            ),
            items("SGOMBRO 2,82", "N.2 X 1,41", "TONNO 2,82", "2 x 1,41 B", "MELE 1,37", "KG 0,550 x 2,49"),
        )
    }

    @Test
    fun `phone numbers and expiry dates are not the purchase date`() {
        val receipt =
            ReceiptParser.parse(
                "CONAD\nTEL 06-12-2345\nDESCRIZIONE\nLATTE SCAD 12.10.25 1,00\nTOTALE 1,00\n02/11/2026 10:00",
            )

        assertEquals(LocalDate.of(2026, 11, 2), receipt.date)
    }

    @Test
    fun `quantity line after the item belongs to it when the total matches`() {
        assertEquals(
            listOf(ParsedItem("CAFFE", euro("5,98"), Quantity.Pieces(2, euro("2,99")))),
            items("CAFFE 22% 5,98", "Cad 2, 99 Pz. 2"),
        )
    }

    @Test
    fun `quantity line before the item belongs to the next item`() {
        assertEquals(
            listOf(
                ParsedItem("LATTE", euro("1,00")),
                ParsedItem("YOGURT", euro("3,00"), Quantity.Pieces(2, euro("1,50"))),
            ),
            items("LATTE 1,00", "2 x 1,50", "YOGURT 3,00"),
        )
    }

    @Test
    fun `reads weighed items`() {
        assertEquals(
            listOf(ParsedItem("MELE", euro("1,37"), Quantity.Weight(550, euro("2,49")))),
            items("MELE 1,37", "0,550 kg x 2,49 €/kg"),
        )
    }

    @Test
    fun `skips loyalty points lines`() {
        assertEquals(listOf(ParsedItem("SALE", euro("0,49"))), items("SALE 0,49", "Punti Su Art. 15"))
    }

    @Test
    fun `items stop at the total and the total is read`() {
        val receipt =
            ReceiptParser.parse(
                "DESCRIZIONE IVA PREZZO\nLATTE 1,29\nPANE 0,71\nTOTALE COMPLESSIVO 2,00\nCONTANTE 5,00",
            )

        assertEquals(2, receipt.items.size)
        assertEquals(euro("2,00"), receipt.total)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `items stop at the VAT legend`() {
        assertEquals(listOf(ParsedItem("LATTE", euro("1,29"))), items("LATTE 1,29 B", "B: IVA 4%", "C: IVA 10%"))
    }

    @Test
    fun `reports a mismatch between items and total`() {
        val receipt = ReceiptParser.parse("LATTE 1,29\nTOTALE 2,00")

        assertEquals(SumCheck.Differs(euro("0,71"), unreadableAmounts = 0), receipt.sumCheck)
    }

    @Test
    fun `reports when there are no items`() {
        assertEquals(SumCheck.NoItems, ReceiptParser.parse("TOTALE 2,00").sumCheck)
    }

    @Test
    fun `reads store from the header tolerating OCR mistakes`() {
        assertEquals("Esselunga", ReceiptParser.parse("ESSELUNCA S.p.A.\nDESCRIZIONE\nLATTE 1,00").store)
        assertNull(ReceiptParser.parse("NEGOZIO SCONOSCIUTO\nDESCRIZIONE\nLATTE 1,00").store)
    }

    @Test
    fun `reads date and time in the common formats`() {
        val dashed = ReceiptParser.parse("02-11-2026 13:18")
        assertEquals(LocalDate.of(2026, 11, 2), dashed.date)
        assertEquals(LocalTime.of(13, 18), dashed.time)

        val short = ReceiptParser.parse("30/05/14 13-27 B0165")
        assertEquals(LocalDate.of(2014, 5, 30), short.date)
        assertEquals(LocalTime.of(13, 27), short.time)
    }

    @Test
    fun `ignores impossible dates`() {
        val receipt = ReceiptParser.parse("31/02/2026\n15.03.2026")

        assertEquals(LocalDate.of(2026, 3, 15), receipt.date)
        assertNull(receipt.time)
    }

    @Test
    fun `VAT rates with decimals are not part of the name`() {
        assertEquals(
            listOf(ParsedItem("OLIO SEMI", euro("6,40"), discounts = listOf(euro("-0,64")))),
            items("OLIO SEMI 4,00% 6,40", "Sconto OVER 65", "4,00% -0,64"),
        )
    }

    @Test
    fun `quantity and price before the name belong to the name below`() {
        assertEquals(
            listOf(
                ParsedItem("VINO ROSSO", euro("9,54"), Quantity.Pieces(6, euro("1,59"))),
                ParsedItem("PANE", euro("1,00")),
            ),
            items("CARTA FEDELTA", "6 x 1,59 9,54", "VINO ROSSO 22,00%", "PANE 1,00"),
        )
    }

    @Test
    fun `list price and discount in brackets apply to the item above`() {
        val item = items("6 x 1,59 9,54", "VINO ROSSO 22,00%", "(13,74 - sc. 4,20)", "TOT. ALTRI SCONTI 4,20").single()

        assertEquals(euro("13,74"), item.price)
        assertEquals(listOf(euro("-4,20")), item.discounts)
        assertEquals(euro("9,54"), item.paid)
    }

    @Test
    fun `a misread total is outvoted by subtotal and amount paid`() {
        val receipt =
            ReceiptParser.parse(
                "LATTE 19,68\nSUBTOTALE 19,68\nTOTALE COMPLESSIVO 19,60\nImporto pagato 19,68",
            )

        assertEquals(euro("19,68"), receipt.total)
    }

    @Test
    fun `a total confirmed by one other line is kept`() {
        val receipt = ReceiptParser.parse("LATTE 5,00\nSUBTOTALE 5,00\nSCONTO -1,00\nTOTALE 4,00\nImporto pagato 4,00")

        assertEquals(euro("4,00"), receipt.total)
    }

    @Test
    fun `cash, vouchers and repeated subtotals never replace the printed total`() {
        val cases =
            mapOf(
                "PANE 20,00\nSUBTOTALE 20,00\nBUONO -5,00\nTOTALE 15,00\nPAGAMENTO CONTANTE 20,00\nRESTO 5,00" to
                    "15,00",
                "PANE 20,00\nTOTALE 20,00\nPAGAMENTO CONTANTE 10,00\nPAGAMENTO ELETTRONICO 10,00" to "20,00",
                "PANE 30,00\nTOTALE 30,00\nPAGAMENTO BUONI PASTO 8,00\nPAGAMENTO BUONI PASTO 8,00" to "30,00",
                "PANE 20,00\nSUBTOTALE 20,00\nSUBTOTALE 20,00\nSCONTO -2,00\nTOTALE 18,00" to "18,00",
            )
        cases.forEach { (text, total) -> assertEquals(euro(total), ReceiptParser.parse(text).total, text) }
    }

    @Test
    fun `a waiting quantity line without a name below keeps its price`() {
        assertEquals(
            listOf(
                ParsedItem("6 x 1,59", euro("9,54"), Quantity.Pieces(6, euro("1,59"))),
                ParsedItem("PANE", euro("1,00")),
            ),
            items("6 x 1,59 9,54", "PANE 1,00"),
        )
        assertEquals(
            listOf(
                ParsedItem("PANE", euro("1,00")),
                ParsedItem("6 x 1,59", euro("9,54"), Quantity.Pieces(6, euro("1,59"))),
            ),
            items("PANE 1,00", "6 x 1,59 9,54"),
        )
    }

    @Test
    fun `quantity and list price lines are not names`() {
        assertEquals(
            listOf(
                ParsedItem("6 x 1,59", euro("9,54"), Quantity.Pieces(6, euro("1,59"))),
                ParsedItem("MELE", euro("1,37"), Quantity.Weight(550, euro("2,49"))),
            ),
            items("6 x 1,59 9,54", "0,550 kg x 2,49 €/kg", "MELE 1,37"),
        )
        assertEquals("6 x 1,59", items("6 x 1,59 9,54", "(13,74 - sc. 4,20)").single().description)
    }

    @Test
    fun `a negative discount total in the items still counts`() {
        assertEquals(
            listOf(ParsedItem("PANE", euro("10,00"), discounts = listOf(euro("-1,00")))),
            items("PANE 10,00", "TOT. SCONTI -1,00"),
        )
    }

    @Test
    fun `footer keywords are found after text from another receipt in the photo`() {
        val receipt =
            ReceiptParser.parse(
                "LATTE 19,68\nSUBTOTALE 19,68\nGi Italia S.r.l. cdc 35 TOTALE COMPLESSIVO 19,68\nDI CUI IVA 2,26",
            )

        assertEquals(euro("19,68"), receipt.total)
        assertEquals(
            euro("4,00"),
            ReceiptParser.parse("LATTE 5,00\nSUBTOTALE 5,00\nxyz TOTALE 4,00\nImporto pagato 4,00").total,
        )
    }

    @Test
    fun `a total in the middle of a line needs a witness`() {
        val cases =
            listOf(
                "LATTE 5,00\nSUBTOTALE 5,00\nRISPARMIO TOTALE 1,00\ncd TOTALE 4,00\nCONTANTI 10,00",
                "LATTE 5,00\nSUBTOTALE 5,00\nab SCONTI TOTALI 1,00\ncd TOTALE 4,00\nCONTANTI 10,00",
                "LATTE 5,00\nSUBTOTALE 5,00\nLIDL 3,10 TOTALE 12,30\nxx TOTALE 4,00\nCONTANTI 5,00",
            )
        cases.forEach { assertNull(ReceiptParser.parse(it).total, it) }
    }

    @Test
    fun `a dot read after a price is left out, a size is not a price`() {
        val receipt = ReceiptParser.parse("MELE 4,00% 2,10.\nVINO ROSSO 0,75 LT\n4,99\nTOTALE 7,09")

        assertEquals(listOf(euro("2,10"), euro("4,99")), receipt.items.map { it.price })
    }

    @Test
    fun `a department line for a few items below is not a discount`() {
        val receipt = ReceiptParser.parse("GASTRONOMIA- 5,00\nPROSCIUTTO 10,00% 3,00\nSALAME 10,00% 2,00\nTOTALE 5,00")

        assertEquals(listOf(euro("3,00"), euro("2,00")), receipt.items.map { it.price })
        assertEquals(emptyList(), receipt.receiptDiscounts)
    }

    @Test
    fun `a discount without VAT rate is not taken for a department line`() {
        val receipt =
            ReceiptParser.parse(
                "CARNE 10,00% 12,00\nPATTO CONVENIENZA - 2,00\nPANE 0,99\nLATTE 1,01\nTOTALE 12,00",
            )

        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `Pewex is a known store`() {
        assertEquals("Pewex", ReceiptParser.parse("PEWEX SUPERMERCATI\nDESCRIZIONE IVA Prezzo\nPANE 1,20").store)
    }

    @Test
    fun `the VAT amount glued to the total row does not replace the total`() {
        val receipt =
            ReceiptParser.parse(
                "PANE 4,00% 3,00\nLATTE 4,00% 2,00\nSUBTOTALE 5,00\nTOTALE COMPLESSIVO 5, 00 0,19\ndi cui IVA",
            )

        assertEquals(euro("5,00"), receipt.total)
    }

    @Test
    fun `a subtotal before a discount glued to the total row does not replace the total`() {
        val receipt =
            ReceiptParser.parse(
                "PANE 4,00% 25,40\nSUBTOTALE 25,40\nSCONTO FEDELTA -3,00\n" +
                    "TOTALE COMPLESSIVO 25,40 22,40\nCONTANTI 30,00",
            )

        assertEquals(euro("22,40"), receipt.total)
    }

    private fun storeOf(vararg lines: String) = ReceiptParser.parse(lines.joinToString("\n")).store

    @Test
    fun `the store is found also when the column titles cannot be read`() {
        assertEquals(
            "Pewex",
            storeOf("PEWEX SUPERMERCATI", "ESEMPIO S.R.L.", "0ESCR1Z10N IVA", "PANE 1,20", "TOTALE 1,20"),
        )
        // A product with a brand's name is not the store.
        assertNull(storeOf("PANE 1,20", "SALE COOP 0,50", "TOTALE 1,70"))
    }

    @Test
    fun `the store is found below stray lines, split or with more mistakes`() {
        val stray = arrayOf("DEA", "X", "Y", "Z")
        assertEquals("Pewex", storeOf(*stray, "PEWEX SUPERMERCATI", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Pewex", storeOf("PE WEX SUPERMERCATI", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Pewex", storeOf("PEVVEX SUPERMERCATI", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Italmark", storeOf("(TALHARK S.P.A.", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Eurospar", storeOf("EUROSPAR", "DESCRIZIONE", "PANE 1,20"))
    }

    @Test
    fun `a town or a legal form is not a store`() {
        assertNull(
            storeOf(
                "FORNO ROSSI",
                "ESEMPIO S.R.L.",
                "VIA ROMA 1",
                "05100 TERNI",
                "06059 TODI",
                "DESCRIZIONE",
                "PANE 1,20",
            ),
        )
        assertNull(storeOf("FORNO ROSSI", "ESEMPIO SOC. COOP. A R.L.", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Coop", storeOf("COOP", "ESEMPIO SOC. COOP.", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Coop", storeOf("UNICOOP ESEMPIO SOC. COOP.", "DESCRIZIONE", "PANE 1,20"))
        assertEquals("Coop", storeOf("SUPERCOOP", "DESCRIZIONE", "PANE 1,20"))
    }

    @Test
    fun `a similar word is not a store`() {
        listOf("VIALE EUROPA 12", "EUROPAM SRL", "EUROSPORT", "INTERSPORT ITALIA", "ITALCAR SRL").forEach {
            assertNull(storeOf("FORNO ROSSI", it, "DESCRIZIONE", "PANE 1,20"), it)
        }
        assertNull(storeOf("FORNO ROSSI", "A", "B", "D", "C.C. IPER", "DESCRIZIONE", "PANE 1,20"))
    }
}
