package io.github.alessiosiriano.scontrini.domain.receipt

import java.time.LocalDate
import java.time.ZoneId

/**
 * The day of the purchase: the date on the receipt (or typed by the user), but never later than the day it was saved,
 * so that a misread year does not move a purchase into the future. Without a readable date, the day of saving.
 */
fun Receipt.purchaseDate(zone: ZoneId): LocalDate {
    val saved = createdAt.atZone(zone).toLocalDate()
    return details?.content?.date?.takeUnless { it.isAfter(saved) } ?: saved
}

/**
 * Most recent purchase first (scelta C1, v0.11.0); receipts of the same day keep the order in which they were saved,
 * newest first.
 */
fun List<Receipt>.byPurchaseDate(zone: ZoneId): List<Receipt> {
    val dates = associate { it.id to it.purchaseDate(zone) }
    return sortedWith(
        compareByDescending<Receipt> { dates.getValue(it.id) }
            .thenByDescending { it.createdAt }
            .thenByDescending { it.id },
    )
}
