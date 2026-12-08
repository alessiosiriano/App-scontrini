package io.github.alessiosiriano.scontrini.core.category

import io.github.alessiosiriano.scontrini.core.receipt.OcrText
import io.github.alessiosiriano.scontrini.core.receipt.WeighedRows
import java.text.Normalizer

/**
 * How a product line is recognised again on a later receipt: its words in upper case, with digits read as the
 * letters they resemble, accents and punctuation dropped, so that "MOZZ.FDL 125G" and "MOZZ FDL 125G" are the same
 * product.
 */
@JvmInline
value class ProductKey private constructor(
    val value: String,
) {
    val words: List<String> get() = if (value.isEmpty()) emptyList() else value.split(' ')

    /** True when [other] is the same text with at most one character read differently, for longer keys only. */
    fun isCloseTo(other: ProductKey): Boolean =
        value.length >= FUZZY_MIN_LENGTH && other.value.length >= FUZZY_MIN_LENGTH &&
            OcrText.editDistanceAtMostOne(value, other.value)

    override fun toString(): String = value

    companion object {
        /** Shorter keys must match exactly: one different letter would often be another product. */
        private const val FUZZY_MIN_LENGTH = 6

        fun of(description: String): ProductKey {
            // A scale row named by its weight ("1,130 kg × 1,00 €/kg") is no product: nothing to learn from it.
            if (WeighedRows.isRowName(description)) return ProductKey("")
            // "CAFFÈ" and "CAFFE'" are both "CAFFE": accents become plain letters before splitting into words.
            val plain = Normalizer.normalize(description, Normalizer.Form.NFD).replace(COMBINING_MARKS, "")
            return ProductKey(OcrText.words(plain).joinToString(" "))
        }

        private val COMBINING_MARKS = Regex("\\p{Mn}+")
    }
}
