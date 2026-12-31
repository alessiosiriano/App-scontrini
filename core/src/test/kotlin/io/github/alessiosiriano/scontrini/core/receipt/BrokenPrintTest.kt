package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** Receipts printed by a till with a dead column, and amounts read one row too low. */
class BrokenPrintTest {
    private fun repaired(vararg names: String): List<String> {
        val items = names.map { ParsedItem(it, EuroAmount(100)) }
        return BrokenColumn.repair(ParsedReceipt(null, null, null, null, items)).items.map { it.description }
    }

    private fun total(line: String) = ReceiptParser.parse("LIDL\nDESCRIZIONE\nPANE 1,20\n$line").total

    @Test
    fun `words broken at the same position of most names are put right`() {
        assertEquals(
            listOf(
                "POLLO INTERO",
                "MOZZARELLA FRESCA",
                "BURRO",
                "BISCOTTI AL LATTE",
                "GRAN SUGO AI FRUTTI",
                "LATTE UHT",
            ),
            repaired(
                "POLL) INTERO",
                "MOZZ 4RELLA FRESCA",
                "BURR )",
                "BISC )TTI AL LATTE",
                "GRAN SUGO AI FRUTTI",
                "LATT E UHT",
            ),
        )
    }

    @Test
    fun `names are left alone without the fault`() {
        val sound = arrayOf("PANE DI CASA", "OLIO DI OLIVA", "MELE GOLDEN", "SALE FINO", "VINO ROSSO", "RISO ARBORIO")
        assertEquals(sound.toList(), repaired(*sound))
        // One broken word alone may be anything.
        val one = arrayOf("POLL ) INTERO", "PASTA", "ACQUA FRIZZANTE", "CAFFE MACINATO", "UOVA FRESCHE", "TE VERDE")
        assertEquals(one.toList(), repaired(*one))
    }

    @Test
    fun `totals are recognised with broken words`() {
        assertEquals(EuroAmount(120), total("TOTA.E OMPLESSTVO 1,20"))
        assertEquals(EuroAmount(120), total("TOTA E 1,20"))
        assertEquals(EuroAmount(120), total("SUBT JTALE 1,20\nImpcrto pagato 1,20"))
        assertNull(total("TOTANI 1,20"))
        assertNull(total("TOTALE SCONTI 1,20"))
    }

    @Test
    fun `amounts read one row too low go back to their row`() {
        val lines =
            listOf("PANE 4,00% 2,00", "Scor to extra", "FUNGHI 10,00% -0,20", "Scor to extra 4,00% 1,99", "4,00% -0,19")
        assertEquals(
            listOf(
                "PANE 4,00% 2,00",
                "Scor to extra 10,00% -0,20",
                "FUNGHI 4,00% 1,99",
                "Scor to extra",
                "4,00% -0,19",
            ),
            SlippedAmounts.putBack(lines),
        )
        val receipt = ReceiptParser.parse((listOf("DESCRIZIONE") + lines + "TOTALE 3,60").joinToString("\n"))
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `other minus lines stay where they are`() {
        val lines = listOf("FARINA 0,99", "PATTO CONVENIENZA 4,00% -0,10", "PANE 1,20", "SCONTO", "-0,20", "LATTE 1,29")
        assertEquals(lines, SlippedAmounts.putBack(lines))
    }

    @Test
    fun `one product bought many times is not a broken print`() {
        for (name in listOf("PAN. GR", "LAT. PS", "PANE A", "PIZZA 4 FORMAGGI", "FIOR DI LATTE")) {
            assertEquals(List(6) { name }, repaired(*Array(6) { name }))
        }
    }

    @Test
    fun `whole words keep their short word on a broken receipt too`() {
        val broken = arrayOf("POLL ) INTERO", "BURR ) FRESCO", "MOZZ 4RELLA", "TONN ) ALL OLIO", "FIOR DI LATTE")
        assertEquals("FIOR DI LATTE", repaired(*broken).last())
        assertEquals("POLLO INTERO", repaired(*broken).first())
    }

    @Test
    fun `amounts slipped over several products all go back`() {
        val lines =
            listOf(
                "MELE 4,37",
                "Sconto extra",
                "FUNGHI -0,44",
                "Sconto extra 1,99",
                "SUGO -0,20",
                "Sconto extra 2,79",
                "10,00% -0,28",
            )
        val receipt = ReceiptParser.parse((listOf("DESCRIZIONE") + lines + "TOTALE 8,23").joinToString("\n"))
        assertEquals(listOf("MELE", "FUNGHI", "SUGO"), receipt.items.map { it.description })
        assertEquals(SumCheck.Matches, receipt.sumCheck)
    }

    @Test
    fun `SCOTTI is rice, not a discount`() {
        val lines = listOf("LATTE 1,50", "Sconto soci", "LATTE -0,30", "SCOTTI RISO ARBORIO 2,49")
        assertEquals(lines, SlippedAmounts.putBack(lines))
    }

    @Test
    fun `a subtotal is not the total and cash is not a card`() {
        assertFalse(LineKind.isTotal("SUBTOTALE COMPLESSIVO 24,93"))
        assertFalse(LineKind.isCardPayment("PAGAMENTO NON ELETTRONICO 5,00"))
    }

    @Test
    fun `a last amount equal to the sum of the others is the total`() {
        fun parsed(vararg lines: String) = ReceiptParser.parse("NEGOZIO\nDESCRIZIONE\n" + lines.joinToString("\n"))

        val receipt = parsed("PANE 1,20", "LATTE 1,30", "T T .E 2,50")
        assertEquals(EuroAmount(250), receipt.total)
        assertEquals(SumCheck.Matches, receipt.sumCheck)
        assertEquals(EuroAmount(250), parsed("PANE 1,20", "LATTE 1,30", "TDTAIE 2,50").total)
        // A product may cost the sum of the others by chance.
        listOf("FORMAGGIO", "UVA", "THE").forEach {
            assertNull(parsed("PANE 1,20", "LATTE 1,30", "$it 2,50").total, it)
        }
        assertNull(parsed("PANE 1,20", "LATTE 1,30", "T T .E 2,50", "TOTALE COMPLESSIVO").total)
        assertNull(parsed("PANE 1,20", "LATTE 1,30", "T T .E 2,50", "IMPORTO PAGATO 5,00").total)
        assertEquals(3, parsed("PANE 1,20", "LATTE 1,30", "T T .E 2,50", "TOTALE 5,00").items.size)
    }
}
