package io.github.alessiosiriano.scontrini.ui.home

import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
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
