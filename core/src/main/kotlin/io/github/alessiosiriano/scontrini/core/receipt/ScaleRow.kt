package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount
import kotlin.math.abs

/** A line with an amount on a scale receipt ([WeighedRows]): a row of numbers, or a product with a name. */
internal data class ScaleRow(
    val item: ParsedItem,
    /** A product with a name among the rows ("SHOPPER 0,10"). */
    val named: Boolean,
    /** A price per kilo or per piece was read before the amount. */
    val hasUnitPrice: Boolean,
) {
    companion object {
        private val THREE_LETTERS = Regex("""\p{L}{3}""")
        private val FOUR_LETTERS = Regex("""\p{L}{4}""")

        fun of(line: String): ScaleRow? = if (DateFinder.find(listOf(line)) != null) null else rowIn(line)

        private fun rowIn(line: String): ScaleRow? =
            whole(line)?.let { ScaleRow(it, named = false, hasUnitPrice = true) } ?: named(line) ?: spoiled(line)

        /** The amount at the end of [line], also when OCR split it. */
        fun amountOf(line: String): EuroAmount? = PricedLine.of(ScaleNumbers.joined(line)).price

        /** Three letters in a row, not counting digits read as letters ("lOO"), or a word of four ("OLIO"). */
        fun hasName(line: String): Boolean {
            val text = PricedLine.of(line).description
            return THREE_LETTERS.containsMatchIn(OcrText.toDigits(text)) || FOUR_LETTERS.containsMatchIn(text)
        }

        /** A row read in full, whose amount is weight times price. */
        fun whole(line: String): ParsedItem? = ScaleNumbers.whole(ScaleNumbers.columns(line))

        private fun named(line: String): ScaleRow? {
            val priced = PricedLine.of(line)
            val price = priced.price?.takeIf { hasName(line) && !LineKind.isNoise(line) } ?: return null
            return ScaleRow(ParsedItem(priced.description, price), named = true, hasUnitPrice = false)
        }

        /** A row not read in full: what is missing is never guessed, not even when it could be calculated. */
        private fun spoiled(line: String): ScaleRow? {
            val parts = ScaleNumbers.columns(line)
            val amount = ScaleNumbers.price(parts.last())?.takeIf { it != EuroAmount.ZERO }
            val unit = parts.getOrNull(parts.size - 2)?.let(ScaleNumbers::price)
            val item = ScaleNumbers.withoutAmount(parts) ?: amount?.let { ParsedItem("? kg × ${unit ?: "?"} €/kg", it) }
            val isRow = !hasName(line) && !LineKind.isNoise(line) && !LineKind.isDiscount(line)
            return item?.takeIf { isRow }?.let { ScaleRow(it, named = false, it.price == null || unit != null) }
        }
    }
}

/** The columns of a scale row: weight or pieces, unit price, amount. */
private object ScaleNumbers {
    private const val COLUMNS = 3
    private const val GRAMS_PER_KG = 1000
    private const val HALF_CENT = 500

    private val WEIGHT = Regex("""^(\d{1,2}),(\d{3})$""")
    private val PIECES = Regex("""^(\d{1,3})[xX×]$""")
    private val PRICE = Regex("""^\d{1,4},\d{2}$""")

    /** "1, 130" and "15. 59" as OCR splits them: one number again. */
    private val SPLIT_NUMBER = Regex("""(?<=\d)\s*[,.]\s*(?=\d)""")

    private val SPACES = Regex("""\s+""")

    /** Weight times price, or pieces times price, when [parts] are really that. */
    fun whole(parts: List<String>): ParsedItem? {
        val unit = parts.getOrNull(1)?.let(::price)
        val amount = parts.getOrNull(2)?.let(::price)
        if (parts.size != COLUMNS || unit == null || amount == null) return null
        return weighed(parts[0], unit, amount) ?: pieces(parts[0], unit, amount)
    }

    /** "0,450 2,50" or "0,450 2,50 1,J.": weight and price are there, the amount cannot be read. */
    fun withoutAmount(parts: List<String>): ParsedItem? {
        val grams = grams(parts[0])
        val perKg = parts.getOrNull(1)?.let(::price)
        val lost = parts.size < COLUMNS || (parts.size == COLUMNS && price(parts[2]) == null)
        if (grams == null || perKg == null || !lost) return null
        return ParsedItem("${parts[0]} kg × $perKg €/kg", null, Quantity.Weight(grams, perKg))
    }

    fun columns(line: String): List<String> = joined(line.trim()).split(SPACES)

    fun joined(line: String): String = line.replace(SPLIT_NUMBER, ",")

    fun price(text: String): EuroAmount? = text.takeIf(PRICE::matches)?.let(EuroAmount::parse)

    private fun grams(text: String): Int? {
        val (kilos, grams) = WEIGHT.matchEntire(text)?.destructured ?: return null
        return kilos.toInt() * GRAMS_PER_KG + grams.toInt()
    }

    private fun weighed(
        weight: String,
        perKg: EuroAmount,
        amount: EuroAmount,
    ): ParsedItem? {
        val grams = grams(weight) ?: return null
        val expected = (grams * perKg.cents + HALF_CENT) / GRAMS_PER_KG
        return if (abs(expected - amount.cents) > 1) {
            null
        } else {
            ParsedItem("$weight kg × $perKg €/kg", amount, Quantity.Weight(grams, perKg))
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
