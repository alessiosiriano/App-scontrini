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
        override val warningMb = MutableStateFlow(PhotoSpaceRepository.DEFAULT_WARNING_MB)
        override val reducing = MutableStateFlow(false)
        val reducedReceipts = mutableListOf<Set<Long>>()

        override fun setArchiveMonths(months: Int) = Unit

        override fun setWarningMb(megabytes: Int) = Unit

        override suspend fun reduceInOrder() = 0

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
    fun `deletes the photos of read receipts and keeps the others whole`() =
        runTest {
            val read = QuickChoiceTest.receipt(1, "Lidl")
            val pending = FakeReceiptRepository.receipt(2)
            val repository = FakeReceiptRepository(listOf(read, pending, QuickChoiceTest.receipt(3, "Coop")))
            val viewModel = ManageReceiptsViewModel(repository, photos)
            viewModel.toggle(1)
            viewModel.toggle(2)

            viewModel.deletePhotosOfSelected()

            assertEquals(ManageOutcome.PhotosDeleted(receipts = 1, skipped = 1), viewModel.outcome.value)
            assertEquals(listOf(false, true, true), repository.receipts.value.map { it.hasPhoto })
            assertEquals(3, repository.receipts.value.size)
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
