package io.github.alessiosiriano.scontrini.ui.backup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.backup.RestoreCheck
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDateTime
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceSection
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceViewModel
import io.github.alessiosiriano.scontrini.ui.photo.SpaceNotice
import java.time.LocalDate

/** Backup and restore (scelta F2). The file is saved where the user chooses with the system file picker. */
@Composable
fun BackupScreen(
    viewModel: BackupViewModel,
    space: PhotoSpaceViewModel,
    onBack: () -> Unit,
    onOpenManage: () -> Unit,
    onRestart: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val reducing by space.reducing.collectAsStateWithLifecycle()
    var includePhotos by rememberSaveable { mutableStateOf(true) }
    val createFile =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
            if (uri != null) viewModel.export(uri.toString(), includePhotos)
        }
    val openFile =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.inspect(uri.toString())
        }
    LaunchedEffect(state) { if (state == BackupState.RestartNeeded) onRestart() }
    BackupContent(
        state = state,
        reducing = reducing,
        includePhotos = includePhotos,
        onIncludePhotos = { includePhotos = it },
        onBack = onBack,
        onExport = { createFile.launch("scontrini-backup-${LocalDate.now()}.zip") },
        onRestore = { openFile.launch(arrayOf("application/zip", "application/octet-stream")) },
        notice = { busy -> SpaceNotice(space, enabled = !busy, onOpenManage = onOpenManage) },
        photoSpace = { busy -> PhotoSpaceSection(space, enabled = !busy) },
    )
    when (val current = state) {
        is BackupState.Inspected -> {
            RestoreDialog(current.check, viewModel::confirmRestore, viewModel::cancelRestore)
        }

        BackupState.Exported, BackupState.ExportFailed -> {
            AlertDialog(
                onDismissRequest = viewModel::messageShown,
                text = {
                    Text(
                        stringResource(
                            if (current ==
                                BackupState.Exported
                            ) {
                                R.string.backup_exported
                            } else {
                                R.string.backup_export_failed
                            },
                        ),
                    )
                },
                confirmButton = {
                    TextButton(
                        onClick = viewModel::messageShown,
                    ) { Text(stringResource(R.string.action_ok)) }
                },
            )
        }

        else -> {}
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BackupContent(
    state: BackupState,
    reducing: Boolean,
    includePhotos: Boolean,
    onIncludePhotos: (Boolean) -> Unit,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onRestore: () -> Unit,
    notice: @Composable (busy: Boolean) -> Unit,
    photoSpace: @Composable (busy: Boolean) -> Unit,
) {
    val working = state == BackupState.Working || state == BackupState.RestartNeeded
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.backup_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            notice(working)
            Text(stringResource(R.string.backup_intro), style = MaterialTheme.typography.bodyLarge)
            // A backup must not run while photos are being reduced, or it would not hold the originals.
            ExportSection(includePhotos, onIncludePhotos, onExport, enabled = !working && !reducing)
            HorizontalDivider()
            RestoreSection(onRestore, enabled = !working && !reducing)
            HorizontalDivider()
            photoSpace(working)
            if (working) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                ) {
                    CircularProgressIndicator()
                    Text(stringResource(R.string.backup_working), modifier = Modifier.padding(start = 16.dp))
                }
            }
        }
    }
}

@Composable
private fun ExportSection(
    includePhotos: Boolean,
    onIncludePhotos: (Boolean) -> Unit,
    onExport: () -> Unit,
    enabled: Boolean,
) {
    Text(
        stringResource(R.string.backup_export_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(value = includePhotos, role = Role.Checkbox, onValueChange = onIncludePhotos),
    ) {
        Checkbox(checked = includePhotos, onCheckedChange = null)
        Text(stringResource(R.string.backup_include_photos), modifier = Modifier.padding(start = 8.dp))
    }
    Button(onClick = onExport, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.backup_export))
    }
}

@Composable
private fun RestoreSection(
    onRestore: () -> Unit,
    enabled: Boolean,
) {
    Text(
        stringResource(R.string.backup_restore_title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.semantics { heading() },
    )
    Text(stringResource(R.string.backup_restore_intro), style = MaterialTheme.typography.bodyMedium)
    OutlinedButton(onClick = onRestore, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.backup_restore))
    }
}

@Composable
private fun RestoreDialog(
    check: RestoreCheck,
    onConfirm: () -> Unit,
    onCancel: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(stringResource(R.string.backup_restore_title)) },
        text = {
            Text(
                when (check) {
                    RestoreCheck.Invalid -> {
                        stringResource(R.string.backup_restore_invalid)
                    }

                    RestoreCheck.TooNew -> {
                        stringResource(R.string.backup_restore_too_new)
                    }

                    is RestoreCheck.Ready -> {
                        val date = check.createdAt?.toDisplayDateTime() ?: stringResource(R.string.backup_date_unknown)
                        stringResource(
                            R.string.backup_restore_confirm_message,
                            date,
                            pluralStringResource(R.plurals.backup_receipts, check.receipts, check.receipts),
                            pluralStringResource(R.plurals.backup_photos, check.photos, check.photos),
                        )
                    }
                },
            )
        },
        confirmButton = {
            if (check is RestoreCheck.Ready) {
                TextButton(onClick = onConfirm) { Text(stringResource(R.string.backup_restore_confirm)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) {
                Text(stringResource(if (check is RestoreCheck.Ready) R.string.action_cancel else R.string.action_ok))
            }
        },
    )
}
