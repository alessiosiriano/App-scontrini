package io.github.alessiosiriano.scontrini.ui.receipt

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.ui.common.ConfirmDeleteDialog

/** Title, photo and the menu with everything that is needed only now and then. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ReceiptTopBar(
    state: ReceiptUiState,
    onBack: () -> Unit,
    photo: PhotoCallbacks,
    actions: CorrectionActions,
) {
    TopAppBar(
        title = { Text(stringResource(R.string.receipt_title)) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = stringResource(R.string.action_back),
                )
            }
        },
        actions = {
            if (state is ReceiptUiState.Loaded) {
                val firstPhoto = state.receipt.pieces.indexOfFirst { it.photoUri != null }
                if (firstPhoto >= 0) {
                    IconButton(onClick = { photo.onOpenPhoto(firstPhoto) }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_gallery),
                            contentDescription = stringResource(R.string.photo_open),
                        )
                    }
                }
                ReceiptMenu(state, photo, actions)
            }
        },
    )
}

/** What a choice of the menu opens. */
private enum class ReceiptDialog { ADD_PIECE, TEXT, DELETE_PHOTO, DELETE_RECEIPT }

@Composable
private fun ReceiptMenu(
    state: ReceiptUiState.Loaded,
    photo: PhotoCallbacks,
    actions: CorrectionActions,
) {
    var expanded by remember { mutableStateOf(false) }
    var dialog by rememberSaveable { mutableStateOf<ReceiptDialog?>(null) }
    val choose = { action: () -> Unit ->
        expanded = false
        action()
    }
    // The menu opens under its button.
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(
                painter = painterResource(R.drawable.ic_more),
                contentDescription = stringResource(R.string.receipt_menu),
            )
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            EditEntries(state, photo, actions, choose, onOpen = { dialog = it })
            HorizontalDivider()
            if (state.receipt.hasPhoto) {
                DeleteEntry(R.string.receipt_delete_photo, state.canDeletePhoto) {
                    choose { dialog = ReceiptDialog.DELETE_PHOTO }
                }
            }
            DeleteEntry(R.string.receipt_delete, !state.busy) { choose { dialog = ReceiptDialog.DELETE_RECEIPT } }
        }
    }
    OpenDialog(dialog, state, photo, onDismiss = { dialog = null })
}

@Composable
private fun EditEntries(
    state: ReceiptUiState.Loaded,
    photo: PhotoCallbacks,
    actions: CorrectionActions,
    choose: (() -> Unit) -> Unit,
    onOpen: (ReceiptDialog) -> Unit,
) {
    val receipt = state.receipt
    if (receipt.details != null) {
        Entry(R.string.edit_header_action, R.drawable.ic_edit) { choose(actions.onEditHeader) }
    }
    Entry(R.string.piece_add, R.drawable.ic_add, enabled = state.canChangePieces) {
        choose { onOpen(ReceiptDialog.ADD_PIECE) }
    }
    if (receipt.hasPhoto) {
        Entry(R.string.receipt_reread, R.drawable.ic_camera, enabled = state.canReread) { choose(photo.onReread) }
    }
    if (receipt.isRead) {
        Entry(R.string.reading_show_text, R.drawable.ic_receipt) { choose { onOpen(ReceiptDialog.TEXT) } }
    }
}

private val Receipt.isRead: Boolean get() = pieces.any { it.reading is ReceiptReading.Read }

@Composable
private fun Entry(
    @StringRes label: Int,
    @DrawableRes icon: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(painter = painterResource(icon), contentDescription = null) },
        enabled = enabled,
        onClick = onClick,
    )
}

/** Red is kept for what deletes. */
@Composable
private fun DeleteEntry(
    @StringRes label: Int,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val red: Color = MaterialTheme.colorScheme.error
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        leadingIcon = { Icon(painter = painterResource(R.drawable.ic_delete), contentDescription = null) },
        colors = MenuDefaults.itemColors(textColor = red, leadingIconColor = red),
        enabled = enabled,
        onClick = onClick,
    )
}

@Composable
private fun OpenDialog(
    dialog: ReceiptDialog?,
    state: ReceiptUiState.Loaded,
    photo: PhotoCallbacks,
    onDismiss: () -> Unit,
) {
    when (dialog) {
        null -> {}

        ReceiptDialog.ADD_PIECE -> {
            AddPieceDialog(itemsEdited = state.receipt.itemsStayAsEdited, callbacks = photo.pieces, onDismiss)
        }

        ReceiptDialog.TEXT -> {
            ReadTextDialog(state.receipt.textLines.joinToString("\n"), onDismiss)
        }

        ReceiptDialog.DELETE_PHOTO -> {
            ConfirmDeleteDialog(
                title = R.string.receipt_delete_photo_title,
                message = R.string.receipt_delete_photo_message,
                confirm = R.string.receipt_delete_photo_confirm,
                onConfirm = photo.onDeletePhoto,
                onDismiss = onDismiss,
            )
        }

        ReceiptDialog.DELETE_RECEIPT -> {
            ConfirmDeleteDialog(
                title = R.string.receipt_delete_title,
                message = R.string.receipt_delete_message,
                confirm = R.string.receipt_delete_confirm,
                onConfirm = photo.onDeleteReceipt,
                onDismiss = onDismiss,
            )
        }
    }
}

/** The text as it was read, to compare it with the paper or to share it. */
@Composable
private fun ReadTextDialog(
    text: String,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.reading_share_chooser)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.reading_text_title)) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                SelectionContainer {
                    Text(text = text, style = MaterialTheme.typography.bodySmall, fontFamily = FontFamily.Monospace)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_close)) } },
        dismissButton = {
            TextButton(onClick = { context.shareText(text, chooserTitle) }) {
                Text(stringResource(R.string.reading_share))
            }
        },
    )
}

/** Opens the Android share sheet (no network needed: the user picks where the text goes). */
private fun Context.shareText(
    text: String,
    chooserTitle: String,
) {
    val send =
        Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
    startActivity(Intent.createChooser(send, chooserTitle))
}
