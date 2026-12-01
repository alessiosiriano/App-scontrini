package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.SumCheck
import io.github.alessiosiriano.scontrini.data.db.ReceiptEntity
import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class StoredReadingTest {
    private fun entity(
        stored: StoredReading,
        photo: String? = "abc",
    ) = ReceiptEntity(5, 1_700_000_000_000, photo, stored.status, stored.text, stored.failureReason)

    private fun roundTrip(reading: ReceiptReading) = entity(reading.toStored()).toReceipt { "file:///p/$it" }.reading

    @Test
    fun `every reading survives a round trip through the database columns`() {
        val readings =
            listOf(
                ReceiptReading.Pending,
                ReceiptReading.Read(listOf("LATTE 1,29", "TOTALE 1,29")),
                ReceiptReading.NothingFound,
                ReceiptReading.Failed(OcrFailure.IMAGE_UNREADABLE),
                ReceiptReading.Failed(OcrFailure.ENGINE_ERROR),
            )

        readings.forEach { assertEquals(it, roundTrip(it)) }
    }

    @Test
    fun `text saved by an earlier version is read into store, total and items`() {
        // Rows written by v0.2.x only hold the text: the details come from it, with no database change.
        val saved = entity(StoredReading("READ", "Lidl Italia\nDESCRIZIONE\nPANE 4% 1,20\nTOTALE 1,20", null))

        val details = checkNotNull(saved.toReceipt(emptyList(), CategoryContext.EMPTY) { it }.details).content

        assertEquals("Lidl", details.store)
        assertEquals(EuroAmount.parse("1,20"), details.total)
        assertEquals(SumCheck.Matches, details.sumCheck)
    }

    @Test
    fun `maps the other columns`() {
        val receipt = entity(ReceiptReading.Pending.toStored()).toReceipt { "file:///p/$it" }

        assertEquals(5, receipt.id)
        assertEquals(Instant.ofEpochMilli(1_700_000_000_000), receipt.createdAt)
        assertEquals("file:///p/abc", receipt.photoUri)
    }

    @Test
    fun `a deleted photo has no uri`() {
        assertNull(entity(ReceiptReading.Pending.toStored(), photo = null).toReceipt { "file:///p/$it" }.photoUri)
    }

    @Test
    fun `unknown stored values never crash`() {
        val unknownStatus = entity(StoredReading("SOMETHING_NEW", null, null)).toReceipt { it }
        val unknownReason = entity(StoredReading("FAILED", null, "NEW_REASON")).toReceipt { it }

        assertEquals(ReceiptReading.Pending, unknownStatus.reading)
        assertEquals(ReceiptReading.Failed(OcrFailure.ENGINE_ERROR), unknownReason.reading)
    }
}
