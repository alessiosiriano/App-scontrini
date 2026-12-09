package io.github.alessiosiriano.scontrini.lab

import io.github.alessiosiriano.scontrini.core.receipt.PieceMerger

/** The text of a receipt as the receipts app reads it. Pure Kotlin, tested. */
object ReceiptText {
    /**
     * The text of every piece read so far ([first] is the receipt's own photo, then [more] in order), joined without
     * the rows repeated where two pieces meet; null when no piece is read. Null entries are pieces not read yet.
     */
    fun joined(
        first: String?,
        more: List<String?>,
    ): String? {
        val read = (listOf(first) + more).filterNotNull()
        return when {
            read.isEmpty() -> null
            more.isEmpty() -> read.single()
            else -> PieceMerger.merge(read.map { it.lines() }).joinToString("\n")
        }
    }
}
