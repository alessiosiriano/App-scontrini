package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/** One OCR line split into a description and the price printed at its end, if any. */
internal data class PricedLine(
    val description: String,
    /** True when the line ends with something shaped like a price. */
    val hasPrice: Boolean,
    /** The price, or `null` when it was there but unreadable (e.g. ",85" with the euros missing). */
    val price: EuroAmount?,
) {
    companion object {
        /** A single VAT letter printed after the price on some receipts ("2,18 B"); OCR may read B as 8. */
        private val TRAILING_VAT_LETTER = Regex("""\s+[A-Z0-9]$""")

        /** Specks read after the price: a dot ("4,99.") or two stray letters ("6,49 RD"). */
        private val TRAILING_SPECKS = Regex("""(?<=\d)(?:\.|\s+[A-Z]{2})$""")

        /** A VAT rate printed before the price ("22%", "4,00%", "4%e", "92%" for a misread 22%). */
        private val TRAILING_VAT_RATE = Regex("""\s*\d{1,2}(?:[,.]\d{1,2})?\s?%\s?[a-zA-Z]?$""")

        fun of(rawLine: String): PricedLine {
            val line = rawLine.trim()
            return parse(line) ?: parse(line.replace(TRAILING_VAT_LETTER, ""))
                ?: parse(line.replace(TRAILING_SPECKS, ""))
                ?: PricedLine(cleanDescription(line), hasPrice = false, price = null)
        }

        private fun parse(line: String): PricedLine? {
            val match = OcrText.TRAILING_PRICE.find(line) ?: return null
            val (sign, euros, cents) = match.destructured
            var descriptionEnd = match.range.first
            val price =
                if (euros.any { it.isDigit() }) {
                    OcrText.amount(sign.isNotEmpty(), euros, cents)
                } else {
                    // Letters that only look like digits belong to the description ("CREMO ,85").
                    descriptionEnd += sign.length + euros.length
                    null
                }
            val description = cleanDescription(line.substring(0, descriptionEnd))
            return PricedLine(description, hasPrice = true, price = price)
        }

        private fun cleanDescription(text: String): String = text.replace(TRAILING_VAT_RATE, "").trim()
    }
}
