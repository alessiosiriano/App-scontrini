package io.github.alessiosiriano.scontrini.ui.statistics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.core.statistics.Product
import io.github.alessiosiriano.scontrini.core.statistics.productKeyOf
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.receipt.CorrectionRepository
import io.github.alessiosiriano.scontrini.domain.receipt.LearnedCorrection
import io.github.alessiosiriano.scontrini.domain.receipt.ProductLine
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** A product opened from the statistics, as the correction form shows it. */
data class ProductEdit(
    val product: Product,
    /** Category of the most recent purchase; null: "Da assegnare". */
    val categoryId: Long?,
    /** Every line, on every receipt, counted under this product. */
    val lines: List<ProductLine>,
    /** Some lines are in another category than [categoryId]: choosing [categoryId] again moves them too. */
    val mixedCategories: Boolean = false,
)

/**
 * Name and category of a product corrected from the statistics (scelta B1, v0.11.0), without looking for a receipt
 * where it appears. The change is the same as a correction on a receipt: it applies to every receipt, old and new.
 */
class ProductCorrectionViewModel(
    private val receipts: ReceiptRepository,
    private val corrections: CorrectionRepository,
    categoryRepository: CategoryRepository,
) : ViewModel() {
    val categories: StateFlow<List<Category>> =
        categoryRepository.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _editing = MutableStateFlow<ProductEdit?>(null)

    /** The product whose form is open, or null. */
    val editing: StateFlow<ProductEdit?> = _editing.asStateFlow()

    private val _saveFailed = MutableStateFlow(false)

    /** True after a correction could not be written; call [saveFailedShown] once the message is displayed. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    fun open(product: Product) {
        viewModelScope.launch { _editing.value = receipts.observeReceipts().first().productEdit(product) }
    }

    fun dismiss() {
        _editing.value = null
    }

    /**
     * Saves what the user typed. [onRenamed] gets the product under its new name, so that the open page can follow
     * it; it is not called when only the category changed.
     */
    @Suppress("TooGenericExceptionCaught") // A full phone must show a message, never crash.
    fun save(
        name: String,
        categoryId: Long?,
        onRenamed: (Product) -> Unit,
    ) {
        val edit = _editing.value ?: return
        _editing.value = null
        val learn = edit.correctionOf(name, categoryId) ?: return
        viewModelScope.launch {
            try {
                corrections.saveProduct(edit.lines, learn)
                learn.name?.let { onRenamed(Product(productKeyOf(it), it)) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                _saveFailed.value = true
            }
        }
    }

    fun saveFailedShown() {
        _saveFailed.value = false
    }
}

/** What changed in the form; null when nothing did. A blank name keeps the current one. */
internal fun ProductEdit.correctionOf(
    typedName: String,
    categoryId: Long?,
): LearnedCorrection? {
    val name = typedName.trim().takeIf { it.isNotEmpty() && it != product.name }
    val category = categoryId?.takeIf { it != this.categoryId || mixedCategories }
    return LearnedCorrection(name, category).takeIf { name != null || category != null }
}

/**
 * Where [product] appears: the lines whose shown name gives its key, as the statistics count them. Receipts come
 * most recent first, so the first line found is the latest purchase.
 */
internal fun List<Receipt>.productEdit(product: Product): ProductEdit? {
    val found =
        flatMap { receipt ->
            receipt.details
                ?.lines
                .orEmpty()
                .withIndex()
                .filter { productKeyOf(it.value.name) == product.key }
                .map { receipt.id to it }
        }
    val latest = found.firstOrNull()?.second?.value ?: return null
    return ProductEdit(
        product = product,
        categoryId = latest.category?.id,
        lines = found.map { (receiptId, line) -> ProductLine(receiptId, line.index, line.value.item.description) },
        mixedCategories =
            found
                .map {
                    it.second.value.category
                        ?.id
                }.distinct()
                .size > 1,
    )
}
