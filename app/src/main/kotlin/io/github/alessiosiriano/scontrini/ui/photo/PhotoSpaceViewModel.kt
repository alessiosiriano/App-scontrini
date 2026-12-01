package io.github.alessiosiriano.scontrini.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Space used by photos, the months after which they may be reduced, and the reduction itself. */
class PhotoSpaceViewModel(
    private val repository: PhotoSpaceRepository,
) : ViewModel() {
    val archiveMonths: StateFlow<Int> = repository.archiveMonths

    private val _space = MutableStateFlow<PhotoSpace?>(null)

    /** Null until measured. */
    val space: StateFlow<PhotoSpace?> = _space.asStateFlow()

    private val _reducing = MutableStateFlow(false)
    val reducing: StateFlow<Boolean> = _reducing.asStateFlow()

    /** How many photos the last reduction made smaller, until [reducedShown]. */
    private val _reduced = MutableStateFlow<Int?>(null)
    val reduced: StateFlow<Int?> = _reduced.asStateFlow()

    // Declared before init, or its initial null would replace the job that init starts.
    private var measuring: Job? = null

    init {
        refresh()
    }

    /** Measures again; a measurement still running is dropped, so an older one never shows over a newer one. */
    fun refresh() {
        measuring?.cancel()
        measuring = viewModelScope.launch { _space.value = measure() }
    }

    fun setArchiveMonths(months: Int) {
        repository.setArchiveMonths(months)
        refresh()
    }

    @Suppress("TooGenericExceptionCaught") // A failure leaves the photos as they were; it must not crash.
    fun reduceNow() {
        if (_reducing.value) return
        _reducing.value = true
        viewModelScope.launch {
            try {
                _reduced.value =
                    try {
                        repository.reduceDue()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        0
                    }
                refresh()
            } finally {
                _reducing.value = false
            }
        }
    }

    fun reducedShown() {
        _reduced.value = null
    }

    @Suppress("TooGenericExceptionCaught") // Not knowing the space is not worth a crash.
    private suspend fun measure(): PhotoSpace? =
        try {
            repository.status()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
}
