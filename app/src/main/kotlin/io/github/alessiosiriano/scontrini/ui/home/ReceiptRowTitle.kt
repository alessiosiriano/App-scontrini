package io.github.alessiosiriano.scontrini.ui.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptDetails
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
import io.github.alessiosiriano.scontrini.ui.common.euro
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDate
import io.github.alessiosiriano.scontrini.ui.common.toDisplayDateTime
import java.time.ZoneId

/**
 * Title of a receipt in a list: the day of the purchase (with its time when printed), which orders the list (scelta
 * C1, v0.11.0). Without a date read from the receipt (or with one in the future), the moment the photo was saved.
 */
internal fun Receipt.rowTitle(zone: ZoneId = ZoneId.systemDefault()): String {
    val purchase = purchaseDate(zone)
    val content = details?.content
    val time = content?.time
    return when {
        content?.date != purchase -> createdAt.toDisplayDateTime(zone)
        time != null -> purchase.atTime(time).toDisplayDateTime()
        else -> purchase.toDisplayDate()
    }
}

/** Store and total on one line, or how the reading of the text went. */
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
