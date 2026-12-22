package io.github.alessiosiriano.scontrini.ui.camera

import androidx.camera.core.ImageCapture
import io.github.alessiosiriano.scontrini.domain.receipt.CaptureStorage
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoSize
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import io.github.alessiosiriano.scontrini.ui.common.ImportState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class CameraViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakeCaptureStorage : CaptureStorage {
        var failCreate = false
        val created = mutableListOf<String>()
        val deleted = mutableListOf<String>()

        override suspend fun newCaptureFile(): String {
            if (failCreate) throw IOException("no space")
            return "/cache/capture-${created.size}.jpg".also { created += it }
        }

        override suspend fun delete(path: String) {
            deleted += path
        }

        var photoSize: PhotoSize? = PhotoSize(3000, 4000)

        override suspend fun shownSize(path: String): PhotoSize? = photoSize

        override suspend fun deleteLeftovers(nowEpochMs: Long) = Unit
    }

    private val captures = FakeCaptureStorage()

    private fun viewModel(repository: FakeReceiptRepository = FakeReceiptRepository()) =
        CameraViewModel(repository, captures, fileUriOf = { "file://$it" })

    @Test
    fun `a photo taken is saved as a new receipt and the capture is removed`() =
        runTest {
            val repository = FakeReceiptRepository()
            val viewModel = viewModel(repository)
            var path: String? = null

            viewModel.capture { path = it }
            assertEquals(ImportState.Importing, viewModel.state.value)
            viewModel.onCaptureSaved(checkNotNull(path))

            assertEquals(ImportState.Imported(1), viewModel.state.value)
            assertEquals(
                "file:///cache/capture-0.jpg",
                repository.receipts.value
                    .single()
                    .photoUri,
            )
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `a photo taken is cropped to the frame of the preview`() =
        runTest {
            val repository = FakeReceiptRepository()
            val viewModel = viewModel(repository)
            viewModel.onPreviewSized(1000, 2000)

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Imported(1), viewModel.state.value)
            val frame =
                repository.receipts.value
                    .single()
                    .photoFrame
            assertEquals(ReceiptFrameGeometry.crop(1000f, 2000f), frame.crop)
            assertEquals(0, frame.quarterTurns)
        }

    @Test
    fun `a photo taken for a long receipt is added to it as a further piece, cropped to the frame`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(FakeReceiptRepository.receipt(5)))
            val viewModel = CameraViewModel(repository, captures, pieceOf = 5, fileUriOf = { "file://$it" })
            viewModel.onPreviewSized(1000, 2000)

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Imported(5), viewModel.state.value)
            val receipt = repository.receipts.value.single()
            assertEquals(2, receipt.pieces.size)
            assertEquals("file:///cache/capture-0.jpg", receipt.pieces[1].photoUri)
            assertEquals(ReceiptFrameGeometry.crop(1000f, 2000f), receipt.pieces[1].frame.crop)
            assertNull(receipt.photoFrame.crop)
        }

    @Test
    fun `a piece for a receipt deleted meanwhile is reported as not saved`() =
        runTest {
            val viewModel =
                CameraViewModel(FakeReceiptRepository(), captures, pieceOf = 5, fileUriOf = { "file://$it" })

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Failed(), viewModel.state.value)
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `a photo saved sideways from the preview gets the crop turned with it`() =
        runTest {
            val repository = FakeReceiptRepository()
            captures.photoSize = PhotoSize(4000, 3000)
            val viewModel = viewModel(repository)
            viewModel.onPreviewSized(1000, 2000)

            viewModel.capture { viewModel.onCaptureSaved(it) }

            val crop =
                assertNotNull(
                    repository.receipts.value
                        .single()
                        .photoFrame.crop,
                )
            val portrait = assertNotNull(ReceiptFrameGeometry.crop(1000f, 2000f))
            assertEquals(portrait.top, crop.left)
            assertEquals(portrait.left, crop.top)
        }

    @Test
    fun `a photo whose size cannot be read is kept whole`() =
        runTest {
            val repository = FakeReceiptRepository()
            captures.photoSize = null
            val viewModel = viewModel(repository)
            viewModel.onPreviewSized(1000, 2000)

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Imported(1), viewModel.state.value)
            assertNull(
                repository.receipts.value
                    .single()
                    .photoFrame.crop,
            )
        }

    @Test
    fun `a crop that cannot be saved still keeps the photo`() =
        runTest {
            val repository = FakeReceiptRepository().apply { failWrites = true }
            val viewModel = viewModel(repository)
            viewModel.onPreviewSized(1000, 2000)

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Imported(1), viewModel.state.value)
            assertNull(
                repository.receipts.value
                    .single()
                    .photoFrame.crop,
            )
        }

    @Test
    fun `a camera error that is not temporary is reported at once and the capture is removed`() =
        runTest {
            val viewModel = viewModel()
            var shots = 0

            viewModel.capture { path ->
                shots++
                viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_FILE_IO, cause = "IOException")
            }
            advanceUntilIdle()

            assertEquals(1, shots)
            assertEquals(
                ImportState.Failed(cameraErrorCode = ImageCapture.ERROR_FILE_IO, cameraErrorCause = "IOException"),
                viewModel.state.value,
            )
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    /** What the screen does with [CameraViewModel.retryPath]: takes the shot again with [shoot]. */
    private fun CameraViewModel.retryWith(shoot: (String) -> Unit) {
        val path = retryPath.value ?: return
        if (onRetryStarted()) shoot(path)
    }

    @Test
    fun `a camera closed for a moment is retried into the same file and the photo is saved`() =
        runTest {
            val repository = FakeReceiptRepository()
            val viewModel = viewModel(repository)

            viewModel.capture { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED) }
            assertEquals(ImportState.Importing, viewModel.state.value)
            assertNull(viewModel.retryPath.value)
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)

            assertEquals("/cache/capture-0.jpg", viewModel.retryPath.value)
            assertEquals(ImportState.Importing, viewModel.state.value)
            viewModel.retryWith { path -> viewModel.onCaptureSaved(path) }

            assertNull(viewModel.retryPath.value)
            assertEquals(ImportState.Imported(1), viewModel.state.value)
            assertEquals(1, captures.created.size)
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `a retry is asked only after a short pause`() =
        runTest {
            val viewModel = viewModel()

            viewModel.capture { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED) }
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS - 1)
            assertNull(viewModel.retryPath.value)
            advanceTimeBy(2)

            assertEquals("/cache/capture-0.jpg", viewModel.retryPath.value)
        }

    @Test
    fun `a retry the camera never takes is reported instead of waiting for ever`() =
        runTest {
            val viewModel = viewModel()

            viewModel.capture { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED) }
            advanceUntilIdle()

            assertNull(viewModel.retryPath.value)
            assertEquals(ImportState.Failed(cameraErrorCode = ImageCapture.ERROR_CAMERA_CLOSED), viewModel.state.value)
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `a lasting error after a temporary one is reported at once`() =
        runTest {
            val viewModel = viewModel()

            viewModel.capture { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED) }
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)
            viewModel.retryWith { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_FILE_IO) }
            advanceUntilIdle()

            assertNull(viewModel.retryPath.value)
            assertEquals(ImportState.Failed(cameraErrorCode = ImageCapture.ERROR_FILE_IO), viewModel.state.value)
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `an old wait does not give up a newer retry`() =
        runTest {
            val viewModel = viewModel()
            val fails: (
                String,
            ) -> Unit = { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED) }

            viewModel.capture(fails)
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)
            viewModel.retryWith(fails)
            // The second retry is asked 500 ms after the first; the first wait ends while it is still pending.
            advanceTimeBy(CameraViewModel.RETRY_WAIT_TIMEOUT_MS)

            assertEquals("/cache/capture-0.jpg", viewModel.retryPath.value)
            assertEquals(ImportState.Importing, viewModel.state.value)
        }

    @Test
    fun `a retry given up meanwhile is not taken`() =
        runTest {
            val viewModel = viewModel()

            viewModel.capture { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED) }
            advanceUntilIdle()

            assertEquals(false, viewModel.onRetryStarted())
        }

    @Test
    fun `a failed shot is retried too`() =
        runTest {
            val viewModel = viewModel()

            viewModel.capture { path -> viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAPTURE_FAILED) }
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)

            assertEquals("/cache/capture-0.jpg", viewModel.retryPath.value)
        }

    @Test
    fun `a camera error that keeps coming back is reported after the retries`() =
        runTest {
            val viewModel = viewModel()
            var shots = 0
            val alwaysFails: (String) -> Unit = { path ->
                shots++
                viewModel.onCaptureFailed(
                    path,
                    code = ImageCapture.ERROR_CAMERA_CLOSED,
                    cause = "CameraAccessException",
                )
            }

            viewModel.capture(alwaysFails)
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)
            repeat(CameraViewModel.MAX_RETRIES) {
                viewModel.retryWith(alwaysFails)
                advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)
            }

            assertEquals(1 + CameraViewModel.MAX_RETRIES, shots)
            assertNull(viewModel.retryPath.value)
            assertEquals(
                ImportState.Failed(
                    cameraErrorCode = ImageCapture.ERROR_CAMERA_CLOSED,
                    cameraErrorCause = "CameraAccessException",
                ),
                viewModel.state.value,
            )
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `retries start again from zero at the next shutter press`() =
        runTest {
            val viewModel = viewModel()
            val alwaysFails: (String) -> Unit = { path ->
                viewModel.onCaptureFailed(path, code = ImageCapture.ERROR_CAMERA_CLOSED)
            }
            viewModel.capture(alwaysFails)
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)
            repeat(CameraViewModel.MAX_RETRIES) {
                viewModel.retryWith(alwaysFails)
                advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)
            }
            viewModel.handled()

            viewModel.capture(alwaysFails)
            advanceTimeBy(CameraViewModel.RETRY_DELAY_MS + 1)

            assertNotNull(viewModel.retryPath.value)
        }

    @Test
    fun `a photo that cannot be saved is reported and the capture is removed`() =
        runTest {
            val repository = FakeReceiptRepository().apply { importResult = { error("disk full") } }
            val viewModel = viewModel(repository)

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Failed(), viewModel.state.value)
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `no space for the capture is reported, not a crash`() =
        runTest {
            captures.failCreate = true
            val viewModel = viewModel()
            var called = false

            viewModel.capture { called = true }

            assertEquals(ImportState.Failed(), viewModel.state.value)
            assertEquals(false, called)
        }

    @Test
    fun `a second shutter press while saving is ignored`() =
        runTest {
            val viewModel = viewModel()
            var shots = 0

            viewModel.capture { shots++ }
            viewModel.capture { shots++ }

            assertEquals(1, shots)
        }

    @Test
    fun `a shutter press before the camera is ready is reported, not stuck`() =
        runTest {
            val viewModel = viewModel()

            // What the screen does when the camera refuses to take the picture right away.
            viewModel.capture { viewModel.onCaptureFailed(it, code = CAMERA_NOT_READY) }

            assertEquals(
                ImportState.Failed(cameraErrorCode = CAMERA_NOT_READY, cameraErrorCause = null),
                viewModel.state.value,
            )
            assertEquals(listOf("/cache/capture-0.jpg"), captures.deleted)
        }

    @Test
    fun `after a failure a new photo can be taken`() =
        runTest {
            val viewModel = viewModel()
            viewModel.capture { viewModel.onCaptureFailed(it, code = CAMERA_NOT_READY) }
            viewModel.handled()

            viewModel.capture { viewModel.onCaptureSaved(it) }

            assertEquals(ImportState.Imported(1), viewModel.state.value)
        }

    @Test
    fun `a photo picked from the gallery is saved whole as a new receipt`() =
        runTest {
            val repository = FakeReceiptRepository()
            val viewModel = viewModel(repository)
            viewModel.onPreviewSized(1000, 2000)

            viewModel.importFromGallery("content://picker/1")

            assertEquals(ImportState.Imported(1), viewModel.state.value)
            val receipt = repository.receipts.value.single()
            assertEquals("content://picker/1", receipt.photoUri)
            assertEquals(PhotoFrame.NONE, receipt.photoFrame)
        }

    @Test
    fun `a photo picked for a long receipt is added to it, whole`() =
        runTest {
            val repository = FakeReceiptRepository(listOf(FakeReceiptRepository.receipt(5)))
            val viewModel = CameraViewModel(repository, captures, pieceOf = 5, fileUriOf = { "file://$it" })

            viewModel.importFromGallery("content://picker/1")

            assertEquals(ImportState.Imported(5), viewModel.state.value)
            val piece =
                repository.receipts.value
                    .single()
                    .morePieces
                    .single()
            assertEquals("content://picker/1", piece.photoUri)
            assertEquals(PhotoFrame.NONE, piece.frame)
        }

    @Test
    fun `a gallery photo that cannot be saved is reported, not a crash`() =
        runTest {
            listOf<() -> Long?>({ null }, { error("disk full") }).forEach { failure ->
                val viewModel = viewModel(FakeReceiptRepository().apply { importResult = failure })

                viewModel.importFromGallery("content://picker/1")

                assertEquals(ImportState.Failed(), viewModel.state.value)
            }
        }
}
