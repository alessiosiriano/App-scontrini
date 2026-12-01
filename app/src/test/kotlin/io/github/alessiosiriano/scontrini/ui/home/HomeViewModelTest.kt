package io.github.alessiosiriano.scontrini.ui.home

import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.testing.MainDispatcherRule
import io.github.alessiosiriano.scontrini.ui.common.ImportState
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import kotlin.test.Test
import kotlin.test.assertEquals

class HomeViewModelTest {
    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    @Test
    fun `importing a photo opens the new receipt`() =
        runTest {
            val repository = FakeReceiptRepository()
            val viewModel = HomeViewModel(repository)

            viewModel.importPhoto("content://picker/1")

            assertEquals(ImportState.Imported(1), viewModel.importState.value)
            assertEquals(
                "content://picker/1",
                repository.receipts.value
                    .single()
                    .photoUri,
            )
        }

    @Test
    fun `a photo that cannot be saved is reported`() =
        runTest {
            val repository = FakeReceiptRepository().apply { importResult = { null } }
            val viewModel = HomeViewModel(repository)

            viewModel.importPhoto("content://picker/1")

            assertEquals(ImportState.Failed(), viewModel.importState.value)
        }

    @Test
    fun `a storage error while saving is reported, not a crash`() =
        runTest {
            val repository = FakeReceiptRepository().apply { importResult = { error("disk full") } }
            val viewModel = HomeViewModel(repository)

            viewModel.importPhoto("content://picker/1")

            assertEquals(ImportState.Failed(), viewModel.importState.value)
        }

    @Test
    fun `the screen resets the import once handled`() =
        runTest {
            val viewModel = HomeViewModel(FakeReceiptRepository())
            viewModel.importPhoto("content://picker/1")

            viewModel.importHandled()

            assertEquals(ImportState.Idle, viewModel.importState.value)
        }
}
