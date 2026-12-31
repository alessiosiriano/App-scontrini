package io.github.alessiosiriano.scontrini.core.receipt

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Made-up VAT numbers with a right check digit; [MISREAD] is [SHOP] with one digit read wrong. */
private const val SHOP = "01234560587"
private const val OTHER_SHOP = "07654320154"
private const val MISREAD = "01234660587"

class StoreDirectoryTest {
    private fun vatOf(vararg lines: String) = ReceiptParser.header(lines.joinToString("\n")).vatNumber

    private fun example(
        vatNumber: String?,
        read: String? = null,
        typed: String? = null,
    ) = StoreExample(ReceiptHeader(read, vatNumber), typed)

    @Test
    fun `the VAT number is read with its label written in different ways`() {
        listOf(
            "P.IVA $SHOP",
            "P. IVA: $SHOP",
            "PARTITA IVA $SHOP",
            "PI$SHOP REG 1",
            "TEL, 060000000 P.IVA $SHOP",
            "IT$SHOP",
        ).forEach { assertEquals(SHOP, vatOf("NEGOZIO", it, "DESCRIZIONE", "PANE 1,20"), it) }
        assertEquals(SHOP, vatOf("P.IVA " + SHOP.replace('0', 'O').replace('1', 'I'), "DESCRIZIONE"))
    }

    @Test
    fun `other long numbers are not a VAT number`() {
        assertNull(vatOf("TEL 06999999999", "TESSERA 1234567890123", "DESCRIZIONE", "PANE 1,20"))
        // Below the column titles or the first price it is not the shop's.
        assertNull(vatOf("NEGOZIO", "DESCRIZIONE", "PANE 1,20", "P.IVA $SHOP"))
        assertNull(vatOf("NEGOZIO", "PANE 1,20", "P.IVA $SHOP"))
    }

    @Test
    fun `a date above the VAT number does not end the header`() {
        assertEquals(SHOP, vatOf("NEGOZIO", "20.12.2026 18:42", "TEL 06.12.34", "P.IVA $SHOP", "PANE 1,20"))
    }

    @Test
    fun `a right number wins over a misread one`() {
        assertEquals(SHOP, vatOf("P.IVA $MISREAD", "P.IVA $SHOP", "DESCRIZIONE"))
        assertEquals(MISREAD, vatOf("P.IVA $MISREAD", "DESCRIZIONE"))
    }

    @Test
    fun `a name read or typed once names the shop`() {
        val stores =
            StoreDirectory.of(
                listOf(example(SHOP, read = "Pewex"), example(OTHER_SHOP, typed = "Forno Rossi")),
            )

        assertEquals("Pewex", stores.storeFor(SHOP))
        assertEquals("Forno Rossi", stores.storeFor(OTHER_SHOP))
        assertNull(stores.storeFor(null))
        assertNull(StoreDirectory.EMPTY.storeFor(SHOP))
    }

    @Test
    fun `typed names win, then the most frequent, then the newest`() {
        val read = List(3) { example(SHOP, read = "Todis") }

        assertEquals("Pewex", StoreDirectory.of(read + example(SHOP, typed = "Pewex")).storeFor(SHOP))
        val typed = listOf("Pewx", "Pewex", "Pewex").map { example(SHOP, typed = it) }
        assertEquals("Pewex", StoreDirectory.of(typed).storeFor(SHOP))
        assertEquals("Pewx", StoreDirectory.of(typed.take(2)).storeFor(SHOP))
    }

    @Test
    fun `a number with one wrong digit still finds its shop but teaches nothing`() {
        assertEquals("Pewex", StoreDirectory.of(listOf(example(SHOP, read = "Pewex"))).storeFor(MISREAD))
        assertNull(StoreDirectory.of(listOf(example(MISREAD, read = "Pewex"))).storeFor(SHOP))
        assertNull(StoreDirectory.of(listOf(example(OTHER_SHOP, read = "Lidl"))).storeFor(MISREAD))
    }

    private fun header(vararg lines: String) = ReceiptParser.header(lines.joinToString("\n"))

    private fun typedOn(
        name: String,
        vararg lines: String,
    ) = StoreExample(header(*lines), name)

    @Test
    fun `a shop with no VAT number is found by the name at the top once typed`() {
        val stores = StoreDirectory.of(listOf(typedOn("Pachino", "PACHINO 3", "VIA DEGLI ESEMPI 1", "kg €/kg")))

        assertEquals("Pachino", stores.storeOf(header("PACHINO 3", "VIA DEGLI ESEMPI 1")))
        assertEquals("Pachino", stores.storeOf(header("PACHLNO 3", "VIA DEGLI ESEMPI 1")))
        assertEquals("Pachino", stores.storeOf(header("* *", "PACHINO")))
        assertNull(stores.storeOf(header("ALTRO NEGOZIO", "VIA DEGLI ESEMPI 1", "00100 ROMA")))
        assertNull(StoreDirectory.of(listOf(StoreExample(header("PACHINO"), null))).storeOf(header("PACHINO")))
    }

    @Test
    fun `the name typed on a receipt whose top cannot be read finds the others, its address does not`() {
        val stores = StoreDirectory.of(listOf(typedOn("Pachino", "VIA DEGLI ESEMPI 1", "00100 ROMA")))

        assertEquals("Pachino", stores.storeOf(header("PACHINO 3")))
        assertNull(stores.storeOf(header("VIA DEGLI ESEMPI 1", "00100 ROMA")))
    }

    @Test
    fun `a line printed by shops with different names names none, and the VAT number comes first`() {
        val stores =
            StoreDirectory.of(
                listOf(typedOn("Da Mario", "ORTOFRUTTA"), typedOn("Da Luigi", "ORTOFRUTTA", "P.IVA $SHOP")),
            )

        assertNull(stores.storeOf(header("ORTOFRUTTA")))
        assertEquals("Da Luigi", stores.storeOf(header("ORTOFRUTTA", "P.IVA $SHOP")))
    }
}
