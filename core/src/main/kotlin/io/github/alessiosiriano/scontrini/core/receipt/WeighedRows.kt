package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import kotlin.math.abs

/**
 * Receipts from a scale with no product names, such as a greengrocer's: one row per product with weight, price per
 * kilo and amount ("1,130 1,00 1,13"), or pieces ("1x 1,50 1,50"), and the total on "Tot". Each row becomes a product
 * named by its weight and price per kilo (scelta di Alessio, 2026-12-08), for the user to rename if wanted.
 *
 * Only rows whose amount is really weight times price (to the cent) count, so ordinary receipts are never read this
 * way.
 */
internal object WeighedRows {
    private const val MIN_ROWS = 2
    private const val COLUMNS = 3
    private const val GRAMS_PER_KG = 1000
    private const val HALF_CENT = 500

    private val WEIGHT = Regex("""^(\d{1,2}),(\d{3})$""")
    private val PIECES = Regex("""^(\d{1,3})[xX×]$""")
    private val PRICE = Regex("""^\d{1,4},\d{2}$""")

    /** "1, 130" and "15. 59" as OCR splits them: one number again. */
    private val SPLIT_NUMBER = Regex("""(?<=\d)\s*[,.]\s*(?=\d)""")

    private val NAME = Regex("""^\d{1,2},\d{3} kg × \d{1,4},\d{2} €/kg$|^\d{1,3} × \d{1,4},\d{2} €$""")

    /** True for the names this reader gives: they say nothing about the product, so nothing is learned from them. */
    fun isRowName(text: String): Boolean = NAME.matches(text.trim())

    /** The receipt, when [lines] have scale rows; null otherwise. */
    fun read(lines: List<String>): ParsedReceipt? {
        if (lines.count { row(it) != null } < MIN_ROWS || lines.any(LineKind::isItemsHeader)) return null
        val totalAt = lines.indexOfLast(::isTot).takeIf { it >= 0 } ?: lines.size
        val first = lines.indexOfFirst { row(it) != null }
        // Named lines among the rows ("SHOPPER 0,10") are products too.
        val items = lines.subList(first, totalAt).mapNotNull { row(it) ?: named(it) }
        val (date, time) = DateFinder.find(lines) ?: (null to null)
        return ParsedReceipt(
            store = StoreFinder.find(ReceiptParser.headerLines(lines)),
            date = date,
            time = time,
            total = lines.getOrNull(totalAt)?.let { PricedLine.of(joined(it)).price },
            items = items,
        )
    }

    private fun named(line: String): ParsedItem? {
        val priced = PricedLine.of(line)
        val price = priced.price?.takeIf { priced.description.any(Char::isLetter) && !LineKind.isNoise(line) }
        return price?.let { ParsedItem(priced.description, it) }
    }

    private fun joined(line: String): String = line.replace(SPLIT_NUMBER, ",")

    /** "Tot 15,59" or "TOTALE 15,59", not a summary such as "TOT. ALTRI SCONTI 4,20". */
    private fun isTot(line: String): Boolean {
        val words = OcrText.words(line)
        val total = "TOT" in words || LineKind.isTotal(line)
        return total && !LineKind.isDiscount(line) && PricedLine.of(joined(line)).price != null
    }

    private fun row(line: String): ParsedItem? {
        val parts = joined(line.trim()).split(Regex("""\s+"""))
        val unit = parts.getOrNull(1)?.takeIf(PRICE::matches)?.let(EuroAmount::parse)
        val amount = parts.getOrNull(2)?.takeIf(PRICE::matches)?.let(EuroAmount::parse)
        if (parts.size != COLUMNS || unit == null || amount == null) return null
        return weighed(parts[0], unit, amount) ?: pieces(parts[0], unit, amount)
    }

    private fun weighed(
        weight: String,
        perKg: EuroAmount,
        amount: EuroAmount,
    ): ParsedItem? {
        val (kilos, grams) = WEIGHT.matchEntire(weight)?.destructured ?: return null
        val totalGrams = kilos.toInt() * GRAMS_PER_KG + grams.toInt()
        val expected = (totalGrams * perKg.cents + HALF_CENT) / GRAMS_PER_KG
        return if (abs(expected - amount.cents) > 1) {
            null
        } else {
            ParsedItem("$weight kg × $perKg €/kg", amount, Quantity.Weight(totalGrams, perKg))
        }
    }

    private fun pieces(
        count: String,
        each: EuroAmount,
        amount: EuroAmount,
    ): ParsedItem? {
        val number =
            PIECES
                .matchEntire(count)
                ?.groupValues
                ?.get(1)
                ?.toInt() ?: return null
        return if (each.cents * number != amount.cents) {
            null
        } else {
            ParsedItem("$number × $each €", amount, Quantity.Pieces(number, each))
        }
    }
}
