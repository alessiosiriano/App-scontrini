package io.github.alessiosiriano.scontrini.domain.photo

import io.github.alessiosiriano.scontrini.domain.receipt.PhotoFrame
import io.github.alessiosiriano.scontrini.domain.receipt.Receipt
import io.github.alessiosiriano.scontrini.domain.receipt.purchaseDate
import java.time.ZoneId

/** The phone's gallery, where a receipt photo can be copied on request (scelta E1, v0.12.0). */
fun interface PhotoGallery {
    /**
     * Copies the photo at [photoUri], turned and cropped as [frame], into the gallery as [name] (without extension).
     * The app's own photo is not touched. Returns false if it could not be saved; nothing is left behind then.
     */
    suspend fun save(
        photoUri: String,
        frame: PhotoFrame,
        name: String,
    ): Boolean
}

/** "Scontrino 2026-12-20 Lidl", with the piece number for a long receipt; only characters a file name can have. */
fun Receipt.galleryName(
    pieceIndex: Int,
    zone: ZoneId,
): String {
    val store =
        details
            ?.content
            ?.store
            ?.replace(NOT_IN_FILE_NAMES, " ")
            ?.trim()
            ?.take(MAX_STORE_LENGTH)
            ?.takeIf { it.isNotEmpty() }
    val piece = "pezzo ${pieceIndex + 1}".takeIf { morePieces.isNotEmpty() }
    return listOfNotNull("Scontrino", purchaseDate(zone).toString(), store, piece).joinToString(" ")
}

private val NOT_IN_FILE_NAMES = Regex("""[^\p{L}\p{N} '&-]+""")
private const val MAX_STORE_LENGTH = 40
