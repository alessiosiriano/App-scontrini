package io.github.alessiosiriano.scontrini.core.receipt

/**
 * Puts back amounts read one row too low next to a discount. The paper is seldom flat: the reader can pair each
 * description with the amount printed on the row above.
 *
 * ```
 * Sconto ulteriore sc. 10.0%                       Sconto ulteriore sc. 10.0% 10,00% -0,44
 * FUNGHI CHAMPIGNON 10,00% -0,44           ->      FUNGHI CHAMPIGNON 4,00% 1,99
 * Sconto ulteriore sc. 10.0% 4,00% 1,99            Sconto ulteriore sc. 10.0%
 * ```
 *
 * Only this shape is touched, where the amounts contradict the descriptions: a product with a minus between two
 * discounts, the first one without an amount and the second one with a price to pay.
 */
internal object SlippedAmounts {
    /** The end of a line: the VAT rate, if printed, and the amount. */
    private val AMOUNT = Regex("""(?:\s+\d{1,2}[.,]\d{2}\s?%)?\s*-?\s?\d{1,4}\s?[.,]\s?\d{2}$""")

    /** "Sconto", also with a letter in the middle broken by the printer ("Scor to"); "SCOTTI" is a brand of rice. */
    private val DISCOUNT_START = Regex("""^(?!SCOTT[IO]\b)SCO.{1,3}T[OI]\b""", RegexOption.IGNORE_CASE)

    fun putBack(lines: List<String>): List<String> {
        // Each row put back uncovers the same shape at the next product.
        val result = lines.toMutableList()
        for (row in 1 until lines.size - 1) {
            val name = AMOUNT.find(result[row])
            val below = AMOUNT.find(lines[row + 1])
            if (name != null && below != null && slipped(result[row - 1], result[row], result[row + 1])) {
                result[row - 1] = result[row - 1] + " " + name.value.trim()
                result[row] = result[row].removeRange(name.range) + " " + below.value.trim()
                result[row + 1] = lines[row + 1].removeRange(below.range)
            }
        }
        return result
    }

    private fun slipped(
        above: String,
        name: String,
        below: String,
    ): Boolean {
        val product = PricedLine.of(name)
        val isProduct = product.description.any { it.isLetter() } && !isDiscount(name)
        return isDiscount(above) && !PricedLine.of(above).hasPrice &&
            isProduct && (product.price?.cents ?: 0) < 0 &&
            isDiscount(below) && (PricedLine.of(below).price?.cents ?: 0) > 0
    }

    private fun isDiscount(line: String): Boolean = LineKind.isDiscount(line) || DISCOUNT_START.containsMatchIn(line)
}
