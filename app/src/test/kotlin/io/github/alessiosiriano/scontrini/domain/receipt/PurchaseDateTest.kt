package io.github.alessiosiriano.scontrini.domain.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class PurchaseDateTest {
    private val rome = ZoneId.of("Europe/Rome")

    @Test
    fun `the date on the receipt wins over the day of saving, unless it is in the future`() {
        assertEquals(LocalDate.of(2026, 12, 1), receipt(1, "2026-12-20T10:00:00Z", LocalDate.of(2026, 12, 1)).day())
        assertEquals(LocalDate.of(2026, 12, 20), receipt(1, "2026-12-20T10:00:00Z", LocalDate.of(2062, 12, 1)).day())
        // 23:30 UTC is already the next day in Rome.
        assertEquals(LocalDate.of(2026, 12, 21), receipt(1, "2026-12-20T23:30:00Z", null).day())
    }

    @Test
    fun `receipts are listed by purchase date, then by saving`() {
        val photographedLate = receipt(1, "2026-12-20T10:00:00Z", LocalDate.of(2026, 12, 1))
        val recent = receipt(2, "2026-12-10T10:00:00Z", LocalDate.of(2026, 12, 9))
        val noDate = receipt(3, "2026-12-05T10:00:00Z", null)
        val sameDayLater = receipt(4, "2026-12-21T10:00:00Z", LocalDate.of(2026, 12, 1))

        val ordered = listOf(photographedLate, recent, noDate, sameDayLater).byPurchaseDate(rome)

        assertEquals(listOf(2L, 3L, 4L, 1L), ordered.map { it.id })
    }

    private fun Receipt.day() = purchaseDate(rome)

    private fun receipt(
        id: Long,
        savedAt: String,
        date: LocalDate?,
    ): Receipt {
        val content = ParsedReceipt("Coop", date, null, EuroAmount(100), emptyList())
        return Receipt(
            id = id,
            createdAt = Instant.parse(savedAt),
            photoUri = null,
            reading = ReceiptReading.Read(listOf("COOP")),
            details = ReceiptDetails(content, emptyList(), itemsEdited = false, checked = false),
        )
    }
}
