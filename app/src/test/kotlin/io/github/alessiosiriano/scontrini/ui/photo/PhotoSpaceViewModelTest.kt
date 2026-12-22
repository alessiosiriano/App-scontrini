package io.github.alessiosiriano.scontrini.ui.photo

import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import io.github.alessiosiriano.scontrini.domain.photo.exceedsWarning
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class PhotoSpaceViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    /** Two old photos are due after 3 months, one after 6, none after 12. */
    private class FakePhotoSpace : PhotoSpaceRepository {
        override val archiveMonths = MutableStateFlow(PhotoSpaceRepository.DEFAULT_ARCHIVE_MONTHS)
        override val warningMb = MutableStateFlow(PhotoSpaceRepository.DEFAULT_WARNING_MB)
        override val reducing = MutableStateFlow(false)
        var reduced = 0
        var usedBytes = 1_000L
        var failReduce = false
        private val dueByMonths = mapOf(3 to 2, 6 to 1, 12 to 0)

        override fun setArchiveMonths(months: Int) {
            archiveMonths.value = months
        }

        override fun setWarningMb(megabytes: Int) {
            warningMb.value = megabytes
        }

        override suspend fun status() =
            PhotoSpace(usedBytes, reducible = due(), overLimit = exceedsWarning(usedBytes, warningMb.value))

        override suspend fun reduceInOrder(): Int {
            usedBytes = 1_000L
            return 5
        }

        override suspend fun reduceDue(): Int {
            if (failReduce) error("disk full")
            return due().also { reduced += it }
        }

        override suspend fun reduceReceipts(ids: Set<Long>) = 0

        private fun due() = (dueByMonths.getValue(archiveMonths.value) - reduced).coerceAtLeast(0)
    }

    @Test
    fun `starts at 12 months with nothing to reduce`() =
        runTest {
            val viewModel = PhotoSpaceViewModel(FakePhotoSpace())

            assertEquals(12, viewModel.archiveMonths.value)
            assertEquals(PhotoSpace(1_000L, 0), viewModel.space.value)
        }

    @Test
    fun `a shorter period counts the photos that become due`() =
        runTest {
            val viewModel = PhotoSpaceViewModel(FakePhotoSpace())

            viewModel.setArchiveMonths(3)

            assertEquals(3, viewModel.archiveMonths.value)
            assertEquals(2, viewModel.space.value?.reducible)
        }

    @Test
    fun `reducing reports how many photos and measures again`() =
        runTest {
            val viewModel = PhotoSpaceViewModel(FakePhotoSpace())
            viewModel.setArchiveMonths(6)

            viewModel.reduceNow()

            assertEquals(1, viewModel.reduced.value)
            assertEquals(0, viewModel.space.value?.reducible)
            assertFalse(viewModel.reducing.value)
            viewModel.reducedShown()
            assertNull(viewModel.reduced.value)
        }

    @Test
    fun `the warning follows the threshold and goes away once photos are reduced`() =
        runTest {
            val repository = FakePhotoSpace().apply { usedBytes = 250_000_000L }
            val viewModel = PhotoSpaceViewModel(repository)
            // 100 MB until the user chooses.
            assertEquals(true, viewModel.space.value?.overLimit)

            viewModel.setWarningMb(300)
            assertEquals(false, viewModel.space.value?.overLimit)
            viewModel.setWarningMb(200)
            assertEquals(true, viewModel.space.value?.overLimit)

            viewModel.reduceInOrder()
            assertEquals(5, viewModel.reduced.value)
            assertEquals(false, viewModel.space.value?.overLimit)
        }

    @Test
    fun `nothing starts while another screen is reducing`() =
        runTest {
            val repository = FakePhotoSpace().apply { reducing.value = true }
            val viewModel = PhotoSpaceViewModel(repository)

            viewModel.reduceInOrder()

            assertNull(viewModel.reduced.value)
            // When the other one ends, the space is measured again.
            repository.usedBytes = 500L
            repository.reducing.value = false
            assertEquals(500L, viewModel.space.value?.usedBytes)
        }

    @Test
    fun `a failed reduction reports none and does not crash`() =
        runTest {
            val repository = FakePhotoSpace().apply { failReduce = true }
            val viewModel = PhotoSpaceViewModel(repository)
            viewModel.setArchiveMonths(3)

            viewModel.reduceNow()

            assertEquals(0, viewModel.reduced.value)
            assertEquals(2, viewModel.space.value?.reducible)
            assertFalse(viewModel.reducing.value)
        }
}
