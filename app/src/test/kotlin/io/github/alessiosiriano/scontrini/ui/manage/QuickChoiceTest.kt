package io.github.alessiosiriano.scontrini.ui.manage

import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure
import io.github.alessiosiriano.scontrini.domain.photo.exceedsWarning
import io.github.alessiosiriano.scontrini.domain.photo.galleryName
import io.github.alessiosiriano.scontrini.domain.photo.mayReducePhotos
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptPiece
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Which receipts "Scelta rapida" picks, and which photos may be deleted or reduced without losing data. */
class QuickChoiceTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val receipts =
        listOf(
            receipt(1, "Lidl", LocalDate.of(2026, 12, 1)),
            receipt(2, "Coop", LocalDate.of(2026, 9, 1)),
            receipt(3, "Lidl", LocalDate.of(2026, 9, 22)),
            receipt(4, "Lidl", LocalDate.of(2025, 11, 1)),
            receipt(5, "Lidl", LocalDate.of(2025, 11, 1), sumMatches = false),
            Receipt(6, savedAt, "file:///6", ReceiptReading.NothingFound),
        )

    private fun choose(choice: QuickChoice) = receipts.matching(choice, today, ZoneOffset.UTC).map { it.id }

    @Test
    fun `everything that is set must match`() {
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L, 6L), choose(QuickChoice(inOrderOnly = false)))
        assertEquals(listOf(1L, 2L, 3L, 4L), choose(QuickChoice()))
        // Exactly three months ago is not older than three months.
        assertEquals(listOf(2L, 4L), choose(QuickChoice(olderThanMonths = 3)))
        assertEquals(listOf(4L), choose(QuickChoice(olderThanMonths = 3, store = "Lidl")))
        assertEquals(listOf(4L, 5L), choose(QuickChoice(olderThanMonths = 12, inOrderOnly = false)))
    }

    @Test
    fun `stores are listed once in alphabetical order`() {
        assertEquals(listOf("Coop", "Lidl"), receipts.stores())
    }

    @Test
    fun `photos are needed while any piece is unread, even after a correction`() {
        val read = receipts.first()
        assertTrue(read.keepsDataWithoutPhoto())
        assertFalse(receipts.last().keepsDataWithoutPhoto())
        val unread = ReceiptPiece("file:///b", PhotoFrame.NONE, ReceiptReading.Failed(OcrFailure.entries.first()))
        val withUnreadPiece = read.copy(morePieces = listOf(unread))
        assertFalse(withUnreadPiece.keepsDataWithoutPhoto())
        // One corrected product does not mean that the unread piece was typed too.
        val corrected = withUnreadPiece.copy(details = read.details?.copy(itemsEdited = true))
        assertFalse(corrected.keepsDataWithoutPhoto())
        val nothingFound = ReceiptPiece("file:///b", PhotoFrame.NONE, ReceiptReading.NothingFound)
        assertFalse(read.copy(morePieces = listOf(nothingFound)).keepsDataWithoutPhoto())
        // Nor when the piece that was read has been removed and only the unread one is left.
        assertFalse(corrected.copy(reading = unread.reading, morePieces = emptyList()).keepsDataWithoutPhoto())
    }

    @Test
    fun `photos to check or unread are never reduced by themselves`() {
        val reducible = receipts.filter { it.mayReducePhotos(before = null, ZoneOffset.UTC) }
        assertEquals(listOf(1L, 2L, 3L, 4L), reducible.map { it.id })
        val old = receipts.filter { it.mayReducePhotos(LocalDate.of(2026, 9, 22), ZoneOffset.UTC) }
        assertEquals(listOf(2L, 4L), old.map { it.id })
        val pending = ReceiptPiece("file:///b", PhotoFrame.NONE, ReceiptReading.Pending)
        val halfRead = receipts.first().copy(morePieces = listOf(pending))
        assertFalse(halfRead.mayReducePhotos(before = null, ZoneOffset.UTC))
    }

    @Test
    fun `the warning starts above the threshold`() {
        assertFalse(exceedsWarning(300_000_000L, 300))
        assertTrue(exceedsWarning(300_000_001L, 300))
    }

    @Test
    fun `the gallery name has date, store and piece`() {
        val receipt = receipt(1, "Carrefour/Express", LocalDate.of(2026, 12, 1))
        assertEquals("Scontrino 2026-12-01 Carrefour Express", receipt.galleryName(0, ZoneOffset.UTC))
        val long = receipt.copy(morePieces = listOf(ReceiptPiece(null, PhotoFrame.NONE, ReceiptReading.Pending)))
        assertEquals("Scontrino 2026-12-01 Carrefour Express pezzo 2", long.galleryName(1, ZoneOffset.UTC))
        assertEquals("Scontrino 2026-12-20", receipts.last().galleryName(0, ZoneOffset.UTC))
    }

    companion object {
        private val savedAt = Instant.parse("2026-12-20T10:00:00Z")

        fun receipt(
            id: Long,
            store: String,
            date: LocalDate = LocalDate.of(2026, 12, 1),
            sumMatches: Boolean = true,
        ): Receipt {
            val item = ParsedItem("PANE", EuroAmount(100))
            val total = EuroAmount(if (sumMatches) 100 else 150)
            val content = ParsedReceipt(store, date, null, total, listOf(item))
            return Receipt(
                id = id,
                createdAt = savedAt,
                photoUri = "file:///$id",
                reading = ReceiptReading.Read(listOf(store)),
                details = ReceiptDetails(content, emptyList(), itemsEdited = false, checked = false),
            )
        }
    }
}
