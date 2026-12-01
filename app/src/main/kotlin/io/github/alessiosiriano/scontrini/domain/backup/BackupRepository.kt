package io.github.alessiosiriano.scontrini.domain.backup

import java.time.Instant

/**
 * Backup of all the user's data to a file the user chooses, and restore from it (tappa M4, anticipated with M3 by
 * scelta F2). Nothing is sent anywhere: the file stays where the user saves it.
 */
interface BackupRepository {
    /** Writes receipts, corrections, categories and (if [includePhotos]) photos to the file at [targetUri]. */
    suspend fun export(
        targetUri: String,
        includePhotos: Boolean,
    ): Boolean

    /** Reads and checks the backup at [sourceUri] without changing any data. */
    suspend fun inspect(sourceUri: String): RestoreCheck

    /**
     * Replaces all data with the backup last inspected. The data is replaced the next time the app starts, before
     * anything is opened; the current data is kept as a copy first. Returns false if there is nothing to restore.
     */
    suspend fun scheduleRestore(): Boolean

    /** Forgets the backup last inspected. */
    suspend fun discardRestore()
}

sealed interface RestoreCheck {
    data class Ready(
        val createdAt: Instant?,
        val receipts: Int,
        val photos: Int,
    ) : RestoreCheck

    /** Not a backup of this app, or damaged. */
    data object Invalid : RestoreCheck

    /** Made by a newer version of the app: update the app first. */
    data object TooNew : RestoreCheck
}
