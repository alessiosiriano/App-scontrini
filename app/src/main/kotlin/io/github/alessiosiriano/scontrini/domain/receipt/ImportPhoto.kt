package io.github.alessiosiriano.scontrini.domain.receipt

import kotlinx.coroutines.CancellationException

/**
 * Like [ReceiptRepository.importPhoto], but a storage failure (e.g. a full phone) is reported as null
 * instead of being thrown, so that screens can show a message instead of crashing.
 */
@Suppress("TooGenericExceptionCaught")
suspend fun ReceiptRepository.importPhotoSafely(sourceUri: String): Long? =
    try {
        importPhoto(sourceUri)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

/** Like [ReceiptRepository.addPiece], but a storage failure is reported as null instead of being thrown. */
@Suppress("TooGenericExceptionCaught")
suspend fun ReceiptRepository.addPieceSafely(
    id: Long,
    sourceUri: String,
    frame: PhotoFrame = PhotoFrame.NONE,
): Int? =
    try {
        addPiece(id, sourceUri, frame)
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }
