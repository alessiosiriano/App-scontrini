package io.github.alessiosiriano.scontrini.domain.photo

import kotlinx.coroutines.flow.StateFlow

/**
 * Keeps the space used by photos small over the years (Alessio, 2026-11-26): the photo of a receipt that is in order
 * (its sum matches, or it was marked "Controllato") is reduced to a small copy once it is older than the months the
 * user chose. A receipt still "Da controllare" keeps its photo whole. Nothing is reduced without the user's go.
 */
interface PhotoSpaceRepository {
    /** After how many months photos may be reduced: one of [ARCHIVE_MONTHS_CHOICES]. */
    val archiveMonths: StateFlow<Int>

    fun setArchiveMonths(months: Int)

    /** Space used by all photos, and how many can be reduced now. */
    suspend fun status(): PhotoSpace

    /** Reduces the photos that are due; returns how many were reduced. */
    suspend fun reduceDue(): Int

    /**
     * Reduces now the photos of the receipts [ids], whatever their age or state (the user chose them in "Gestione
     * scontrini"); returns how many photos were reduced.
     */
    suspend fun reduceReceipts(ids: Set<Long>): Int

    companion object {
        val ARCHIVE_MONTHS_CHOICES = listOf(3, 6, 12)
        const val DEFAULT_ARCHIVE_MONTHS = 12
    }
}

data class PhotoSpace(
    val usedBytes: Long,
    val reducible: Int,
)
