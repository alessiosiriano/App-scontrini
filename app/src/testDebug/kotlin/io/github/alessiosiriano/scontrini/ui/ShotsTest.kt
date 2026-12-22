package io.github.alessiosiriano.scontrini.ui

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.printToString
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.ParsedReceipt
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.testing.FakeReceiptRepository
import io.github.alessiosiriano.scontrini.ui.category.CategoriesScreen
import io.github.alessiosiriano.scontrini.ui.category.CategoriesViewModel
import io.github.alessiosiriano.scontrini.ui.home.HomeScreen
import io.github.alessiosiriano.scontrini.ui.home.HomeSection
import io.github.alessiosiriano.scontrini.ui.home.HomeViewModel
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceViewModel
import io.github.alessiosiriano.scontrini.ui.receipt.CorrectionActions
import io.github.alessiosiriano.scontrini.ui.receipt.PhotoCallbacks
import io.github.alessiosiriano.scontrini.ui.receipt.ReceiptContent
import io.github.alessiosiriano.scontrini.ui.receipt.ReceiptUiState
import io.github.alessiosiriano.scontrini.ui.theme.ScontriniTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/** The main screens are really drawn, in both themes, and lead where they say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "it-w411dp-h891dp-xhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class ShotsTest {
    @get:Rule
    val compose = createComposeRule()

    private val fruit = Category(1, "Frutta", 0, CategoryStyle("🍎", 0x3B8E3F))

    private fun show(
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) = compose.setContent { ScontriniTheme(darkTheme = dark, content = content) }

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.onAllNodes(androidx.compose.ui.test.isRoot()).let { roots ->
            val n = roots.fetchSemanticsNodes().size
            for (i in 0 until n) {
                val view = roots[i].fetchSemanticsNode().root as androidx.compose.ui.platform.ViewRootForTest
                val v = view.view
                val bmp = android.graphics.Bitmap.createBitmap(v.width, v.height, android.graphics.Bitmap.Config.ARGB_8888)
                v.draw(android.graphics.Canvas(bmp))
                val out = java.io.ByteArrayOutputStream()
                bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 70, out)
                java.util.Base64.getEncoder().encodeToString(out.toByteArray()).chunked(4000).forEach { println("SHOT $name-$i $it") }
            }
        }
    }

    @Test
    fun home() {
        showHome(true) {}
        shot("home")
        println("TREE " + compose.onAllNodes(androidx.compose.ui.test.isRoot())[0].printToString().replace("\n", "\nTREE "))
        compose.onNodeWithContentDescription("Menù: le foto occupano molto spazio").performClick()
        shot("drawer")
    }

    private fun rec(dark: Boolean) {
        show(dark) {
            ReceiptContent(ReceiptUiState.Loaded(receipt()), SnackbarHostState(), {}, PhotoCallbacks({}, {}, {}, {}), CorrectionActions.NONE)
        }
    }

    @Test
    fun receiptLight() {
        rec(false)
        shot("receipt-light")
        compose.onNodeWithContentDescription("Altre azioni").performClick()
        shot("receipt-menu")
    }

    @Test
    fun receiptDark() {
        rec(true)
        shot("receipt-dark")
    }

    @Test
    fun categories() {
        val all =
            io.github.alessiosiriano.scontrini.core.category.DefaultCategory.entries
                .mapIndexed { i, c -> Category(i + 1L, c.key, i, CategoryStyle.of(c)) }
        val viewModel = CategoriesViewModel(FakeCategories(all))
        show { CategoriesScreen(viewModel, onBack = {}) }
        shot("categories")
        compose.onNodeWithText("fish").performClick()
        shot("editor")
        compose.onNodeWithText("Altro colore").performScrollTo().performClick()
        shot("color")
        compose.onNodeWithContentDescription("Indietro").performClick()
        compose.onNodeWithText("Cambia emoji").performClick()
        shot("emoji")
    }

    @Test
    fun camera() {
        val storage =
            object : io.github.alessiosiriano.scontrini.domain.receipt.CaptureStorage {
                override suspend fun newCaptureFile() = "x"

                override suspend fun delete(path: String) = Unit

                override suspend fun shownSize(path: String) = null

                override suspend fun deleteLeftovers(nowEpochMs: Long) = Unit
            }
        val vm = io.github.alessiosiriano.scontrini.ui.camera.CameraViewModel(FakeReceiptRepository(), storage)
        show { io.github.alessiosiriano.scontrini.ui.camera.CameraScreen(vm, io.github.alessiosiriano.scontrini.R.string.camera_title, {}, {}) }
        shot("camera")
    }

    private fun showHome(
        photosOverLimit: Boolean,
        onOpenSection: (HomeSection) -> Unit,
    ) {
        val viewModel = HomeViewModel(FakeReceiptRepository(listOf(receipt())), Dispatchers.Unconfined)
        val space = PhotoSpaceViewModel(FakeSpace(photosOverLimit))
        show { HomeScreen(viewModel, space, "0.13.0", onAdd = {}, onOpenReceipt = {}, onOpenSection = onOpenSection) }
        compose.waitForIdle()
    }

    private fun receipt(): Receipt {
        val apples = ParsedItem("MELE", EuroAmount(200))
        val bag = ParsedItem("BORSA", EuroAmount(100))
        return Receipt(
            id = 1,
            createdAt = Instant.parse("2026-12-21T10:00:00Z"),
            photoUri = null,
            reading = ReceiptReading.Read(listOf("LIDL")),
            details =
                ReceiptDetails(
                    // The sum does not match: "Da controllare".
                    content =
                        ParsedReceipt("Lidl", LocalDate.of(2026, 12, 20), null, EuroAmount(500), listOf(apples, bag)),
                    lines =
                        listOf(
                            ReceiptLine(apples, "Mele", fruit, CategorySource.OWN),
                            ReceiptLine(bag, "Borsa", null, null),
                        ),
                    itemsEdited = false,
                    checked = false,
                ),
        )
    }

    private class FakeSpace(
        private val overLimit: Boolean,
    ) : PhotoSpaceRepository {
        override val archiveMonths = MutableStateFlow(PhotoSpaceRepository.ARCHIVE_MONTHS_CHOICES.first())
        override val warningMb = MutableStateFlow(PhotoSpaceRepository.DEFAULT_WARNING_MB)
        override val reducing = MutableStateFlow(false)

        override fun setArchiveMonths(months: Int) = Unit

        override fun setWarningMb(megabytes: Int) = Unit

        override suspend fun status() = PhotoSpace(118_000_000, reducible = 0, overLimit = overLimit)

        override suspend fun reduceDue() = 0

        override suspend fun reduceInOrder() = 0

        override suspend fun reduceReceipts(ids: Set<Long>) = 0
    }

    private class FakeCategories(
        initial: List<Category>,
    ) : CategoryRepository {
        val categories = MutableStateFlow(initial)
        val added = mutableListOf<Pair<String, CategoryStyle>>()

        override fun observeCategories(): Flow<List<Category>> = categories

        override suspend fun add(
            name: String,
            style: CategoryStyle,
        ) {
            added += name to style
        }

        override suspend fun update(
            id: Long,
            name: String,
            style: CategoryStyle,
        ) {
            categories.value =
                categories.value.map { if (it.id == id) it.copy(name = name, style = style) else it }
        }

        override suspend fun move(
            id: Long,
            offset: Int,
        ) = Unit

        override suspend fun delete(
            id: Long,
            moveTo: Long,
        ) = Unit

        override suspend fun relinkDefaults() = Unit
    }
}
