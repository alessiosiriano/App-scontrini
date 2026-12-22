package io.github.alessiosiriano.scontrini.data.receipt

import android.content.Context
import android.net.Uri
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.data.db.ReceiptPieceEntity
import io.github.alessiosiriano.scontrini.data.db.ScontriniDatabase
import io.github.alessiosiriano.scontrini.data.photo.PhotoStore
import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Long receipts in pieces against a real database: adding, reading, moving and removing never loses a photo. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36])
class ReceiptPiecesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val fileName = "pieces-test.db"
    private val database = ScontriniDatabase.builder(context, fileName) { it.key }.build()
    private val photoFolder = File(context.filesDir, "receipt_photos")
    private val receipts =
        RoomReceiptRepository(
            database.receiptDao(),
            database.receiptPieceDao(),
            database.categoryDao(),
            PhotoStore(context, Dispatchers.IO),
            Dispatchers.IO,
            inTransaction = { block -> database.withTransaction { block() } },
        )

    @After
    fun tearDown() {
        database.close()
        context.deleteDatabase(fileName)
        photoFolder.deleteRecursively()
    }

    private fun source(name: String): String {
        val file = File(context.cacheDir, name).apply { writeText(name) }
        return Uri.fromFile(file).toString()
    }

    private suspend fun receipt(id: Long): Receipt = checkNotNull(receipts.observeReceipt(id).first())

    private suspend fun longReceipt(): Long {
        val id = checkNotNull(receipts.importPhoto(source("top")))
        receipts.saveReading(id, ReceiptReading.Read(listOf("LIDL", "PANE 1,20", "LATTE 1,29")))
        assertEquals(1, receipts.addPiece(id, source("bottom")))
        receipts.savePieceReading(id, 1, ReceiptReading.Read(listOf("LATTE 1,29", "TOTALE 2,49")))
        return id
    }

    @Test
    fun `a piece is added at the end and waits to be read`() =
        runBlocking {
            val id = checkNotNull(receipts.importPhoto(source("top")))

            assertEquals(1, receipts.addPiece(id, source("bottom")))

            val receipt = receipt(id)
            assertEquals(2, receipt.pieces.size)
            assertEquals(ReceiptReading.Pending, receipt.pieces[1].reading)
            assertTrue(receipt.hasPendingPiece)
        }

    @Test
    fun `the texts of the pieces are joined before reading the receipt`() =
        runBlocking {
            val id = longReceipt()

            val receipt = receipt(id)
            assertEquals(listOf("LIDL", "PANE 1,20", "LATTE 1,29", "TOTALE 2,49"), receipt.textLines)
            val details = checkNotNull(receipt.details)
            assertEquals(EuroAmount(249), details.content.total)
            assertEquals(2, details.content.items.size)
        }

    @Test
    fun `moving a piece swaps photo, frame and text`() =
        runBlocking {
            val id = longReceipt()
            val crop = checkNotNull(Crop.of(0.1f, 0.1f, 0.9f, 0.9f))
            receipts.setPieceFrame(id, 1, PhotoFrame(crop = crop))
            val before = receipt(id).pieces

            receipts.movePiece(id, 1, up = true)

            val after = receipt(id).pieces
            assertEquals(listOf(before[1], before[0]), after)
            receipts.movePiece(id, 0, up = true)
            assertEquals(after, receipt(id).pieces)
        }

    @Test
    fun `removing a piece deletes its photo and keeps the others`() =
        runBlocking {
            val id = longReceipt()
            val first = receipt(id).pieces[0]
            val removedPhoto = File(checkNotNull(Uri.parse(receipt(id).pieces[1].photoUri).path))

            receipts.removePiece(id, 1)

            assertEquals(listOf(first), receipt(id).pieces)
            assertFalse(removedPhoto.exists())
            receipts.removePiece(id, 0)
            assertEquals(listOf(first), receipt(id).pieces)
        }

    @Test
    fun `removing the first piece moves the next one up`() =
        runBlocking {
            val id = longReceipt()
            val second = receipt(id).pieces[1]

            receipts.removePiece(id, 0)

            assertEquals(listOf(second), receipt(id).pieces)
        }

    @Test
    fun `deleting the photos leaves one piece with all the text, deleting the receipt removes every photo`() =
        runBlocking {
            val id = longReceipt()
            val files = receipt(id).pieces.map { File(checkNotNull(Uri.parse(it.photoUri).path)) }

            receipts.deletePhoto(id)

            val receipt = receipt(id)
            assertEquals(1, receipt.pieces.size)
            assertNull(receipt.photoUri)
            assertEquals(listOf("LIDL", "PANE 1,20", "LATTE 1,29", "TOTALE 2,49"), receipt.textLines)
            assertEquals(EuroAmount(249), receipt.details?.content?.total)
            assertTrue(files.none { it.exists() })

            val other = longReceipt()
            val otherFiles = receipt(other).pieces.map { File(checkNotNull(Uri.parse(it.photoUri).path)) }
            receipts.deleteReceipt(other)
            assertNull(receipts.observeReceipt(other).first())
            assertTrue(otherFiles.none { it.exists() })
        }

    @Test
    fun `a piece added to a long receipt without photos does not bring back the empty pieces`() =
        runBlocking {
            val id = longReceipt()
            // As v0.6.0 left it: the photos gone, the pieces still there.
            database.receiptDao().clearPhoto(id)
            database.receiptPieceDao().deletePieces(id)
            database.receiptPieceDao().insertPiece(
                ReceiptPieceEntity(
                    receiptId = id,
                    position = 1,
                    photoFileName = null,
                    readingStatus = "READ",
                    ocrText = "LATTE 1,29\nTOTALE 2,49",
                    failureReason = null,
                ),
            )

            assertEquals(1, receipts.addPiece(id, source("more")))

            val receipt = receipt(id)
            assertEquals(2, receipt.pieces.size)
            assertNull(receipt.pieces[0].photoUri)
            assertEquals(
                listOf("LIDL", "PANE 1,20", "LATTE 1,29", "TOTALE 2,49"),
                receipt.pieces[0].reading.let {
                    (it as ReceiptReading.Read).lines
                },
            )
        }
}
