package io.github.alessiosiriano.scontrini.ui.home

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals

class ReceiptMonthTest {
    @Test
    fun `receipts are split by month of purchase, in the order given, each month with its total`() {
        val receipts =
            listOf(
                receipt(1, LocalDate.of(2026, 12, 20), EuroAmount(1000)),
                // The total was not read: its items count.
                receipt(2, LocalDate.of(2026, 12, 2), total = null, item = EuroAmount(250)),
                receipt(3, LocalDate.of(2026, 11, 30), EuroAmount(700)),
            )

        val months = receipts.byMonth(ZoneOffset.UTC)

        assertEquals(listOf(YearMonth.of(2026, 12), YearMonth.of(2026, 11)), months.map { it.month })
        assertEquals(listOf(EuroAmount(1250), EuroAmount(700)), months.map { it.total })
        assertEquals(listOf(listOf(1L, 2L), listOf(3L)), months.map { month -> month.receipts.map { it.id } })
    }

    @Test
    fun `a receipt not read stays in the month it was saved and adds nothing`() {
        val unread = Receipt(4, SAVED_AT, null, ReceiptReading.Pending)

        val month = listOf(unread).byMonth(ZoneOffset.UTC).single()

        assertEquals(YearMonth.of(2026, 12), month.month)
        assertEquals(EuroAmount.ZERO, month.total)
    }

    private fun receipt(
        id: Long,
        date: LocalDate,
        total: EuroAmount?,
        item: EuroAmount = EuroAmount(100),
    ): Receipt {
        val content = ParsedReceipt("Lidl", date, null, total, listOf(ParsedItem("PANE", item)))
        return Receipt(
            id = id,
            createdAt = SAVED_AT,
            photoUri = null,
            reading = ReceiptReading.Read(listOf("LIDL")),
            details = ReceiptDetails(content, emptyList(), itemsEdited = false, checked = false),
        )
    }

    private companion object {
        val SAVED_AT: Instant = Instant.parse("2026-12-21T10:00:00Z")
    }
}
