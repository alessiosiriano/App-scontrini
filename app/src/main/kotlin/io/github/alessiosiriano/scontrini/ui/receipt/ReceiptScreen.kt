package io.github.alessiosiriano.scontrini.ui.receipt

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.category.Category
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDateTime
import io.github.alessiosiriano.scontrini.ui.theme.ScontriniTheme
import java.time.Instant

@Composable
fun ReceiptScreen(
    viewModel: ReceiptViewModel,
    correction: CorrectionViewModel,
    onBack: () -> Unit,
    onOpenPhoto: (Int) -> Unit,
    onTakePiece: () -> Unit,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    LaunchedEffect(deleted) { if (deleted) onBack() }
    val notice by viewModel.notice.collectAsStateWithLifecycle()
    val categories by correction.categories.collectAsStateWithLifecycle()
    val saveFailed by correction.saveFailed.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val noticeText = notice?.let { stringResource(it.messageRes()) }
    LaunchedEffect(notice) {
        if (noticeText != null) {
            snackbarHostState.showSnackbar(noticeText)
            viewModel.noticeShown()
        }
    }
    val saveFailedText = stringResource(R.string.receipt_save_failed)
    LaunchedEffect(saveFailed) {
        if (saveFailed) {
            snackbarHostState.showSnackbar(saveFailedText)
            correction.saveFailedShown()
        }
    }
    val details = (state as? ReceiptUiState.Loaded)?.receipt?.details
    // Which form is open: an item index, NEW_ITEM, HEADER, REREAD, or NONE.
    var editing by rememberSaveable { mutableIntStateOf(NONE) }
    val pieces = rememberPieceCallbacks(viewModel, onTakePiece)
    ReceiptContent(
        state = state,
        snackbarHostState = snackbarHostState,
        onBack = onBack,
        photo =
            PhotoCallbacks(
                onReread = { if (details?.itemsEdited == true) editing = REREAD else viewModel.reread() },
                onDeletePhoto = viewModel::deletePhoto,
                onOpenPhoto = onOpenPhoto,
                onDeleteReceipt = viewModel::deleteReceipt,
                pieces = pieces,
            ),
        actions =
            CorrectionActions(
                onEditItem = { editing = it },
                onAddItem = { editing = NEW_ITEM },
                onEditHeader = { editing = HEADER },
                onSetChecked = correction::setChecked,
            ),
    )
    CorrectionForms(
        editing = editing,
        details = details,
        categories = categories,
        correction = correction,
        onReread = viewModel::reread,
        onClose = { editing = NONE },
    )
}

/** The correction form that is open, if any. */
@Composable
private fun CorrectionForms(
    editing: Int,
    details: ReceiptDetails?,
    categories: List<Category>,
    correction: CorrectionViewModel,
    onReread: () -> Unit,
    onClose: () -> Unit,
) {
    val close = onClose
    when (val open = editing) {
        NONE -> {}

        REREAD -> {
            RereadCorrectedDialog(
                onConfirm = {
                    close()
                    correction.resetItems(then = onReread)
                },
                onDismiss = close,
            )
        }

        HEADER -> {
            details?.let {
                HeaderEditDialog(
                    content = it.content,
                    onSave = { store, date, total ->
                        close()
                        correction.saveHeader(store, date, total)
                    },
                    onDismiss = close,
                )
            }
        }

        else -> {
            val line = details?.lines?.getOrNull(open)
            if (details != null && (open == NEW_ITEM || line != null)) {
                key(open) {
                    ItemEditDialog(
                        line = line,
                        categories = categories,
                        onSave = { draft ->
                            close()
                            correction.saveItem(line?.let { open }, line, draft)
                        },
                        onDelete =
                            line?.let {
                                {
                                    close()
                                    correction.deleteItem(open)
                                }
                            },
                        onDismiss = close,
                    )
                }
            }
        }
    }
}

private const val NONE = -1
private const val NEW_ITEM = -2
private const val HEADER = -3
private const val REREAD = -4

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReceiptContent(
    state: ReceiptUiState,
    snackbarHostState: SnackbarHostState,
    onBack: () -> Unit,
    photo: PhotoCallbacks,
    actions: CorrectionActions,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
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
            when (state) {
                ReceiptUiState.Loading -> CircularProgressIndicator()
                ReceiptUiState.Missing -> Text(stringResource(R.string.receipt_missing))
                is ReceiptUiState.Loaded -> LoadedReceipt(state, photo, actions)
            }
        }
    }
}

