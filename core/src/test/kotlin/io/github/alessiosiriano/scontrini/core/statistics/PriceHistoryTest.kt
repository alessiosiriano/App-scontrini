package io.github.alessiosiriano.scontrini.core.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PriceHistoryTest {
    private fun receipt(
        id: Long,
        date: LocalDate,
        store: String?,
        vararg items: SpendingItem,
    ) = SpendingReceipt(id, date, store, amount = null, items = items.toList())

    private val milkKey = productKeyOf("Latte PS 1L")

    @Test
    fun `price per piece on every receipt, newest first, whatever the case of the name`() {
        val statistics =
            SpendingStatistics(
                listOf(
                    receipt(1, LocalDate.of(2026, 9, 1), "Lidl", SpendingItem("LATTE PS 1L", null, euro(119))),
                    receipt(2, LocalDate.of(2026, 11, 1), "Coop", SpendingItem("Latte PS 1L", null, euro(258), 2)),
                    receipt(3, LocalDate.of(2026, 10, 1), "Lidl", SpendingItem("Pane", null, euro(150))),
                ),
            )
        val history = statistics.priceHistory(milkKey)
        assertEquals(PriceUnit.PIECE, history.unit)
        assertEquals(listOf(2L, 1L), history.points.map { it.receiptId })
        assertEquals(euro(129), history.latest?.unitPrice)
        assertEquals(2, history.latest?.pieces)
        assertEquals(1L, history.lowest?.receiptId)
        assertEquals(2L, history.highest?.receiptId)
        assertEquals(euro(124), history.average)
        assertEquals(0, history.leftOut)
    }

    @Test
    fun `lines of the same product on one receipt count together`() {
        val statistics =
            SpendingStatistics(
                listOf(
                    receipt(
                        1,
                        LocalDate.of(2026, 11, 1),
                        "Lidl",
                        SpendingItem("Latte PS 1L", null, euro(119)),
                        SpendingItem("LATTE PS 1L", null, euro(99), discounted = true),
                    ),
                ),
            )
        val point = statistics.priceHistory(milkKey).points.single()
        assertEquals(euro(109), point.unitPrice)
        assertEquals(2, point.pieces)
        assertTrue(point.discounted)
    }

    @Test
    fun `products sold by weight compare the price per kilogram`() {
        val statistics =
            SpendingStatistics(
                listOf(
                    receipt(1, LocalDate.of(2026, 10, 1), "Lidl", apples(euro(137), grams = 550)),
                    receipt(2, LocalDate.of(2026, 11, 1), "Coop", apples(euro(299), grams = 1000)),
                ),
            )
        val history = statistics.priceHistory(productKeyOf("Mele golden"))
        assertEquals(PriceUnit.KILOGRAM, history.unit)
        // 1,37 € for 0,550 kg is 2,4909 €/kg, rounded to 2,49.
        assertEquals(listOf(euro(299), euro(249)), history.points.map { it.unitPrice })
        assertEquals(550, history.points.last().grams)
    }

    @Test
    fun `unreadable prices and purchases sold the other way are left out`() {
        val statistics =
            SpendingStatistics(
                listOf(
                    receipt(1, LocalDate.of(2026, 9, 1), "Lidl", SpendingItem("Latte PS 1L", null, euro(119), 1, 1000)),
                    receipt(2, LocalDate.of(2026, 10, 1), "Lidl", SpendingItem("Latte PS 1L", null, null)),
                    receipt(3, LocalDate.of(2026, 11, 1), "Coop", SpendingItem("Latte PS 1L", null, euro(129))),
                ),
            )
        val history = statistics.priceHistory(milkKey)
        assertEquals(PriceUnit.PIECE, history.unit)
        assertEquals(listOf(3L), history.points.map { it.receiptId })
        assertEquals(2, history.leftOut)
    }

    @Test
    fun `most purchases decide the unit, not one misread quantity`() {
        val statistics =
            SpendingStatistics(
                listOf(
                    receipt(1, LocalDate.of(2026, 9, 1), "Lidl", apples(euro(137), grams = 550)),
                    receipt(2, LocalDate.of(2026, 10, 1), "Lidl", apples(euro(299), grams = 1000)),
                    // The weight line was not read on the newest receipt.
                    receipt(3, LocalDate.of(2026, 11, 1), "Lidl", SpendingItem("Mele golden", null, euro(150))),
                ),
            )
        val history = statistics.priceHistory(productKeyOf("Mele golden"))
        assertEquals(PriceUnit.KILOGRAM, history.unit)
        assertEquals(listOf(2L, 1L), history.points.map { it.receiptId })
        assertEquals(1, history.leftOut)
    }

    @Test
    fun `a receipt counts once and an unreadable discount leaves its line out`() {
        val statistics =
            SpendingStatistics(
                listOf(
                    receipt(
                        1,
                        LocalDate.of(2026, 10, 1),
                        "Lidl",
                        SpendingItem("Latte PS 1L", null, null),
                        SpendingItem("Latte PS 1L", null, null),
                    ),
                    receipt(
                        2,
                        LocalDate.of(2026, 11, 1),
                        "Coop",
                        SpendingItem("Latte PS 1L", null, euro(129)),
                        SpendingItem("Latte PS 1L", null, euro(159), unreadableDiscount = true),
                    ),
                ),
            )
        val history = statistics.priceHistory(milkKey)
        assertEquals(euro(129), history.points.single().unitPrice)
        assertEquals(1, history.points.single().pieces)
        assertEquals(1, history.leftOut)
    }

    @Test
    fun `a product never bought has an empty history`() {
        val history = SpendingStatistics(emptyList()).priceHistory(milkKey)
        assertTrue(history.points.isEmpty())
        assertNull(history.average)
        assertNull(history.lowest)
    }

    private fun apples(
        paid: EuroAmount,
        grams: Int,
    ) = SpendingItem("Mele golden", null, paid, weightGrams = grams)

    private fun euro(cents: Long) = EuroAmount(cents)
}
