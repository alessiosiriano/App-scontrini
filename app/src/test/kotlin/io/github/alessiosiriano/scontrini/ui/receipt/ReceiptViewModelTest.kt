package io.github.alessiosiriano.scontrini.ui.receipt

import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure
import io.github.alessiosiriano.scontrini.domain.ocr.OcrResult
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository.Companion.receipt
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReceiptViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun ReceiptViewModel.loaded() = (uiState.value as ReceiptUiState.Loaded).receipt

    @Test
    fun `reads a new receipt from its saved photo and stores the text`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(receipt(1)))
            var requested: String? = null
            val viewModel =
                ReceiptViewModel(1, repository) { uri, _ ->
                    requested = uri
                    OcrResult.Success(listOf("LATTE 1,29"))
                }

            assertEquals("file:///photos/1", requested)
            assertEquals(ReceiptReading.Read(listOf("LATTE 1,29")), viewModel.loaded().reading)
        }

    @Test
    fun `shows the receipt as being read until the text is ready`() =
        runTest {
            val pending = CompletableDeferred<OcrResult>()
            val viewModel = ReceiptViewModel(1, FakeReceiptRepository(listOf(receipt(1)))) { _, _ -> pending.await() }

            assertEquals(ReceiptReading.Pending, viewModel.loaded().reading)

            pending.complete(OcrResult.NothingFound)

            assertEquals(ReceiptReading.NothingFound, viewModel.loaded().reading)
        }

    @Test
    fun `does not read again a receipt that was already read`() =
        runTest {
            var calls = 0
            val repository = FakeReceiptRepository(listOf(receipt(1, ReceiptReading.Read(listOf("PANE 1,00")))))
            ReceiptViewModel(1, repository) { _, _ ->
                calls++
                OcrResult.NothingFound
            }

            assertEquals(0, calls)
            assertEquals(emptyList(), repository.savedReadings)
        }

    @Test
    fun `reread reads the photo again after a failure`() =
        runTest {
            val results = ArrayDeque(listOf(OcrResult.Failed(OcrFailure.ENGINE_ERROR), OcrResult.Success(listOf("OK"))))
            val viewModel =
                ReceiptViewModel(1, FakeReceiptRepository(listOf(receipt(1)))) { _, _ -> results.removeFirst() }
            assertEquals(ReceiptReading.Failed(OcrFailure.ENGINE_ERROR), viewModel.loaded().reading)

            viewModel.reread()

            assertEquals(ReceiptReading.Read(listOf("OK")), viewModel.loaded().reading)
        }

    @Test
    fun `an unexpected exception from the recognizer is stored as an error, not a crash`() =
        runTest {
            val viewModel =
                ReceiptViewModel(1, FakeReceiptRepository(listOf(receipt(1)))) { _, _ -> error("engine exploded") }

            assertEquals(ReceiptReading.Failed(OcrFailure.ENGINE_ERROR), viewModel.loaded().reading)
        }

    @Test
    fun `deleting the receipt removes it and closes the screen`() =
        runTest {
            val text = ReceiptReading.Read(listOf("PANE 1,00"))
            val repository = FakeReceiptRepository(listOf(receipt(1, text), receipt(2, text)))
            val viewModel = ReceiptViewModel(1, repository) { _, _ -> OcrResult.NothingFound }

            viewModel.deleteReceipt()

            assertTrue(viewModel.deleted.value)
            assertEquals(listOf(2L), repository.observeReceipts().first().map { it.id })
        }

    @Test
    fun `deleting the photo keeps the text`() =
        runTest {
            val text = ReceiptReading.Read(listOf("PANE 1,00"))
            val viewModel =
                ReceiptViewModel(1, FakeReceiptRepository(listOf(receipt(1, text)))) { _, _ -> OcrResult.NothingFound }

            viewModel.deletePhoto()

            assertNull(viewModel.loaded().photoUri)
            assertEquals(text, viewModel.loaded().reading)
        }

    @Test
    fun `reread is not possible without a photo`() =
        runTest {
            var calls = 0
            val repository = FakeReceiptRepository(listOf(receipt(1, ReceiptReading.NothingFound, photoUri = null)))
            val viewModel =
                ReceiptViewModel(1, repository) { _, _ ->
                    calls++
                    OcrResult.NothingFound
                }

            viewModel.reread()

            assertEquals(0, calls)
        }

    @Test
    fun `a receipt that does not exist is reported as missing`() =
        runTest {
            val viewModel = ReceiptViewModel(7, FakeReceiptRepository()) { _, _ -> OcrResult.NothingFound }

            assertEquals(ReceiptUiState.Missing, viewModel.uiState.value)
        }

    @Test
    fun `reading again keeps the previous text when the new reading finds nothing`() =
        runTest {
            val text = ReceiptReading.Read(listOf("PANE 1,00"))
            val repository = FakeReceiptRepository(listOf(receipt(1, text)))
            val viewModel = ReceiptViewModel(1, repository) { _, _ -> OcrResult.NothingFound }

            viewModel.reread()

            assertEquals(text, viewModel.loaded().reading)
            assertEquals(ReceiptNotice.REREAD_KEPT_PREVIOUS_TEXT, viewModel.notice.value)
            assertEquals(emptyList(), repository.savedReadings)
        }

    @Test
    fun `reading again replaces the text with the new one`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(receipt(1, ReceiptReading.Read(listOf("PANF 1,0O")))))
            val viewModel = ReceiptViewModel(1, repository) { _, _ -> OcrResult.Success(listOf("PANE 1,00")) }

            viewModel.reread()

            assertEquals(ReceiptReading.Read(listOf("PANE 1,00")), viewModel.loaded().reading)
        }

    @Test
    fun `the saved text stays visible while reading again`() =
        runTest {
            val text = ReceiptReading.Read(listOf("PANE 1,00"))
            val pending = CompletableDeferred<OcrResult>()
            val viewModel =
                ReceiptViewModel(1, FakeReceiptRepository(listOf(receipt(1, text)))) { _, _ -> pending.await() }

            viewModel.reread()

            val state = viewModel.uiState.value as ReceiptUiState.Loaded
            assertEquals(text, state.receipt.reading)
            assertTrue(state.rereading)
            assertFalse(state.canDeletePhoto)
            assertFalse(state.canReread)

            pending.complete(OcrResult.Success(listOf("PANE 1,00")))

            assertFalse((viewModel.uiState.value as ReceiptUiState.Loaded).rereading)
        }

    @Test
    fun `the photo cannot be deleted while it is being read`() =
        runTest {
            val pending = CompletableDeferred<OcrResult>()
            val viewModel = ReceiptViewModel(1, FakeReceiptRepository(listOf(receipt(1)))) { _, _ -> pending.await() }

            assertFalse((viewModel.uiState.value as ReceiptUiState.Loaded).canDeletePhoto)
        }

    @Test
    fun `a storage error is shown instead of crashing`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(receipt(1))).apply { failWrites = true }
            val viewModel = ReceiptViewModel(1, repository) { _, _ -> OcrResult.Success(listOf("OK")) }

            assertEquals(ReceiptNotice.SAVE_FAILED, viewModel.notice.value)
            // The reading is not stuck: the user can try again.
            assertTrue((viewModel.uiState.value as ReceiptUiState.Loaded).canReread)

            viewModel.noticeShown()
            viewModel.deletePhoto()

            assertEquals(ReceiptNotice.SAVE_FAILED, viewModel.notice.value)
        }

    @Test
    fun `trying again after a failed save stores the reading`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(receipt(1))).apply { failWrites = true }
            val viewModel = ReceiptViewModel(1, repository) { _, _ -> OcrResult.Success(listOf("OK")) }

            repository.failWrites = false
            viewModel.reread()

            assertEquals(ReceiptReading.Read(listOf("OK")), viewModel.loaded().reading)
            assertFalse((viewModel.uiState.value as ReceiptUiState.Loaded).unsavedReading)
        }

    @Test
    fun `a piece added later is read and joined to the text above`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(receipt(1, ReceiptReading.Read(listOf("LIDL", "PANE 1,20")))))
            val viewModel =
                ReceiptViewModel(1, repository) { uri, _ ->
                    if (uri ==
                        "file:///photos/bottom"
                    ) {
                        OcrResult.Success(listOf("PANE 1,20", "TOTALE 1,20"))
                    } else {
                        OcrResult.NothingFound
                    }
                }

            repository.addPiece(1, "file:///photos/bottom")

            assertEquals(listOf("LIDL", "PANE 1,20", "TOTALE 1,20"), viewModel.loaded().textLines)
            assertFalse((viewModel.uiState.value as ReceiptUiState.Loaded).busy)
        }

    @Test
    fun `reading again reads every piece and keeps the text of a piece that reads worse`() =
        runTest {
            val top = ReceiptReading.Read(listOf("LIDL"))
            val repository = FakeReceiptRepository(listOf(receipt(1, top)))
            repository.addPiece(1, "file:///photos/bottom")
            repository.savePieceReading(1, 1, ReceiptReading.Read(listOf("TOTALE 1,0O")))
            val read = mutableListOf<String>()
            val viewModel =
                ReceiptViewModel(1, repository) { uri, _ ->
                    read += uri
                    if (uri == "file:///photos/1") OcrResult.NothingFound else OcrResult.Success(listOf("TOTALE 1,00"))
                }

            viewModel.reread()

            assertEquals(listOf("file:///photos/1", "file:///photos/bottom"), read)
            assertEquals(listOf("LIDL", "TOTALE 1,00"), viewModel.loaded().textLines)
            assertEquals(ReceiptNotice.REREAD_KEPT_PREVIOUS_TEXT, viewModel.notice.value)
        }

    @Test
    fun `pieces can be moved and removed`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(receipt(1, ReceiptReading.Read(listOf("A")))))
            repository.addPiece(1, "file:///photos/b")
            repository.savePieceReading(1, 1, ReceiptReading.Read(listOf("B")))
            val viewModel = ReceiptViewModel(1, repository) { _, _ -> OcrResult.NothingFound }

            viewModel.movePiece(1, up = true)
            assertEquals(listOf("B", "A"), viewModel.loaded().textLines)

            viewModel.removePiece(0)
            assertEquals(listOf("A"), viewModel.loaded().textLines)
            assertEquals(1, viewModel.loaded().pieces.size)
        }
}
