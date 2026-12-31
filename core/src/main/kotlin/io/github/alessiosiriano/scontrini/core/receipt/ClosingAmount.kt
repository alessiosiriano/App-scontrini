package io.github.alessiosiriano.scontrini.core.receipt

import io.github.alessiosiriano.scontrini.core.EuroAmount

/** The total of a receipt whose word TOTALE cannot be read, so that it was taken for a product. */
internal object ClosingAmount {
    /**
     * The amount of the last item when it is what all the others add up to and its text is no name: that is the
     * total. Not when the word TOTALE was read further down, or what was paid is another amount.
     */
    fun find(
        section: ItemSection,
        footer: List<String>,
    ): EuroAmount? {
        val last = section.items.lastOrNull()?.takeIf { it.discounts.isEmpty() && it.quantity == null }
        val above = section.items.dropLast(1)
        val paid = listOfNotNull(footer.witness(LineKind::isAmountPaid), footer.witness(LineKind::isCardPayment))
        val readable =
            section.unreadableReceiptDiscounts == 0 &&
                section.items.all { it.price != null && it.unreadableDiscounts == 0 }
        val isTotal = readable && above.size >= MIN_ABOVE && last != null && mayBeTotal(last.description)
        val sum = (above.mapNotNull { it.paid } + section.receiptDiscounts).sumOf { it.cents }
        return last?.price?.takeIf { amount ->
            isTotal && amount.cents == sum && paid.all { it == amount } && footer.none(LineKind::containsTotal)
        }
    }

    /** No word at all ("J A. T.r"), or something like "TOTALE COMPLESSIVO". */
    private fun mayBeTotal(text: String): Boolean {
        val letters = OcrText.words(text).joinToString("")
        return !WORD.containsMatchIn(text) ||
            TOTAL_PHRASES.any { OcrText.editDistance(letters, it) <= it.length / LETTERS_PER_MISTAKE_CONFIRMED }
    }

    private val WORD = Regex("""\p{L}{3}""")
    private val TOTAL_PHRASES = listOf("TOTALE", "TOTALECOMPLESSIVO")

    /** More mistakes than in [LineKind.isTotal], because the sum confirms it. */
    private const val LETTERS_PER_MISTAKE_CONFIRMED = 3
    private const val MIN_ABOVE = 2
}
