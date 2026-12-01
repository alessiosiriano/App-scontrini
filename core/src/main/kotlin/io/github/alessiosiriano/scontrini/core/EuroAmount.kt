package io.github.alessiosiriano.scontrini.core

/**
 * A money amount in euro, stored as an exact number of cents to avoid floating point rounding errors.
 *
 * This is the first building block of the pure Kotlin receipt logic: it does not depend on Android and is
 * fully unit tested.
 */
@JvmInline
value class EuroAmount(
    val cents: Long,
) : Comparable<EuroAmount> {
    operator fun plus(other: EuroAmount): EuroAmount = EuroAmount(Math.addExact(cents, other.cents))

    operator fun minus(other: EuroAmount): EuroAmount = EuroAmount(Math.subtractExact(cents, other.cents))

    override fun compareTo(other: EuroAmount): Int = cents.compareTo(other.cents)

    /** Formats the amount the way Italian receipts print it, e.g. `1234,50` or `-0,80`. */
    override fun toString(): String {
        val sign = if (cents < 0) "-" else ""
        val absolute = Math.absExact(cents)
        val euros = absolute / CENTS_PER_EURO
        val rest = (absolute % CENTS_PER_EURO).toString().padStart(2, '0')
        return "$sign$euros,$rest"
    }

    companion object {
        private const val CENTS_PER_EURO = 100L

        val ZERO = EuroAmount(0)

        // Optional minus sign, integer part, decimal separator (comma or dot), exactly two decimals.
        private val AMOUNT_PATTERN = Regex("""^(-?)(\d{1,9})[,.](\d{2})$""")

        /**
         * Parses an amount as printed on an Italian receipt (`"1,99"`, `"-0,50"`, `"12.30"`).
         * Spaces around the value and inside the number (OCR artefacts such as `"1 ,99"`) are ignored.
         *
         * @return the parsed amount, or `null` if the text is not a valid amount.
         */
        fun parse(text: String): EuroAmount? {
            val compact = text.filterNot { it.isWhitespace() }
            val match = AMOUNT_PATTERN.matchEntire(compact) ?: return null
            val (sign, euros, decimals) = match.destructured
            val absolute = euros.toLong() * CENTS_PER_EURO + decimals.toLong()
            return EuroAmount(if (sign == "-") -absolute else absolute)
        }
    }
}
