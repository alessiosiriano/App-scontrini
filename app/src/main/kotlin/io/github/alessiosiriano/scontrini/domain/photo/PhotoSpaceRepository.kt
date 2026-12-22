package io.github.alessiosiriano.scontrini.domain.photo

import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.ReceiptReading
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.ZoneId

/**
 * Keeps the space used by photos small over the years (Alessio, 2026-11-26): the photo of a receipt that is in order
 * (its sum matches, or it was marked "Controllato") is reduced to a small copy once it is older than the months the
 * user chose. A receipt still "Da controllare" keeps its photo whole. Nothing is reduced without the user's go.
 */
interface PhotoSpaceRepository {
    /** After how many months photos may be reduced: one of [ARCHIVE_MONTHS_CHOICES]. */
    val archiveMonths: StateFlow<Int>

    fun setArchiveMonths(months: Int)

    /** Above how many megabytes of photos the menu shows a warning (scelta D1): one of [WARNING_MB_CHOICES]. */
    val warningMb: StateFlow<Int>

    fun setWarningMb(megabytes: Int)

    /** True while photos are being reduced, from any screen: a backup must wait. */
    val reducing: StateFlow<Boolean>

    /** Space used by all photos, and how many can be reduced now. */
    suspend fun status(): PhotoSpace

    /** Reduces the photos that are due; returns how many were reduced. */
    suspend fun reduceDue(): Int

    /**
     * Reduces the photos of every receipt in order, also recent ones (from the warning on the space used, D1);
     * returns how many were reduced.
     */
    suspend fun reduceInOrder(): Int

    /**
     * Reduces now the photos of the receipts [ids], whatever their age or state (the user chose them in "Gestione
     * scontrini"); returns how many photos were reduced.
     */
    suspend fun reduceReceipts(ids: Set<Long>): Int

    companion object {
        val ARCHIVE_MONTHS_CHOICES = listOf(3, 6, 12)
        const val DEFAULT_ARCHIVE_MONTHS = 12
        val WARNING_MB_CHOICES = listOf(100, 200, 300, 500, 1000)
        const val DEFAULT_WARNING_MB = 100
    }
}

data class PhotoSpace(
    val usedBytes: Long,
    /** Photos older than the chosen months, of receipts in order, not reduced yet. */
    val reducible: Int,
    /** More space than the user's threshold is used. */
    val overLimit: Boolean = false,
    /** Photos of receipts in order, of any age, not reduced yet; counted only when [overLimit]. */
    val reducibleInOrder: Int = 0,
)

/** The threshold in bytes, with the megabytes Android shows (1 MB = 1,000,000 bytes). */
fun exceedsWarning(
    usedBytes: Long,
    warningMb: Int,
): Boolean = usedBytes > warningMb * BYTES_PER_MB

/**
 * Photos are reduced without the user choosing the receipt only when it is in order: one "Da controllare" or not
 * fully read yet keeps its photos whole. With [before], only purchases made before that day.
 */
fun Receipt.mayReducePhotos(
    before: LocalDate?,
    zone: ZoneId,
): Boolean {
    val inOrder = details?.needsReview == false
    val unread = pieces.any { it.reading == ReceiptReading.Pending || it.reading is ReceiptReading.Failed }
    return inOrder && !unread && (before == null || purchaseDate(zone).isBefore(before))
}

private const val BYTES_PER_MB = 1_000_000L
