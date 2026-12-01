package io.github.alessiosiriano.scontrini.ui.correction

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.category.CategoryRepository
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRule
import io.github.alessiosiriano.scontrini.domain.category.CorrectionRuleRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.text.Normalizer

/** "Gestione correzioni" (scelta C1): the learned corrections, which the user can search, change and forget. */
class CorrectionRulesViewModel(
    private val repository: CorrectionRuleRepository,
    categoryRepository: CategoryRepository,
) : ViewModel() {
    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    /** The corrections matching the search, the most recent first; null while loading. */
    val rules: StateFlow<List<CorrectionRule>?> =
        combine(repository.observeRules(), _query) { rules, query -> rules.matching(query) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val categories: StateFlow<List<Category>> =
        categoryRepository.observeCategories().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _saveFailed = MutableStateFlow(false)
    val saveFailed: StateFlow<Boolean> = _saveFailed.asStateFlow()

    private val lock = Mutex()

    fun search(query: String) {
        _query.value = query
    }

    fun update(
        printed: String,
        name: String?,
        categoryId: Long?,
    ) = write { repository.update(printed, name, categoryId) }

    fun forget(printed: String) = write { repository.forget(printed) }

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
 * The corrections whose printed text, name, category or store contain [query], ignoring case and accents. A blank
 * query keeps them all.
 */
internal fun List<CorrectionRule>.matching(query: String): List<CorrectionRule> {
    val wanted = query.searchable()
    if (wanted.isEmpty()) return this
    return filter { rule ->
        (listOfNotNull(rule.printed, rule.name, rule.category?.name) + rule.stores.filterNotNull())
            .any { it.searchable().contains(wanted) }
    }
}

private val ACCENTS = Regex("\\p{Mn}+")

private fun String.searchable(): String =
    Normalizer
        .normalize(trim(), Normalizer.Form.NFD)
        .replace(ACCENTS, "")
        .lowercase()
