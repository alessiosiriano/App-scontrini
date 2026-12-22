package io.github.alessiosiriano.scontrini.ui.category

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.category.CategoryStyle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The list of categories, which the user can add to, change, reorder and delete from (scelta A3). */
class CategoriesViewModel(
    private val repository: CategoryRepository,
) : ViewModel() {
    /** Null while loading. */
    val categories: StateFlow<List<Category>?> =
        repository.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private val lock = Mutex()

    fun add(
        name: String,
        style: CategoryStyle,
    ) = write { repository.add(name, style) }

    fun update(
        id: Long,
        name: String,
        style: CategoryStyle,
    ) = write { repository.update(id, name, style) }

    fun moveUp(id: Long) = write { repository.move(id, -1) }

    fun moveDown(id: Long) = write { repository.move(id, 1) }

    fun delete(
        id: Long,
        moveTo: Long,
    ) = write { repository.delete(id, moveTo) }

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
