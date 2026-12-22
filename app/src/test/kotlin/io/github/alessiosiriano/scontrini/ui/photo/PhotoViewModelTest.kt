package io.github.alessiosiriano.scontrini.ui.photo

import io.github.alessiosiriano.scontrini.domain.photo.PhotoGallery
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhotoViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val turned = PhotoFrame(quarterTurns = 1)
    private val receipts =
        FakeReceiptRepository(listOf(FakeReceiptRepository.receipt(1).copy(photoFrame = turned)))

    private fun viewModel(gallery: PhotoGallery) = PhotoViewModel(1, receipts, gallery, zone = { ZoneOffset.UTC })

    @Test
    fun `the photo goes to the gallery as it is shown`() =
        runTest {
            var saved: Triple<String, PhotoFrame, String>? = null
            val viewModel =
                viewModel { uri, frame, name ->
                    saved = Triple(uri, frame, name)
                    true
                }

            viewModel.saveToGallery()

            assertEquals(Triple("file:///photos/1", turned, "Scontrino 1970-01-01"), saved)
            assertEquals(GallerySave.SAVED, viewModel.gallerySave.value)
            viewModel.gallerySaveShown()
            assertNull(viewModel.gallerySave.value)
        }

    @Test
    fun `a gallery that refuses or fails is reported`() =
        runTest {
            val refused = viewModel { _, _, _ -> false }
            refused.saveToGallery()
            assertEquals(GallerySave.FAILED, refused.gallerySave.value)

            val broken = viewModel { _, _, _ -> error("no storage") }
            broken.saveToGallery()
            assertEquals(GallerySave.FAILED, broken.gallerySave.value)
        }
}
