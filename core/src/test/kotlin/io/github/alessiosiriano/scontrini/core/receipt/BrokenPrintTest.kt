package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import kotlin.test.Test
import kotlin.test.assertEquals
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
}
