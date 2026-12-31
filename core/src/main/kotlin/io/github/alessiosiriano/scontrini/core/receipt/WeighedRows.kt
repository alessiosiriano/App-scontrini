package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/**
 * Receipts from a scale with no product names, such as a greengrocer's: one row per product with weight, price per
 * kilo and amount ("1,130 1,00 1,13"), or pieces ("1x 1,50 1,50"), and the total on "Tot". Each row becomes a product
 * named by its weight and price per kilo (scelta di Alessio, 2026-12-08), for the user to rename if wanted.
 *
 * A receipt is read this way when rows whose amount is really weight times price (to the cent) prove it, or its
 * column titles ("kg €/kg"), or several rows of bare numbers with no name among them. A row that cannot be read in
 * full, as when the ink runs out, keeps its amount and shows "?" for the rest.
 */
internal object WeighedRows {
    private const val MIN_ROWS = 2

    /** Rows of bare numbers that show a scale receipt when neither a whole row nor the titles can be read. */
    private const val MIN_BARE_ROWS = 3

    private val NAME =
        Regex("""^(?:\d{1,2},\d{3}|\?) kg × (?:\d{1,4},\d{2}|\?) €/kg$|^\d{1,3} × \d{1,4},\d{2} €$""")

    /** The column titles "kg €/kg", also with the first one or the euro sign spoiled. */
    private val TITLES = Regex("""^(?:[a-z]{1,2}\W?\s+)?\S{0,2}\s?/\s?kg\W?$""", RegexOption.IGNORE_CASE)

    /** True for the names this reader gives: they say nothing about the product, so nothing is learned from them. */
    fun isRowName(text: String): Boolean = NAME.matches(text.trim())

    /** The receipt, when [lines] have scale rows; null otherwise. */
    fun read(lines: List<String>): ParsedReceipt? {
        val first = (if (lines.any(LineKind::isItemsHeader)) null else firstRow(lines)) ?: return null
        val totalAt = lines.indexOfLast(::isTot).takeIf { it >= first }
        val end = totalAt ?: (first until lines.size).firstOrNull { LineKind.isFooterStart(lines[it]) } ?: lines.size
        val rows = lines.subList(first, end).mapNotNull(ScaleRow::of)
        val closing = if (totalAt == null) closingAt(rows) else null
        val (date, time) = DateFinder.find(lines) ?: (null to null)
        return ParsedReceipt(
            store = StoreFinder.find(ReceiptParser.headerLines(lines)),
            date = date,
            time = time,
            total = totalAt?.let { ScaleRow.amountOf(lines[it]) } ?: closing?.let { rows[it].item.price },
            items = rows.take(closing ?: rows.size).map { it.item },
        )
    }

    /** Where the rows start, or null when this is not a scale receipt. */
    private fun firstRow(lines: List<String>): Int? {
        val titles = lines.indexOfFirst(TITLES::matches)
        val whole = lines.indices.filter { ScaleRow.whole(lines[it]) != null }
        // The VAT table below the total has rows of bare numbers too.
        val footer =
            lines.indexOfFirst { isTot(it) || LineKind.isFooterStart(it) }.let {
                if (it <
                    0
                ) {
                    lines.size
                } else {
                    it
                }
            }
        val bare = lines.indices.filter { ScaleRow.of(lines[it])?.hasUnitPrice == true }
        val onlyBare by lazy {
            bare.count { it < footer } >= MIN_BARE_ROWS &&
                lines.subList(bare.first(), footer).none(ScaleRow::hasName) &&
                lines.subList(0, bare.first()).none { ScaleRow.of(it)?.named == true }
        }
        return when {
            titles >= 0 && rowsBelow(lines, titles) -> titles + 1
            whole.size >= MIN_ROWS -> bare.first()
            onlyBare -> bare.first()
            else -> null
        }
    }

    /** Below the titles most amounts have no name: on an ordinary receipt "€/kg" can be left alone on a line too. */
    private fun rowsBelow(
        lines: List<String>,
        titles: Int,
    ): Boolean {
        val rows = lines.drop(titles + 1).takeWhile { !LineKind.isFooterStart(it) }.mapNotNull(ScaleRow::of)
        val named = rows.count { it.named }
        return rows.size - named >= maxOf(MIN_ROWS, named + 1)
    }

    /**
     * The row that is really the total, its word being unreadable: a lone amount equal to the sum of the rows above,
     * or else the last one when it is larger than every row and all of them have a price per kilo, as it has not.
     */
    private fun closingAt(rows: List<ScaleRow>): Int? =
        (MIN_ROWS until rows.size).lastOrNull { at ->
            val amount = rows[at].item.price
            val above = rows.take(at)
            val isSum = above.all { it.item.price != null } && above.mapNotNull { it.item.price }.sum() == amount
            val isLargest = !rows[at].named && above.all { it.isSmallerRow(amount) }
            !rows[at].hasUnitPrice && rows.drop(at + 1).all { it.named } &&
                (isSum || (at == rows.lastIndex && isLargest))
        }

    private fun List<EuroAmount>.sum(): EuroAmount = fold(EuroAmount.ZERO, EuroAmount::plus)

    private fun ScaleRow.isSmallerRow(amount: EuroAmount?): Boolean =
        (hasUnitPrice || named) && (item.price ?: EuroAmount.ZERO).cents < (amount?.cents ?: 0)

    /** "Tot 15,59" or "TOTALE 15,59", not a summary such as "TOT. ALTRI SCONTI 4,20". */
    private fun isTot(line: String): Boolean {
        val total = "TOT" in OcrText.words(line) || LineKind.isTotal(line)
        return total && !LineKind.isDiscount(line) && ScaleRow.amountOf(line) != null
    }
}
