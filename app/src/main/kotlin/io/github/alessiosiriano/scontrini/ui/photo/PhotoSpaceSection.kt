package io.github.alessiosiriano.scontrini.ui.photo

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpaceRepository

/** In "Backup e ripristino": the space used by photos, after how many months they may be reduced, and "Riduci". */
@Composable
fun PhotoSpaceSection(
    viewModel: PhotoSpaceViewModel,
    enabled: Boolean,
) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val months by viewModel.archiveMonths.collectAsStateWithLifecycle()
    val reducing by viewModel.reducing.collectAsStateWithLifecycle()
    val reduced by viewModel.reduced.collectAsStateWithLifecycle()
    var confirming by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            stringResource(R.string.space_title),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        space?.let {
            Text(
                stringResource(R.string.space_used, Formatter.formatShortFileSize(context, it.usedBytes)),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        WarningChoice(viewModel)
        Text(stringResource(R.string.space_months_intro), style = MaterialTheme.typography.bodyMedium)
        MonthsChoice(months = months, onChoose = viewModel::setArchiveMonths)
        val reducible = space?.reducible ?: 0
        OutlinedButton(
            onClick = { confirming = true },
            enabled = enabled && reducible > 0 && !reducing,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                if (reducible > 0) {
                    pluralStringResource(R.plurals.space_reduce, reducible, reducible)
                } else {
                    stringResource(R.string.space_nothing_to_reduce)
                },
            )
        }
        reduced?.let { count ->
            Text(
                pluralStringResource(R.plurals.space_reduced, count, count),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
    if (confirming) {
        ConfirmReduce(
            onConfirm = {
                confirming = false
                viewModel.reducedShown()
                viewModel.reduceNow()
            },
            onDismiss = { confirming = false },
        )
    }
}

/** Above how much space the side menu shows a warning (scelta D1). */
@Composable
private fun WarningChoice(viewModel: PhotoSpaceViewModel) {
    val warningMb by viewModel.warningMb.collectAsStateWithLifecycle()
    Text(stringResource(R.string.space_warning_intro), style = MaterialTheme.typography.bodyMedium)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.selectableGroup()) {
        PhotoSpaceRepository.WARNING_MB_CHOICES.forEach { choice ->
            FilterChip(
                selected = choice == warningMb,
                onClick = { viewModel.setWarningMb(choice) },
                label = { Text(stringResource(R.string.space_megabytes, choice)) },
            )
        }
    }
}

@Composable
private fun MonthsChoice(
    months: Int,
    onChoose: (Int) -> Unit,
) {
    Column(modifier = Modifier.selectableGroup()) {
        PhotoSpaceRepository.ARCHIVE_MONTHS_CHOICES.forEach { choice ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .selectable(
                            selected = choice == months,
                            role = Role.RadioButton,
                            onClick = { onChoose(choice) },
                        ).padding(vertical = 4.dp),
            ) {
                RadioButton(selected = choice == months, onClick = null)
                Text(
                    pluralStringResource(R.plurals.space_months, choice, choice),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
        }
    }
}

@Composable
private fun ConfirmReduce(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.space_confirm_title)) },
        text = { Text(stringResource(R.string.space_confirm_message)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.space_confirm)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
