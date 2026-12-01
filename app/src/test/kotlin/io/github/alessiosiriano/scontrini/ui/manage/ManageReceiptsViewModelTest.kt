package io.github.alessiosiriano.scontrini.ui.manage

import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class ManageReceiptsViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private class FakePhotoSpace : PhotoSpaceRepository {
        override val archiveMonths = MutableStateFlow(PhotoSpaceRepository.DEFAULT_ARCHIVE_MONTHS)
        val reducedReceipts = mutableListOf<Set<Long>>()

        override fun setArchiveMonths(months: Int) = Unit

        override suspend fun status() = PhotoSpace(usedBytes = 0L, reducible = 0)

        override suspend fun reduceDue() = 0

        override suspend fun reduceReceipts(ids: Set<Long>): Int {
            reducedReceipts += ids
            return ids.size
        }
    }

    private val receipts = FakeReceiptRepository((1L..3L).map { FakeReceiptRepository.receipt(it) })
    private val photos = FakePhotoSpace()

    @Test
    fun `deletes the chosen receipts only`() =
        runTest {
            val viewModel = ManageReceiptsViewModel(receipts, photos)
            viewModel.toggle(1)
            viewModel.toggle(3)

            viewModel.deleteSelected()

            assertEquals(listOf(2L), receipts.receipts.value.map { it.id })
            assertEquals(ManageOutcome.Deleted(2), viewModel.outcome.value)
            assertEquals(emptySet(), viewModel.selected.value)
        }

    @Test
    fun `reduces the photos of the chosen receipts`() =
        runTest {
            val viewModel = ManageReceiptsViewModel(receipts, photos)
            viewModel.selectAll()
            viewModel.toggle(2)

            viewModel.reducePhotosOfSelected()

            assertEquals(listOf(setOf(1L, 3L)), photos.reducedReceipts)
            assertEquals(ManageOutcome.Reduced(2), viewModel.outcome.value)
            assertEquals(3, receipts.receipts.value.size)
        }

    @Test
    fun `a failure is reported and nothing is lost`() =
        runTest {
            receipts.failWrites = true
            val viewModel = ManageReceiptsViewModel(receipts, photos)
            viewModel.toggle(1)

            viewModel.deleteSelected()

            assertEquals(ManageOutcome.Failed, viewModel.outcome.value)
            assertEquals(3, receipts.receipts.value.size)
            // Still chosen, to try again.
            assertEquals(setOf(1L), viewModel.selected.value)
        }
}
