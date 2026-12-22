package io.github.alessiosiriano.scontrini.ui.home

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceViewModel

/**
 * One notice about the photos at most: too much space used (scelta D1), or else old photos that can be made smaller.
 * Both suggest a backup first; null when there is nothing to say.
 */
@Composable
internal fun spaceNotice(
    viewModel: PhotoSpaceViewModel,
    onOpenBackup: () -> Unit,
    onOpenManage: () -> Unit,
): (@Composable () -> Unit)? {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val reducing by viewModel.reducing.collectAsStateWithLifecycle()
    val current = space ?: return null
    return when {
        reducing -> {
            { NoticeCard(stringResource(R.string.home_space_reducing)) }
        }

        current.overLimit -> {
            { OverLimitNotice(current, viewModel::reduceInOrder, onOpenBackup, onOpenManage) }
        }

        current.reducible > 0 -> {
            { OldPhotosNotice(current.reducible, onOpenBackup) }
        }

        else -> {
            null
        }
    }
}

@Composable
private fun OldPhotosNotice(
    count: Int,
    onOpenBackup: () -> Unit,
) {
    NoticeCard(pluralStringResource(R.plurals.home_reduce_notice, count, count)) {
        TextButton(onClick = onOpenBackup) { Text(stringResource(R.string.home_reduce_open)) }
    }
}

@Composable
private fun OverLimitNotice(
    space: PhotoSpace,
    onReduce: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenManage: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val used = Formatter.formatShortFileSize(LocalContext.current, space.usedBytes)
    val count = space.reducibleInOrder
    if (count > 0) {
        NoticeCard(stringResource(R.string.home_space_over, used)) {
            TextButton(onClick = { confirming = true }) { Text(stringResource(R.string.manage_reduce)) }
            TextButton(onClick = onOpenBackup) { Text(stringResource(R.string.home_reduce_open)) }
        }
    } else {
        // Everything in order is already small: only deleting photos, or a higher threshold, helps now.
        NoticeCard(stringResource(R.string.home_space_over_all_reduced, used)) {
            TextButton(onClick = onOpenManage) { Text(stringResource(R.string.manage_open)) }
            TextButton(onClick = onOpenBackup) { Text(stringResource(R.string.home_reduce_open)) }
        }
    }
    if (confirming && count > 0) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(pluralStringResource(R.plurals.home_space_confirm_title, count, count)) },
            text = { Text(stringResource(R.string.home_space_confirm_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirming = false
                        onReduce()
                    },
                ) { Text(stringResource(R.string.manage_reduce)) }
            },
            dismissButton = {
                TextButton(onClick = { confirming = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun NoticeCard(
    text: String,
    actions: @Composable () -> Unit = {},
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            actions()
        }
    }
}

/** Says how many photos were made smaller, once the reduction started from Home is over. */
@Composable
internal fun ReducedMessage(
    viewModel: PhotoSpaceViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val reduced by viewModel.reduced.collectAsStateWithLifecycle()
    val resources = LocalResources.current
    LaunchedEffect(reduced) {
        val count = reduced ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(resources.getQuantityString(R.plurals.space_reduced, count, count))
        viewModel.reducedShown()
    }
}
