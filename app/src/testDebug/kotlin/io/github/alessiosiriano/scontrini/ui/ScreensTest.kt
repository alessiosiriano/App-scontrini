package io.github.alessiosiriano.scontrini.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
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
import io.github.alessiosiriano.scontrini.ui.receipt.StoreCategoryField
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
import kotlin.test.assertEquals

/** The main screens are really drawn, in both themes, and lead where they say. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35, 36], qualifiers = "it-w411dp-h891dp")
class ScreensTest {
    @get:Rule
    val compose = createComposeRule()

    private val fruit = Category(1, "Frutta", 0, CategoryStyle("🍎", 0x3B8E3F))

    private fun show(
        dark: Boolean = false,
        content: @Composable () -> Unit,
    ) = compose.setContent { ScontriniTheme(darkTheme = dark, content = content) }

    @Test
    fun `home lists the receipts and its menu opens the other screens`() {
        val opened = mutableListOf<HomeSection>()
        showHome(photosOverLimit = true, onOpenSection = { opened += it })

        compose.onNodeWithText("Lidl").assertIsDisplayed()
        compose.onNodeWithText("Dicembre 2026").assertIsDisplayed()
        compose.onNodeWithText("Da controllare").assertIsDisplayed()
        compose.onNodeWithContentDescription("Aggiungi scontrino").assertIsDisplayed()
        compose.onNodeWithContentDescription("Menù: le foto occupano molto spazio").performClick()
        compose.onNodeWithText("Statistiche").assertIsDisplayed()
        compose.onNodeWithText("Backup e ripristino").performClick()
        compose.waitForIdle()

        assertEquals(listOf(HomeSection.BACKUP), opened)
    }

    @Test
    fun `without a warning the menu button has no dot`() {
        showHome(photosOverLimit = false, onOpenSection = {})

        compose.onNodeWithContentDescription("Menù").assertIsDisplayed()
    }

    @Test
    fun `a receipt shows its products and keeps rare actions in the menu`() {
        var deleted = 0
        show(dark = true) {
            ReceiptContent(
                state = ReceiptUiState.Loaded(receipt()),
                snackbarHostState = SnackbarHostState(),
                onBack = {},
                photo = PhotoCallbacks({}, {}, {}, onDeleteReceipt = { deleted++ }),
                actions = CorrectionActions.NONE,
            )
        }

        compose.onNodeWithText("Mele").assertIsDisplayed()
        compose.onNodeWithText("Frutta").assertIsDisplayed()
        compose.onNodeWithText("Da assegnare").assertIsDisplayed()
        compose.onNodeWithText("Segna come controllato").assertIsDisplayed()
        // The next part of a long receipt is added from under the photo, not from the menu.
        compose.onNodeWithText("Aggiungi foto").performScrollTo().assertIsDisplayed()
        compose.onNodeWithContentDescription("Altre azioni").performClick()
        compose.onNodeWithText("Elimina scontrino").performClick()
        assertEquals(0, deleted)
        compose.onNodeWithText("Elimina").performClick()
        compose.waitForIdle()

        assertEquals(1, deleted)
    }

    @Test
    fun `rows that may be there twice are taken away only when the user says so`() {
        var removed = 0
        val doubtful = receipt().let { it.copy(details = it.details?.copy(sumWithoutRepeats = EuroAmount(200))) }
        show {
            ReceiptContent(
                state = ReceiptUiState.Loaded(doubtful),
                snackbarHostState = SnackbarHostState(),
                onBack = {},
                photo = PhotoCallbacks({}, {}, {}, {}),
                actions = CorrectionActions({}, {}, {}, {}, onRemoveRepeats = { removed++ }),
            )
        }

        compose.onNodeWithText("Segna come controllato").assertIsDisplayed()
        compose.onNodeWithText("Togli le righe ripetute").performClick()
        assertEquals(0, removed)
        compose.onNodeWithText("Togli").performClick()
        compose.waitForIdle()

        assertEquals(1, removed)
    }

    @Test
    fun `the category of a store is chosen and taken away`() {
        val selected = mutableStateOf<Long?>(1)
        show { Column { StoreCategoryField(listOf(fruit), selected.value) { selected.value = it } } }

        compose.onNodeWithText("Categoria del negozio: Frutta").performClick()
        compose.onNodeWithText("Nessuna").performClick()
        assertEquals(null, selected.value)

        compose.onNodeWithText("Categoria del negozio: Nessuna").performClick()
        compose.onNodeWithText("Frutta").performClick()
        assertEquals(1L, selected.value)
    }

    @Test
    fun `temporary, a bare dialog with a text field`() {
        show { AlertDialog({}, { Text("ok") }, text = { OutlinedTextField("a", {}) }) }
        compose.onNodeWithText("ok").assertIsDisplayed()
    }

    @Test
    fun `a new category gets the emoji and the colour chosen`() {
        val repository = FakeCategories(listOf(fruit))
        val viewModel = CategoriesViewModel(repository)
        show { CategoriesScreen(viewModel, onBack = {}) }

        compose.onNodeWithText("Aggiungi categoria").performClick()
        compose.onNodeWithText("Nome").performTextInput("Bimbi")
        compose.onNodeWithText("Cambia emoji").performClick()
        compose.onNodeWithText("Usa la tastiera delle emoji").performTextInput("🧸")
        compose.onNodeWithContentDescription("Viola").performClick()
        compose.onNodeWithText("Altro colore").performScrollTo().performClick()
        compose.onNodeWithText("Usa questo colore").performScrollTo().performClick()
        compose.onNodeWithText("Salva").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals("Bimbi" to CategoryStyle("🧸", 0x8A5BB5), repository.added.single())
    }

    @Test
    fun `an existing category opens with its look and can be left unchanged`() {
        val repository = FakeCategories(listOf(fruit))
        val viewModel = CategoriesViewModel(repository)
        show(dark = true) { CategoriesScreen(viewModel, onBack = {}) }

        compose.onNodeWithText("Frutta").performClick()
        compose.onNodeWithText("Elimina").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("Salva").performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(listOf(fruit), repository.categories.value)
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
