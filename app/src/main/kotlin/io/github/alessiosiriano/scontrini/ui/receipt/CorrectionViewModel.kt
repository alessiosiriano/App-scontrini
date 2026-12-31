package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.core.EuroAmount
import io.github.alessiosiriano.scontrini.core.receipt.ParsedItem
import io.github.alessiosiriano.scontrini.core.receipt.Quantity
import io.github.alessiosiriano.scontrini.core.receipt.storeKey
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.category.StoreCategoryRepository
import io.github.alessiosiriano.scontrini.domain.receipt.CategorySource
import io.github.alessiosiriano.scontrini.domain.receipt.CorrectionRepository
import io.github.alessiosiriano.scontrini.domain.receipt.ItemEdit
import io.github.alessiosiriano.scontrini.domain.receipt.LearnedCorrection
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptLine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate

/**
 * The user's corrections to one receipt (scelta E1). Changing a product's name or category is also remembered for the
 * same product on other receipts (C1, D1); prices, quantities and discounts only concern this receipt.
 */
class CorrectionViewModel(
    private val id: Long,
    private val corrections: CorrectionRepository,
    categories: CategoryRepository,
    private val storeCategoryRepository: StoreCategoryRepository,
) : ViewModel() {
    val categories: StateFlow<List<Category>> =
        categories.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The category of each whole store, by the core `storeKey`. */
    val storeCategories: StateFlow<Map<String, Long>> =
        storeCategoryRepository.observe().stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    private val _saveFailed = MutableStateFlow(false)

    /** True after a correction could not be written; call [saveFailedShown] once the message is displayed. */
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    /** Corrections are written one after the other, in the order the user made them. */
    private val lock = Mutex()

    /** Saves [draft] over [line] at [position], or adds it at the end when [line] is null. */
    fun saveItem(
        position: Int?,
        line: ReceiptLine?,
        draft: ItemDraft,
    ) {
        val (edit, learn) = draft.correctionOf(line) ?: return
        write { corrections.saveItem(id, position, edit, learn) }
    }

    fun deleteItem(position: Int) = write { corrections.deleteItem(id, position) }

    fun saveHeader(edit: HeaderEdit) =
        write {
            corrections.saveHeader(id, edit.store, edit.date, edit.total)
            if (edit.store != null && edit.storeCategory != null) {
                storeCategoryRepository.set(edit.store, edit.storeCategory.categoryId)
            }
        }

    fun setChecked(checked: Boolean) = write { corrections.setChecked(id, checked) }

    fun removeRepeats() = write { corrections.removeRepeats(id) }

    /** Before reading the text again: the corrected items are replaced by the new reading. */
    fun resetItems(then: () -> Unit) =
        write {
            corrections.resetItems(id)
            then()
        }

    fun saveFailedShown() {
        _saveFailed.value = false
    }

    @Suppress("TooGenericExceptionCaught") // A full phone must show a message, never crash.
    private fun write(block: suspend () -> Unit) {
        viewModelScope.launch {
            lock.withLock {
                try {
                    block()
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    _saveFailed.value = true
                }
            }
        }
    }
}

/**
 * What to save for [line] (null for a new item) and what to remember for the product. A name or category the user
 * changed belongs to this line from now on and is learned; what the user left alone keeps following the learned
 * corrections. Null when there is nothing to name the item by.
 */
internal fun ItemDraft.correctionOf(line: ReceiptLine?): Pair<ItemEdit, LearnedCorrection?>? {
    val typed = name.trim()
    val printed = line?.item?.description ?: typed
    if (printed.isEmpty()) return null
    // Typing the printed text back over a suggested name rejects the suggestion: it is kept and learned as the name.
    val rejectsSuggestion = line?.nameSuggested == true && typed == printed
    val newName = typed.takeIf { it.isNotEmpty() && (it != printed || rejectsSuggestion) && it != line?.name }
    val newCategory = categoryId?.takeIf { it != line?.category?.id }
    val keptCategory = line?.category?.id?.takeIf { line.categorySource == CategorySource.OWN }
    val edit =
        ItemEdit(
            item = toItem(printed, line?.item?.quantity),
            name = newName ?: line?.ownName,
            categoryId = newCategory ?: keptCategory,
        )
    // A new item has nothing printed to recognise it by on other receipts, except its category.
    val learn = LearnedCorrection(name = newName?.takeIf { line != null }, categoryId = newCategory)
    return edit to learn.takeIf { it.name != null || it.categoryId != null }
}

/** What the user typed in the form with store, date and total; null fields go back to what was read. */
data class HeaderEdit(
    val store: String?,
    val date: LocalDate?,
    val total: EuroAmount?,
    /** Set when the user chose a category for the whole store, or took it away. */
    val storeCategory: StoreCategoryEdit? = null,
)

/** The new category of a store; null for none. */
data class StoreCategoryEdit(
    val categoryId: Long?,
)

/**
 * The category of the store called [name] in the form. A name only made longer or shorter ("Pachino" to "Frutteria
 * Pachino") is the same store and keeps the category it had as [previous].
 */
internal fun categoryOfStore(
    name: String,
    previous: String?,
    storeCategories: Map<String, Long>,
): Long? {
    val key = storeKey(name)
    val old = previous?.let(::storeKey)?.takeIf { key.isNotEmpty() && (it in key || key in it) }
    return storeCategories[key] ?: old?.let(storeCategories::get)
}

/** What the user typed in the item form, already checked by the form. */
data class ItemDraft(
    val name: String,
    val price: EuroAmount?,
    /** Zero or negative. */
    val discount: EuroAmount,
    val pieces: Int?,
    val categoryId: Long?,
) {
    /**
     * The item with the typed price. With more than one piece the unit price is the price divided by the pieces;
     * a weighed item keeps its weight, which the form does not change.
     */
    fun toItem(
        printedText: String,
        previous: Quantity?,
    ): ParsedItem {
        val price = price
        val quantity =
            when {
                pieces != null && pieces > 1 && price != null -> {
                    Quantity.Pieces(pieces, EuroAmount(price.cents / pieces))
                }

                previous is Quantity.Weight -> {
                    previous
                }

                else -> {
                    null
                }
            }
        return ParsedItem(
            description = printedText,
            price = price,
            quantity = quantity,
            discounts = listOf(discount).filter { it.cents != 0L },
        )
    }
}
