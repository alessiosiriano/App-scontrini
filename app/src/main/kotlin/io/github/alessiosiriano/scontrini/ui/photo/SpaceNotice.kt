package io.github.alessiosiriano.scontrini.ui.photo

import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.photo.PhotoSpace
import io.github.alessiosiriano.scontrini.ui.theme.LocalStateColors

/**
 * On top of "Backup e ripristino" while photos use more space than the threshold (scelta D1): what the warning in the
 * side menu leads to. After a reduction it says how many photos were made smaller.
 */
@Composable
fun SpaceNotice(
    viewModel: PhotoSpaceViewModel,
    enabled: Boolean,
    onOpenManage: () -> Unit,
) {
    val space by viewModel.space.collectAsStateWithLifecycle()
    val reducing by viewModel.reducing.collectAsStateWithLifecycle()
    val reduced by viewModel.reduced.collectAsStateWithLifecycle()
    var startedHere by rememberSaveable { mutableStateOf(false) }
    val current = space ?: return
    val done = reduced
    when {
        reducing -> {
            NoticeCard(stringResource(R.string.space_reducing))
        }

        current.overLimit -> {
            OverLimitNotice(
                space = current,
                enabled = enabled,
                onReduce = {
                    startedHere = true
                    viewModel.reducedShown()
                    viewModel.reduceInOrder()
                },
                onOpenManage = onOpenManage,
            )
        }

        startedHere && done != null -> {
            NoticeCard(pluralStringResource(R.plurals.space_reduced, done, done))
        }
    }
}

@Composable
private fun OverLimitNotice(
    space: PhotoSpace,
    enabled: Boolean,
    onReduce: () -> Unit,
    onOpenManage: () -> Unit,
) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    val used = Formatter.formatShortFileSize(LocalContext.current, space.usedBytes)
    val count = space.reducibleInOrder
    if (count > 0) {
        NoticeCard(stringResource(R.string.space_over, used)) {
            Button(onClick = { confirming = true }, enabled = enabled) { Text(stringResource(R.string.manage_reduce)) }
        }
    } else {
        // Everything in order is already small: only deleting photos, or a higher threshold, helps now.
        NoticeCard(stringResource(R.string.space_over_all_reduced, used)) {
            Button(onClick = onOpenManage) { Text(stringResource(R.string.manage_open)) }
        }
    }
    if (confirming && count > 0) {
        AlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(pluralStringResource(R.plurals.space_over_confirm_title, count, count)) },
            text = { Text(stringResource(R.string.space_over_confirm_message)) },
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
    action: @Composable () -> Unit = {},
) {
    val colors = LocalStateColors.current
    Card(
        colors = CardDefaults.cardColors(containerColor = colors.warning, contentColor = colors.onWarning),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            action()
        }
    }
}