@Composable
private fun LoadedReceipt(
    state: ReceiptUiState.Loaded,
    photo: PhotoCallbacks,
    actions: CorrectionActions,
) {
    val receipt = state.receipt
    Text(text = receipt.createdAt.toDisplayDateTime(), style = MaterialTheme.typography.titleMedium)
    if (state.rereading) ReadingInProgress()
    ReadingStatus(state, actions)
    if (receipt.hasPhoto) {
        PhotoActions(
            canReread = state.canReread,
            canDeletePhoto = state.canDeletePhoto,
            onReread = photo.onReread,
            onDeletePhoto = photo.onDeletePhoto,
        )
    }
    // Without photos a long receipt looks like a short one (Alessio, after v0.6.0).
    if (receipt.morePieces.isEmpty() || !receipt.hasPhoto) {
        SinglePhoto(receipt, photo.onOpenPhoto)
    } else {
        PiecesList(
            pieces = receipt.pieces,
            enabled = state.canChangePieces,
            onOpenPhoto = photo.onOpenPhoto,
            callbacks = photo.pieces,
        )
    }
    AddPieceButton(
        enabled = state.canChangePieces,
        // "Rileggi" rebuilds the items only while there is a photo to read.
        itemsEdited = receipt.details?.itemsEdited == true && receipt.hasPhoto,
        callbacks = photo.pieces,
    )
    DeleteReceiptButton(enabled = !state.busy, onDelete = photo.onDeleteReceipt)
}

/**
 * The text read from all pieces, joined (scelta M1). While a piece is being read the text read so far stays
 * visible; a piece that could not be read is shown on its own card.
 */
@Composable
private fun ReadingStatus(
    state: ReceiptUiState.Loaded,
    actions: CorrectionActions,
) {
    val receipt = state.receipt
    if (receipt.hasPendingPiece) {
        if (state.unsavedReading) Problem(R.string.receipt_save_failed) else ReadingInProgress()
    }
    val first = receipt.reading
    when {
        receipt.pieces.any { it.reading is ReceiptReading.Read } -> {
            ReadText(receipt.textLines.joinToString("\n"), receipt.details, actions)
        }

        receipt.hasPendingPiece -> {
            // Shown above.
        }

        first is ReceiptReading.Failed && (receipt.morePieces.isEmpty() || !receipt.hasPhoto) -> {
            Problem(first.reason.messageRes())
        }

        else -> {
            Problem(R.string.reading_nothing_found)
        }
    }
}

@Composable
private fun ReadingInProgress() {
    Column(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        CircularProgressIndicator()
        Text(stringResource(R.string.reading_in_progress), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun ReadText(
    text: String,
    details: ReceiptDetails?,
    actions: CorrectionActions,
) {
    val context = LocalContext.current
    val chooserTitle = stringResource(R.string.reading_share_chooser)
    var showText by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        details?.let { ReceiptDetailsSection(it, actions) }
    }
    HorizontalDivider()
    OutlinedButton(onClick = { showText = !showText }, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(if (showText) R.string.reading_hide_text else R.string.reading_show_text))
    }
    if (showText) {
        Text(text = stringResource(R.string.reading_done_hint), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = { context.shareText(text, chooserTitle) }) {
            Text(stringResource(R.string.reading_share))
        }
        SelectionContainer {
            Text(text = text, style = MaterialTheme.typography.bodyLarge, fontFamily = FontFamily.Monospace)
        }
    }
}

@Composable
private fun Problem(
    @StringRes message: Int,
) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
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

@Preview(showBackground = true)
@Composable
private fun ReceiptReadPreview() {
    ScontriniTheme {
        ReceiptContent(
            state =
                ReceiptUiState.Loaded(
                    Receipt(
                        id = 1,
                        createdAt = Instant.parse("2026-11-23T18:30:00Z"),
                        photoUri = null,
                        reading =
                            ReceiptReading.Read(
                                listOf(
                                    "Lidl Italia",
                                    "DESCRIZIONE IVA PREZZO",
                                    "LATTE PS 1L 4% 1,29",
                                    "CAFFE 22% 5,98",
                                    "Cad 2,99 Pz. 2",
                                    "SCONTO -1,00",
                                    "TOTALE 6,27",
                                    "02-11-2026 13:18",
                                ),
                            ),
                    ),
                ),
            snackbarHostState = remember { SnackbarHostState() },
            onBack = {},
            photo = PhotoCallbacks({}, {}, {}, {}),
            actions = CorrectionActions.NONE,
        )
    }
}
