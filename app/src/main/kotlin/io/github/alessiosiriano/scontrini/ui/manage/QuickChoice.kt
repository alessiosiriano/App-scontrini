package io.github.alessiosiriano.scontrini.ui.manage

import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
import java.time.LocalDate
import java.time.ZoneId

/** "Scelta rapida" in Gestione scontrini (scelta E1): a receipt must satisfy everything that is set. */
data class QuickChoice(
    /** Bought more than this many months ago; null: any date. */
    val olderThanMonths: Int? = null,
    /** null: any store. */
    val store: String? = null,
    /** Leaves out the receipts "Da controllare" or not read. */
    val inOrderOnly: Boolean = true,
) {
    companion object {
        val MONTHS_CHOICES = listOf(3, 6, 12)
    }
}

internal fun List<Receipt>.matching(
    choice: QuickChoice,
    today: LocalDate,
    zone: ZoneId,
): List<Receipt> {
    val before = choice.olderThanMonths?.let { today.minusMonths(it.toLong()) }
    return filter { receipt ->
        (before == null || receipt.purchaseDate(zone).isBefore(before)) &&
            (choice.store == null || receipt.details?.content?.store == choice.store) &&
            (!choice.inOrderOnly || receipt.details?.needsReview == false)
    }
}

/** The stores to choose from, in alphabetical order. */
internal fun List<Receipt>.stores(): List<String> =
    mapNotNull { it.details?.content?.store }.distinct().sortedBy { it.lowercase() }

/**
 * Whether every photo was read; an unread one is the only copy of what it shows. Items corrected by hand are no
 * excuse: they were frozen from the pieces read until then, which may even have been removed since.
 */
internal fun Receipt.keepsDataWithoutPhoto(): Boolean =
    details != null && pieces.all { it.reading is ReceiptReading.Read }
