package io.github.alessiosiriano.scontrini.ui.backup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.alessiosiriano.scontrini.domain.backup.BackupRepository
import io.github.alessiosiriano.scontrini.domain.backup.RestoreCheck
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Backup to a file and restore from one. Nothing is replaced before the user confirms. */
class BackupViewModel(
    private val repository: BackupRepository,
) : ViewModel() {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun export(
        targetUri: String,
        includePhotos: Boolean,
    ) = run {
        val saved = repository.export(targetUri, includePhotos)
        if (saved) BackupState.Exported else BackupState.ExportFailed
    }

    fun inspect(sourceUri: String) = run { BackupState.Inspected(repository.inspect(sourceUri)) }

    /** After this the app must restart: the data is replaced before anything is opened. */
    fun confirmRestore() = run { if (repository.scheduleRestore()) BackupState.RestartNeeded else BackupState.Idle }

    fun cancelRestore() =
        run {
            repository.discardRestore()
            BackupState.Idle
        }

    fun messageShown() {
        if (_state.value != BackupState.Working && _state.value != BackupState.RestartNeeded) {
            _state.value = BackupState.Idle
        }
    }

    private fun run(block: suspend () -> BackupState) {
        if (_state.value == BackupState.Working) return
        _state.value = BackupState.Working
        viewModelScope.launch { _state.value = block() }
    }
}

sealed interface BackupState {
    data object Idle : BackupState

    data object Working : BackupState

    data object Exported : BackupState

    data object ExportFailed : BackupState

    data class Inspected(
        val check: RestoreCheck,
    ) : BackupState

    data object RestartNeeded : BackupState
}
