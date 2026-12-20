package io.github.alessiosiriano.scontrini.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptRepository
import io.github.alessiosiriano.scontrini.domain.receipt.importPhotoSafely
import io.github.alessiosiriano.scontrini.ui.common.ImportState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** The list of saved receipts and the import of a new photo. */
class HomeViewModel(
    private val repository: ReceiptRepository,
) : ViewModel() {
    /** Saved receipts, most recent purchase first; null while they are being loaded. */
    val receipts: StateFlow<List<Receipt>?> =
        repository.observeReceipts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), null)

    private val _importState = MutableStateFlow<ImportState>(ImportState.Idle)
    val importState: StateFlow<ImportState> = _importState.asStateFlow()

    /** Saves the photo at [sourceUri] as a new receipt; [ImportState.Imported] carries its id. */
    fun importPhoto(sourceUri: String) {
        if (_importState.value == ImportState.Importing) return
        _importState.value = ImportState.Importing
        viewModelScope.launch {
            val id = repository.importPhotoSafely(sourceUri)
            _importState.value = if (id == null) ImportState.Failed() else ImportState.Imported(id)
        }
    }

    /** Call once the screen has reacted to [ImportState.Imported] or [ImportState.Failed]. */
    fun importHandled() {
        _importState.value = ImportState.Idle
    }

    private companion object {
        const val STOP_TIMEOUT_MS = 5_000L
    }
}
