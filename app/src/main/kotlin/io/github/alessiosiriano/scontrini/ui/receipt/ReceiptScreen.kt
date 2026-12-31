package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
    val storeCategories by correction.storeCategories.collectAsStateWithLifecycle()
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
                onRemoveRepeats = correction::removeRepeats,
            ),
    )
    CorrectionForms(
        editing = editing,
        details = details,
        categories = categories,
        storeCategories = storeCategories,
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
    storeCategories: Map<String, Long>,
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
                    categories = categories,
                    storeCategories = storeCategories,
                    onSave = { edit ->
                        close()
                        correction.saveHeader(edit)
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

@Composable
internal fun ReceiptContent(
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
            ReceiptTopBar(state, onBack, photo, actions)
        },
    ) { innerPadding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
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
    // The day it was saved, unless the date of the purchase is known: that one is shown with the store.
    if (receipt.details?.content?.date == null) {
        Text(text = receipt.createdAt.toDisplayDateTime(), style = MaterialTheme.typography.titleMedium)
    }
    if (state.rereading) ReadingInProgress()
    ReadingStatus(state, photo, actions)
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
        if (receipt.itemsStayAsEdited) {
            Text(stringResource(R.string.piece_items_edited_hint), style = MaterialTheme.typography.bodySmall)
        }
    }
    AddPieceButton(
        enabled = state.canChangePieces,
        itemsEdited = receipt.itemsStayAsEdited,
        callbacks = photo.pieces,
    )
}

/**
 * The items were corrected by hand: they no longer follow the pieces, until "Rileggi" rebuilds them. That needs a
 * photo to read.
 */
internal val Receipt.itemsStayAsEdited: Boolean get() = details?.itemsEdited == true && hasPhoto

/**
 * The text read from all pieces, joined (scelta M1). While a piece is being read the text read so far stays
 * visible; a piece that could not be read is shown on its own card.
 */
@Composable
private fun ReadingStatus(
    state: ReceiptUiState.Loaded,
    photo: PhotoCallbacks,
    actions: CorrectionActions,
) {
    val receipt = state.receipt
    if (receipt.hasPendingPiece) {
        if (state.unsavedReading) {
            Problem(R.string.receipt_save_failed)
            RereadButton(state, photo.onReread)
        } else {
            ReadingInProgress()
        }
    }
    val first = receipt.reading
    when {
        receipt.pieces.any { it.reading is ReceiptReading.Read } -> {
            receipt.details?.let { ReceiptDetailsSection(it, actions) }
        }

        receipt.hasPendingPiece -> {
            // Shown above.
        }

        first is ReceiptReading.Failed && (receipt.morePieces.isEmpty() || !receipt.hasPhoto) -> {
            Problem(first.reason.messageRes())
            RereadButton(state, photo.onReread)
        }

        else -> {
            Problem(R.string.reading_nothing_found)
            RereadButton(state, photo.onReread)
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

/** Also in the menu; here because after a reading that failed it is the next thing to try. */
@Composable
private fun RereadButton(
    state: ReceiptUiState.Loaded,
    onReread: () -> Unit,
) {
    if (state.receipt.hasPhoto) {
        OutlinedButton(onClick = onReread, enabled = state.canReread, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.receipt_reread))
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
