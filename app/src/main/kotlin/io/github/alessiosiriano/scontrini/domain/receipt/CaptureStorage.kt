package io.github.alessiosiriano.scontrini.domain.receipt

/** Size of a photo in pixels. */
data class PhotoSize(
    val width: Int,
    val height: Int,
)

/** Temporary files where the camera writes a photo before it is saved as a receipt. */
interface CaptureStorage {
    /** Creates an empty temporary file and returns its path. */
    suspend fun newCaptureFile(): String

    /** Deletes a temporary file; a missing file counts as deleted. */
    suspend fun delete(path: String)

    /**
     * Width and height of the photo at [path] as it is shown, i.e. after its orientation tag is applied; null if it
     * cannot be read.
     */
    suspend fun shownSize(path: String): PhotoSize?

    /** Removes captures left behind by an interrupted save (older than an hour, so never one in progress). */
    suspend fun deleteLeftovers(nowEpochMs: Long)
}
