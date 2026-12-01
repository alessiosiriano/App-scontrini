package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptPiece
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.ui.common.PhotoPreview

/** The photos of a receipt in several pieces, from the top down, each with its own buttons. */
@Composable
fun PiecesList(
    pieces: List<ReceiptPiece>,
    enabled: Boolean,
    onOpenPhoto: (Int) -> Unit,
    callbacks: PieceCallbacks,
) {
    var removing by rememberSaveable { mutableIntStateOf(NO_PIECE) }
    Text(stringResource(R.string.pieces_hint, pieces.size), style = MaterialTheme.typography.bodyMedium)
    pieces.forEachIndexed { index, piece ->
        PieceCard(
            index = index,
            count = pieces.size,
            piece = piece,
            enabled = enabled,
            onOpen = { onOpenPhoto(index) },
            onMove = { up -> callbacks.onMovePiece(index, up) },
            onRemove = { removing = index },
        )
    }
    if (removing != NO_PIECE) {
        val index = removing
        AlertDialog(
            onDismissRequest = { removing = NO_PIECE },
            title = { Text(stringResource(R.string.piece_remove_title, index + 1)) },
            text = { Text(stringResource(R.string.piece_remove_message)) },
            confirmButton = {
                TextButton(onClick = {
                    removing = NO_PIECE
                    callbacks.onRemovePiece(index)
                }) { Text(stringResource(R.string.piece_remove_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { removing = NO_PIECE }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun PieceCard(
    index: Int,
    count: Int,
    piece: ReceiptPiece,
    enabled: Boolean,
    onOpen: () -> Unit,
    onMove: (Boolean) -> Unit,
    onRemove: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.piece_title, index + 1, count),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(piece.reading.statusRes()), style = MaterialTheme.typography.bodySmall)
            val photoUri = piece.photoUri
            if (photoUri == null) {
                Text(stringResource(R.string.receipt_without_photo), style = MaterialTheme.typography.bodyMedium)
            } else {
                PhotoPreview(
                    photoUri = photoUri,
                    contentDescription = stringResource(R.string.piece_photo_description, index + 1),
                    frame = piece.frame,
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(max = 280.dp)
                            .clickable(onClickLabel = stringResource(R.string.photo_open), onClick = onOpen),
                )
                OutlinedButton(onClick = onOpen, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.photo_open))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = { onMove(true) }, enabled = enabled && index > 0, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.piece_up))
                }
                TextButton(
                    onClick = { onMove(false) },
                    enabled = enabled && index < count - 1,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.piece_down))
                }
                TextButton(onClick = onRemove, enabled = enabled, modifier = Modifier.weight(1f)) {
                    Text(stringResource(R.string.piece_remove))
                }
            }
        }
    }
}

/** "Aggiungi un pezzo": the next part of a long receipt, from the camera or from the gallery (scelta L1). */
@Composable
fun AddPieceButton(
    enabled: Boolean,
    /** The items were corrected by hand: they no longer follow the pieces. */
    itemsEdited: Boolean,
    callbacks: PieceCallbacks,
) {
    var choosing by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = { choosing = true }, enabled = enabled, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.piece_add))
    }
    Text(stringResource(R.string.piece_add_hint), style = MaterialTheme.typography.bodySmall)
    if (itemsEdited) {
        Text(stringResource(R.string.piece_items_edited_hint), style = MaterialTheme.typography.bodySmall)
    }
    if (choosing) {
        AlertDialog(
            onDismissRequest = { choosing = false },
            title = { Text(stringResource(R.string.piece_add)) },
            text = { Text(stringResource(R.string.piece_add_hint)) },
            confirmButton = {
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = {
                        choosing = false
                        callbacks.onTakePiece()
                    }) { Text(stringResource(R.string.piece_add_camera)) }
                    TextButton(onClick = {
                        choosing = false
                        callbacks.onPickPiece()
                    }) { Text(stringResource(R.string.piece_add_gallery)) }
                    TextButton(onClick = { choosing = false }) { Text(stringResource(R.string.action_cancel)) }
                }
            },
        )
    }
}

private fun ReceiptReading.statusRes(): Int =
    when (this) {
        ReceiptReading.Pending -> R.string.piece_status_pending
        is ReceiptReading.Read -> R.string.piece_status_read
        ReceiptReading.NothingFound -> R.string.piece_status_nothing
        is ReceiptReading.Failed -> R.string.piece_status_failed
    }

private const val NO_PIECE = -1

/** The buttons of the pieces: a new piece comes from the camera screen or from the system photo picker. */
@Composable
fun rememberPieceCallbacks(
    viewModel: ReceiptViewModel,
    onTakePiece: () -> Unit,
): PieceCallbacks {
    // The system photo picker needs no storage permission: the app only sees the photo the user picks.
    val pickPiece =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.addPiece(uri.toString())
        }
    return PieceCallbacks(
        onTakePiece = onTakePiece,
        onPickPiece = { pickPiece.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
        onMovePiece = viewModel::movePiece,
        onRemovePiece = viewModel::removePiece,
    )
}

/** The only photo of a receipt in one piece. */
@Composable
fun SinglePhoto(
    receipt: Receipt,
    onOpenPhoto: (Int) -> Unit,
) {
    val photoUri = receipt.photoUri
    if (photoUri == null) {
        Text(text = stringResource(R.string.receipt_photo_deleted), style = MaterialTheme.typography.bodyMedium)
        return
    }
    OutlinedButton(onClick = { onOpenPhoto(0) }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.photo_open))
    }
    if (!receipt.photoFrame.isNone) {
        Text(stringResource(R.string.photo_framed_hint), style = MaterialTheme.typography.bodySmall)
    }
    PhotoPreview(
        photoUri = photoUri,
        contentDescription = stringResource(R.string.receipt_photo_description),
        frame = receipt.photoFrame,
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(max = 600.dp)
                .clickable(onClickLabel = stringResource(R.string.photo_open), onClick = { onOpenPhoto(0) }),
    )
}

@Composable
fun PhotoActions(
    canReread: Boolean,
    canDeletePhoto: Boolean,
    onReread: () -> Unit,
    onDeletePhoto: () -> Unit,
) {
    var confirmingDelete by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick = onReread, enabled = canReread, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.receipt_reread))
    }
    OutlinedButton(
        onClick = { confirmingDelete = true },
        enabled = canDeletePhoto,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(stringResource(R.string.receipt_delete_photo))
    }
    if (confirmingDelete) {
        AlertDialog(
            onDismissRequest = { confirmingDelete = false },
            title = { Text(stringResource(R.string.receipt_delete_photo_title)) },
            text = { Text(stringResource(R.string.receipt_delete_photo_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmingDelete = false
                    onDeletePhoto()
                }) { Text(stringResource(R.string.receipt_delete_photo_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmingDelete = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}
