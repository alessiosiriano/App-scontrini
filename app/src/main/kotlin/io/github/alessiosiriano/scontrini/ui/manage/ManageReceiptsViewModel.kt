package io.github.alessiosiriano.scontrini.ui.manage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * "Gestione scontrini" (richiesta di Alessio del 2026-11-30): several receipts chosen at once and deleted, or their
 * photos reduced now instead of after the months set in Backup e ripristino.
 */
class ManageReceiptsViewModel(
    private val receipts: ReceiptRepository,
    private val photos: PhotoSpaceRepository,
    private val now: () -> Instant = Instant::now,
    val zone: () -> ZoneId = ZoneId::systemDefault,
) : ViewModel() {
    /** All receipts, most recent purchase first as in Home; null while loading. */
    val list: StateFlow<List<Receipt>?> =
        receipts.observeReceipts().stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _outcome = MutableStateFlow<ManageOutcome?>(null)

    /** What the last action did, to show once; call [outcomeShown] after showing it. */
    val outcome: StateFlow<ManageOutcome?> = _outcome.asStateFlow()

    fun toggle(id: Long) {
        _selected.value = _selected.value.let { if (id in it) it - id else it + id }
    }

    fun selectAll() {
        _selected.value =
            list.value
                .orEmpty()
                .map { it.id }
                .toSet()
    }

    fun clearSelection() {
        _selected.value = emptySet()
    }

    fun deleteSelected() =
        act { ids, done ->
            ids.forEach {
                receipts.deleteReceipt(it)
                done += it
            }
            ManageOutcome.Deleted(ids.size)
        }

    fun reducePhotosOfSelected() = act { ids, _ -> ManageOutcome.Reduced(photos.reduceReceipts(ids)) }

    /**
     * Deletes the photos of the chosen receipts and keeps their data (scelta E1). A receipt whose text was not read
     * yet has nothing but its photo: it is left alone and counted, never emptied.
     */
    fun deletePhotosOfSelected() =
        act { ids, done ->
            val withPhoto =
                receipts.observeReceipts().first().filter { it.id in ids && it.hasPhoto }
            val (readable, onlyPhoto) = withPhoto.partition { it.keepsDataWithoutPhoto() }
            readable.forEach {
                receipts.deletePhoto(it.id)
                done += it.id
            }
            ManageOutcome.PhotosDeleted(readable.size, onlyPhoto.size)
        }

    /** Chooses the receipts that match [choice], in place of those chosen before. */
    fun select(choice: QuickChoice) {
        _selected.value =
            list.value
                .orEmpty()
                .matching(choice, today(), zone())
                .map { it.id }
                .toSet()
    }

    fun today(): LocalDate = LocalDate.ofInstant(now(), zone())

    fun outcomeShown() {
        _outcome.value = null
    }

    @Suppress("TooGenericExceptionCaught") // A full phone must show a message, never crash.
    private fun act(block: suspend (ids: Set<Long>, done: MutableSet<Long>) -> ManageOutcome) {
        val ids = _selected.value
        if (ids.isEmpty() || _busy.value) return
        _busy.value = true
        // Receipts already deleted when something fails: no longer offered for a new try.
        val done = mutableSetOf<Long>()
        viewModelScope.launch {
            // Leaving the screen must not stop a deletion halfway.
            _outcome.value =
                withContext(NonCancellable) {
                    try {
                        block(ids, done)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        ManageOutcome.Failed
                    } finally {
                        _busy.value = false
                    }
                }
            // What is left of the chosen receipts stays chosen after a failure, to try again.
            _selected.value = if (_outcome.value == ManageOutcome.Failed) ids - done else emptySet()
        }
    }
}

sealed interface ManageOutcome {
    data class Deleted(
        val count: Int,
    ) : ManageOutcome

    data class Reduced(
        val photos: Int,
    ) : ManageOutcome

    data class PhotosDeleted(
        val receipts: Int,
        /** Receipts not touched because nothing was read from their photo yet. */
        val skipped: Int,
    ) : ManageOutcome

    data object Failed : ManageOutcome
}
