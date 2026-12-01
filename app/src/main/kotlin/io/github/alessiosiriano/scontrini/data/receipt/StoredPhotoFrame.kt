package io.github.alessiosiriano.scontrini.data.receipt

import io.github.alessiosiriano.scontrini.domain.receipt.Crop
import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import java.util.Locale

/** The photo frame as stored in the receipt row. A damaged value never crashes: the photo is shown whole. */
internal data class StoredPhotoFrame(
    val quarterTurns: Int,
    val crop: String?,
) {
    companion object {
        private const val CROP_VALUES = 4

        fun write(frame: PhotoFrame): StoredPhotoFrame =
            StoredPhotoFrame(
                frame.quarterTurns,
                frame.crop?.let { crop ->
                    listOf(crop.left, crop.top, crop.right, crop.bottom).joinToString(",") {
                        String.format(Locale.ROOT, "%.5f", it)
                    }
                },
            )

        fun read(
            quarterTurns: Int,
            crop: String?,
        ): PhotoFrame {
            val turns = quarterTurns.mod(PhotoFrame.TURNS)
            val values =
                crop?.split(",")?.mapNotNull { value ->
                    value.trim().toFloatOrNull()?.takeIf { it.isFinite() }
                }
            val parsed =
                values
                    ?.takeIf { it.size == CROP_VALUES }
                    ?.let { Crop.of(it[0], it[1], it[2], it[CROP_VALUES - 1]) }
            return PhotoFrame(turns, parsed?.takeUnless { it.isWhole })
        }
    }
}
