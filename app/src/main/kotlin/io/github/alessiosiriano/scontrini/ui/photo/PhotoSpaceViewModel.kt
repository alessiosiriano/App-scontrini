package io.github.alessiosiriano.scontrini.ui.photo

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Space used by photos, the months after which they may be reduced, and the reduction itself. */
class PhotoSpaceViewModel(
    private val repository: PhotoSpaceRepository,
) : ViewModel() {
    val archiveMonths: StateFlow<Int> = repository.archiveMonths
    val warningMb: StateFlow<Int> = repository.warningMb

    private val _space = MutableStateFlow<PhotoSpace?>(null)

    /** Null until measured. */
    val space: StateFlow<PhotoSpace?> = _space.asStateFlow()

    private val startedHere = MutableStateFlow(false)

    /** True while photos are being reduced, from this screen or another. */
    val reducing: StateFlow<Boolean> =
        combine(startedHere, repository.reducing) { here, anywhere -> here || anywhere }
            .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    /** How many photos the last reduction made smaller, until [reducedShown]. */
    private val _reduced = MutableStateFlow<Int?>(null)
    val reduced: StateFlow<Int?> = _reduced.asStateFlow()

    // Declared before init, or its initial null would replace the job that init starts.
    private var measuring: Job? = null

    init {
        refresh()
        // A reduction started on another screen changes the space too.
        viewModelScope.launch { repository.reducing.drop(1).collect { running -> if (!running) refresh() } }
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

    fun setWarningMb(megabytes: Int) {
        repository.setWarningMb(megabytes)
        refresh()
    }

    /** Reduces the photos older than the chosen months. */
    fun reduceNow() = reduce { repository.reduceDue() }

    /** Reduces every photo of receipts in order, also recent ones: the way out of the warning on space (D1). */
    fun reduceInOrder() = reduce { repository.reduceInOrder() }

    @Suppress("TooGenericExceptionCaught") // A failure leaves the photos as they were; it must not crash.
    private fun reduce(block: suspend () -> Int) {
        if (startedHere.value || repository.reducing.value) return
        startedHere.value = true
        viewModelScope.launch {
            try {
                _reduced.value =
                    try {
                        block()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        0
                    }
                refresh()
            } finally {
                startedHere.value = false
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
