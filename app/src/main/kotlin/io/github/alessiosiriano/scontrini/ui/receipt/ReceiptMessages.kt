package io.github.alessiosiriano.scontrini.ui.receipt

import androidx.annotation.StringRes
import io.github.alessiosiriano.scontrini.R
import io.github.alessiosiriano.scontrini.domain.ocr.OcrFailure

@StringRes
internal fun ReceiptNotice.messageRes(): Int =
    when (this) {
        ReceiptNotice.SAVE_FAILED -> R.string.receipt_save_failed
        ReceiptNotice.REREAD_KEPT_PREVIOUS_TEXT -> R.string.receipt_reread_kept_previous
        ReceiptNotice.PIECE_NOT_SAVED -> R.string.piece_not_saved
    }

@StringRes
internal fun OcrFailure.messageRes(): Int =
    when (this) {
        OcrFailure.IMAGE_UNREADABLE -> R.string.reading_error_image
        OcrFailure.ENGINE_ERROR -> R.string.reading_error_engine
    }
