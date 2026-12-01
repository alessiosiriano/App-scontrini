package io.github.alessiosiriano.scontrini.ui.home

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.ui.common.ImportState
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDateTime
import io.github.alessiosiriano.scontrini.ui.photo.PhotoSpaceViewModel
import io.github.alessiosiriano.scontrini.ui.theme.ScontriniTheme
import java.time.Instant

/** Start screen: add a receipt photo and see the saved receipts. */
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    space: PhotoSpaceViewModel,
    versionName: String,
    onOpenCamera: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenCorrections: () -> Unit,
    onOpenManage: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenStatistics: () -> Unit,
) {
    val receipts by viewModel.receipts.collectAsStateWithLifecycle()
    val importState by viewModel.importState.collectAsStateWithLifecycle()
    val photoSpace by space.space.collectAsStateWithLifecycle()
    // Measured again whenever the list changes and whenever Home comes back on screen.
    LaunchedEffect(receipts) { space.refresh() }
    val snackbarHostState = remember { SnackbarHostState() }
    val importFailedMessage = stringResource(R.string.home_import_failed)

    LaunchedEffect(importState) {
        when (val state = importState) {
            is ImportState.Imported -> {
                viewModel.importHandled()
                onOpenReceipt(state.receiptId)
            }

            is ImportState.Failed -> {
                // Reset only after the message was shown: resetting first would cancel it at once.
                snackbarHostState.showSnackbar(importFailedMessage)
                viewModel.importHandled()
            }

            ImportState.Idle, ImportState.Importing -> {
                // Nothing to react to.
            }
        }
    }

    // The system photo picker needs no storage permission: the app only sees the photo the user picks.
    val pickImage =
        rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) viewModel.importPhoto(uri.toString())
        }

    HomeContent(
        receipts = receipts,
        importing = importState == ImportState.Importing,
        reducible = photoSpace?.reducible ?: 0,
        versionName = versionName,
        snackbarHostState = snackbarHostState,
        onOpenCamera = onOpenCamera,
        onPickFromGallery = {
            pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
        },
        onOpenReceipt = onOpenReceipt,
        onOpenCategories = onOpenCategories,
        onOpenCorrections = onOpenCorrections,
        onOpenManage = onOpenManage,
        onOpenBackup = onOpenBackup,
        onOpenStatistics = onOpenStatistics,
    )
}

@Composable
private fun HomeContent(
    receipts: List<Receipt>?,
    importing: Boolean,
    reducible: Int,
    versionName: String,
    snackbarHostState: SnackbarHostState,
    onOpenCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
    onOpenReceipt: (Long) -> Unit,
    onOpenCategories: () -> Unit,
    onOpenCorrections: () -> Unit,
    onOpenManage: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenStatistics: () -> Unit,
) {
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Header(importing = importing, onOpenCamera = onOpenCamera, onPickFromGallery = onPickFromGallery)
            }
            item {
                ToolButtons(
                    listOf(
                        R.string.stats_open to onOpenStatistics,
                        R.string.categories_open to onOpenCategories,
                        R.string.corrections_open to onOpenCorrections,
                        R.string.manage_open to onOpenManage,
                        R.string.backup_open to onOpenBackup,
                    ),
                )
            }
            if (reducible > 0) {
                item { ReduceNotice(reducible = reducible, onOpenBackup = onOpenBackup) }
            }
            when {
                receipts == null -> {
                    item { Loading() }
                }

                receipts.isEmpty() -> {
                    item { Text(stringResource(R.string.home_empty), style = MaterialTheme.typography.bodyLarge) }
                }

                else -> {
                    item {
                        Text(
                            text = stringResource(R.string.home_saved_receipts),
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() },
                        )
                    }
                    items(receipts, key = { it.id }) { receipt ->
                        ReceiptRow(receipt = receipt, onClick = { onOpenReceipt(receipt.id) })
                        HorizontalDivider()
                    }
                }
            }
            item {
                Text(
                    text =
                        stringResource(R.string.home_offline) + "\n" +
                            stringResource(R.string.home_version, versionName),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun Header(
    importing: Boolean,
    onOpenCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = stringResource(R.string.home_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.semantics { heading() },
        )
        Text(text = stringResource(R.string.home_description), style = MaterialTheme.typography.bodyLarge)
        Button(onClick = onOpenCamera, enabled = !importing, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.home_take_photo))
        }
        OutlinedButton(onClick = onPickFromGallery, enabled = !importing, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(if (importing) R.string.home_importing else R.string.home_pick_from_gallery))
        }
    }
}

/** Old photos can be made smaller: suggests a backup first, in "Backup e ripristino". */
@Composable
private fun ReduceNotice(
    reducible: Int,
    onOpenBackup: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                pluralStringResource(R.plurals.home_reduce_notice, reducible, reducible),
                style = MaterialTheme.typography.bodyMedium,
            )
            TextButton(onClick = onOpenBackup) { Text(stringResource(R.string.home_reduce_open)) }
        }
    }
}

/** The buttons to the other screens; they scroll sideways when they do not fit (small phone or large font). */
@Composable
private fun ToolButtons(buttons: List<Pair<Int, () -> Unit>>) {
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        buttons.forEach { (label, onClick) -> TextButton(onClick = onClick) { Text(stringResource(label)) } }
    }
}

@Composable
private fun Loading() {
    val description = stringResource(R.string.loading)
    CircularProgressIndicator(modifier = Modifier.semantics { contentDescription = description })
}

@Composable
private fun ReceiptRow(
    receipt: Receipt,
    onClick: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = stringResource(R.string.receipt_open), onClick = onClick)
                .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(text = receipt.createdAt.toDisplayDateTime(), style = MaterialTheme.typography.titleSmall)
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
            Text(text = stringResource(R.string.receipt_without_photo), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
internal fun Receipt.summary(): String =
    when {
        // A long receipt is summed up from all its pieces.
        pieces.any { it.reading is ReceiptReading.Read } -> {
            details?.summary() ?: textLines.firstOrNull { it.isNotBlank() }.orEmpty()
        }

        hasPendingPiece -> {
            stringResource(R.string.receipt_summary_pending)
        }

        reading is ReceiptReading.Failed -> {
            stringResource(R.string.receipt_summary_failed)
        }

        else -> {
            stringResource(R.string.receipt_summary_nothing_found)
        }
    }

/** "Lidl · 39,95 €" when store and total are known, otherwise null. */
@Composable
private fun ReceiptDetails.summary(): String? {
    val store = content.store
    val total = content.total?.let { euro(it) }
    return when {
        store != null && total != null -> stringResource(R.string.home_summary_store_total, store, total)
        store != null -> store
        total != null -> stringResource(R.string.details_total, total)
        else -> null
    }
}

@Preview(showBackground = true)
@Composable
private fun HomeScreenPreview() {
    ScontriniTheme {
        HomeContent(
            receipts =
                listOf(
                    Receipt(
                        1,
                        Instant.parse("2026-11-23T18:30:00Z"),
                        "file:///x",
                        ReceiptReading.Read(listOf("SUPERMERCATO")),
                    ),
                    Receipt(2, Instant.parse("2026-11-22T10:00:00Z"), null, ReceiptReading.NothingFound),
                ),
            importing = false,
            reducible = 3,
            versionName = "0.2.0",
            snackbarHostState = remember { SnackbarHostState() },
            onOpenCamera = {},
            onPickFromGallery = {},
            onOpenReceipt = {},
            onOpenCategories = {},
            onOpenCorrections = {},
            onOpenManage = {},
            onOpenBackup = {},
            onOpenStatistics = {},
        )
    }
}
