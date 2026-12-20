package io.github.alessiosiriano.scontrini.domain.statistics

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.statistics.CategoryRef
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReceiptSpendingTest {
    private val rome = ZoneId.of("Europe/Rome")

    // 23:30 UTC on November 25th is already November 26th in Rome.
    private val savedAt = Instant.parse("2026-11-25T23:30:00Z")
    private val meat = Category(7, "Carne", 1)

    private val yogurt = ParsedItem("YOGURT", EuroAmount(300), Quantity.Pieces(4, EuroAmount(75)))
    private val steak = ParsedItem("BISTECCA", EuroAmount(1000), discounts = listOf(EuroAmount(-200)))

    @Test
    fun `items keep the user's name, category, paid amount and pieces`() {
        val spending = receipt(parsed(LocalDate.of(2026, 11, 20), EuroAmount(1000))).toSpending(rome)

        assertEquals(LocalDate.of(2026, 11, 20), spending.date)
        assertEquals("Lidl", spending.store)
        assertEquals(EuroAmount(1000), spending.amount)
        assertEquals(listOf("Yogurt", "Bistecca"), spending.items.map { it.name })
        assertEquals(listOf(null, CategoryRef(7, "Carne")), spending.items.map { it.category })
        assertEquals(listOf(EuroAmount(300), EuroAmount(800)), spending.items.map { it.paid })
        assertEquals(listOf(4, 1), spending.items.map { it.pieces })
        assertEquals(EuroAmount(-100), spending.receiptDiscounts)
        assertFalse(spending.needsReview)
    }

    @Test
    fun `a date after the day of saving is not trusted`() {
        val spending = receipt(parsed(LocalDate.of(2062, 11, 20), EuroAmount(1100))).toSpending(rome)
        assertEquals(LocalDate.of(2026, 11, 26), spending.date)
    }

    @Test
    fun `without a total the items are summed`() {
        val spending = receipt(parsed(null, null)).toSpending(rome)
        assertEquals(LocalDate.of(2026, 11, 26), spending.date)
        assertEquals(EuroAmount(1000), spending.amount)
        assertTrue(spending.needsReview)
    }

    @Test
    fun `a suggested name is the name counted, as shown on the receipt`() {
        val suggested = ReceiptLine(yogurt, "Yogurt greco", null, null, nameSuggested = true)
        val receipt = receipt(parsed(null, null))
        val details = checkNotNull(receipt.details)
        val spending = receipt.copy(details = details.copy(lines = listOf(suggested))).toSpending(rome)
        assertEquals(listOf("Yogurt greco"), spending.items.map { it.name })
    }

    @Test
    fun `a receipt not read has no amount and is to check`() {
        val spending = Receipt(5, savedAt, null, ReceiptReading.NothingFound).toSpending(rome)
        assertNull(spending.amount)
        assertTrue(spending.items.isEmpty())
        assertTrue(spending.needsReview)
        assertEquals(LocalDate.of(2026, 11, 26), spending.date)
    }

    private fun parsed(
        date: LocalDate?,
        total: EuroAmount?,
    ) = ParsedReceipt(
        store = "Lidl",
        date = date,
        time = null,
        total = total,
        items = listOf(yogurt, steak),
        receiptDiscounts = listOf(EuroAmount(-100)),
    )

    private fun receipt(content: ParsedReceipt): Receipt {
        val lines =
            listOf(
                ReceiptLine(yogurt, "Yogurt", null, null),
                ReceiptLine(steak, "Bistecca", meat, CategorySource.OWN),
            )
        return Receipt(
            id = 1,
            createdAt = savedAt,
            photoUri = null,
            reading = ReceiptReading.Read(listOf("LIDL")),
            details = ReceiptDetails(content, lines, itemsEdited = false, checked = false),
        )
    }
}
