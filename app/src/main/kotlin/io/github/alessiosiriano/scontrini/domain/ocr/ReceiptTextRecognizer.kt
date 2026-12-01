package io.github.alessiosiriano.scontrini.domain.ocr

import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame

/** Reads the printed text of a receipt photo, entirely on the phone. */
fun interface ReceiptTextRecognizer {
    /**
     * Recognizes the text in the image at [imageUri] (a `content://` or `file://` URI), turned and cropped as
     * [frame] says. Never throws for an unreadable photo: every problem is reported as an [OcrResult].
     */
    suspend fun recognize(
        imageUri: String,
        frame: PhotoFrame,
    ): OcrResult
}

sealed interface OcrResult {
    /** The text was read: one entry per printed row, top to bottom. */
    data class Success(
        val lines: List<String>,
    ) : OcrResult

    /** The image was read but contains no text (e.g. a blurry or empty photo). */
    data object NothingFound : OcrResult

    data class Failed(
        val reason: OcrFailure,
    ) : OcrResult
}

enum class OcrFailure {
    /** The image could not be opened or decoded (deleted file, unsupported format, missing access). */
    IMAGE_UNREADABLE,

    /** The text recognition engine failed. */
    ENGINE_ERROR,
}

/**
 * Turns the outcome of the two recognition steps into an [OcrResult]: [imageLoaded] tells whether the photo
 * could be opened, [lines] is null when the engine failed.
 */
fun ocrResultOf(
    imageLoaded: Boolean,
    lines: List<String>?,
): OcrResult =
    when {
        !imageLoaded -> OcrResult.Failed(OcrFailure.IMAGE_UNREADABLE)
        lines == null -> OcrResult.Failed(OcrFailure.ENGINE_ERROR)
        lines.isEmpty() -> OcrResult.NothingFound
        else -> OcrResult.Success(lines)
    }
