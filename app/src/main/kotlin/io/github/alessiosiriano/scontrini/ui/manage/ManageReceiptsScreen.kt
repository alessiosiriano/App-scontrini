package io.github.alessiosiriano.scontrini.ui.manage

import android.content.res.Resources
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.ui.home.rowTitle
import io.github.alessiosiriano.scontrini.ui.home.summary

/** Which confirmation is open. */
private enum class Pending { NONE, DELETE, REDUCE, DELETE_PHOTOS }

@Composable
fun ManageReceiptsScreen(
    viewModel: ManageReceiptsViewModel,
    onBack: () -> Unit,
) {
    val list by viewModel.list.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    OutcomeMessage(viewModel, snackbarHostState)
    // Not saved: after the app is closed by the system the selection is gone, so the question would be too.
    var pending by remember { mutableStateOf(Pending.NONE) }
    var choosing by rememberSaveable { mutableStateOf(false) }
    val withPhoto = list.orEmpty().filter { it.id in selected && it.hasPhoto }
    ManageContent(
        list = list,
        selected = selected,
        withPhoto = withPhoto.size,
        busy = busy,
        snackbarHostState = snackbarHostState,
        actions =
            ManageActions(
                onBack = onBack,
                onToggle = viewModel::toggle,
                onSelectAll = viewModel::selectAll,
                onClear = viewModel::clearSelection,
                onDelete = { pending = Pending.DELETE },
                onReduce = { pending = Pending.REDUCE },
                onDeletePhotos = { pending = Pending.DELETE_PHOTOS },
                onQuickChoice = { choosing = true },
            ),
    )
    ConfirmDialog(
        pending = pending,
        count = if (pending == Pending.DELETE) selected.size else withPhoto.size,
        toCheck = withPhoto.count { it.details?.needsReview == true },
        onConfirm = {
            when (pending) {
                Pending.DELETE -> viewModel.deleteSelected()
                Pending.REDUCE -> viewModel.reducePhotosOfSelected()
                Pending.DELETE_PHOTOS -> viewModel.deletePhotosOfSelected()
                Pending.NONE -> Unit
            }
            pending = Pending.NONE
        },
        onDismiss = { pending = Pending.NONE },
    )
    if (choosing) {
        QuickChoiceDialog(
            receipts = list.orEmpty(),
            today = viewModel.today(),
            zone = viewModel.zone(),
            onChoose = {
                viewModel.select(it)
                choosing = false
            },
            onDismiss = { choosing = false },
        )
    }
}

/** Says what the last action did. */
@Composable
private fun OutcomeMessage(
    viewModel: ManageReceiptsViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val outcome by viewModel.outcome.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    LaunchedEffect(outcome) {
        val done = outcome ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(done.message(resources))
        viewModel.outcomeShown()
    }
}

private fun ManageOutcome.message(resources: Resources): String =
    when (this) {
        is ManageOutcome.Deleted -> {
            resources.getQuantityString(R.plurals.manage_deleted, count, count)
        }

        is ManageOutcome.Reduced -> {
            resources.getQuantityString(R.plurals.manage_reduced, photos, photos)
        }

        is ManageOutcome.PhotosDeleted -> {
            val deleted = resources.getQuantityString(R.plurals.manage_photos_deleted, receipts, receipts)
            if (skipped == 0) {
                deleted
            } else {
                deleted + " " + resources.getQuantityString(R.plurals.manage_photos_skipped, skipped, skipped)
            }
        }

        ManageOutcome.Failed -> {
            resources.getString(R.string.manage_failed)
        }
    }

@Suppress("LongParameterList") // One callback for each thing the user can tap.
private class ManageActions(
    val onBack: () -> Unit,
    val onToggle: (Long) -> Unit,
    val onSelectAll: () -> Unit,
    val onClear: () -> Unit,
    val onDelete: () -> Unit,
    val onReduce: () -> Unit,
    val onDeletePhotos: () -> Unit,
    val onQuickChoice: () -> Unit,
)

@Composable
private fun ConfirmDialog(
    pending: Pending,
    count: Int,
    toCheck: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    if (count == 0) return
    val (title, message, confirm) =
        when (pending) {
            Pending.NONE -> {
                return
            }

            Pending.DELETE -> {
                Triple(R.plurals.manage_delete_title, R.string.manage_delete_message, R.string.manage_delete)
            }

            Pending.REDUCE -> {
                Triple(R.plurals.manage_reduce_title, R.string.manage_reduce_message, R.string.manage_reduce)
            }

            Pending.DELETE_PHOTOS -> {
                Triple(
                    R.plurals.manage_photos_title,
                    R.string.manage_photos_message,
                    R.string.receipt_delete_photo,
                )
            }
        }
    val warnToCheck = pending == Pending.DELETE_PHOTOS && toCheck > 0
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(pluralStringResource(title, count, count)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(message))
                if (warnToCheck) Text(pluralStringResource(R.plurals.manage_photos_to_check, toCheck, toCheck))
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ManageContent(
    list: List<Receipt>?,
    selected: Set<Long>,
    withPhoto: Int,
    busy: Boolean,
    snackbarHostState: SnackbarHostState,
    actions: ManageActions,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.manage_title)) },
                navigationIcon = {
                    IconButton(onClick = actions.onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
        bottomBar = { ActionsBar(count = selected.size, withPhoto = withPhoto, busy = busy, actions = actions) },
    ) { innerPadding ->
        if (list == null) {
            CircularProgressIndicator(modifier = Modifier.padding(innerPadding).padding(24.dp))
            return@Scaffold
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        ) {
            item { SelectionHeader(total = list.size, count = selected.size, actions = actions) }
            if (list.isEmpty()) {
                item { Text(stringResource(R.string.manage_empty), style = MaterialTheme.typography.bodyLarge) }
            }
            items(list, key = { it.id }) { receipt ->
                SelectableRow(receipt, checked = receipt.id in selected, onToggle = { actions.onToggle(receipt.id) })
                HorizontalDivider()
            }
        }
    }
}

@Composable
private fun SelectionHeader(
    total: Int,
    count: Int,
    actions: ManageActions,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.manage_hint), style = MaterialTheme.typography.bodyMedium)
        if (total > 0) {
            OutlinedButton(onClick = actions.onQuickChoice) { Text(stringResource(R.string.manage_quick)) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(R.plurals.manage_selected, count, count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f),
            )
            if (count < total) {
                TextButton(onClick = actions.onSelectAll) { Text(stringResource(R.string.manage_select_all)) }
            }
            if (count > 0) {
                TextButton(onClick = actions.onClear) { Text(stringResource(R.string.manage_select_none)) }
            }
        }
    }
}

@Composable
private fun SelectableRow(
    receipt: Receipt,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = checked, role = Role.Checkbox, onValueChange = { onToggle() })
                .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // The whole row toggles: the box only shows the state.
        Checkbox(checked = checked, onCheckedChange = null)
        Column(modifier = Modifier.padding(start = 12.dp).weight(1f)) {
            Text(text = receipt.rowTitle(), style = MaterialTheme.typography.titleSmall)
            Text(
                text = receipt.summary(),
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (receipt.details?.needsReview == true) {
                Text(
                    text = stringResource(R.string.check_to_review_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (!receipt.hasPhoto) {
                Text(stringResource(R.string.receipt_without_photo), style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ActionsBar(
    count: Int,
    withPhoto: Int,
    busy: Boolean,
    actions: ManageActions,
) {
    val enabled = count > 0 && !busy
    val photosEnabled = withPhoto > 0 && !busy
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = actions.onReduce, enabled = photosEnabled, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.manage_reduce))
                }
                OutlinedButton(
                    onClick = actions.onDeletePhotos,
                    enabled = photosEnabled,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.receipt_delete_photo))
                }
            }
            Button(onClick = actions.onDelete, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.manage_delete))
            }
        }
    }
}
