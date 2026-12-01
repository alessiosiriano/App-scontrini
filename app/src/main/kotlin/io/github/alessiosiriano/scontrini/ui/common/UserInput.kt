package io.github.alessiosiriano.scontrini.ui.common

import io.github.alessiosiriano.scontrini.core.EuroAmount
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle

/** Reading what the user types in the correction forms. Blank means "not given"; anything else invalid is null. */
object UserInput {
    private val AMOUNT = Regex("""^(-?)(\d{1,7})(?:[,.](\d{1,2}))?$""")
    private const val CENTS_PER_EURO = 100L
    private const val TENS = 10L

    /** "1", "1,5", "1.50", "2,99 €" and "-0,50" are amounts; "abc" and "1,555" are not. */
    fun amount(text: String): EuroAmount? {
        val clean = text.replace("€", "").filterNot { it.isWhitespace() }
        val match = AMOUNT.matchEntire(clean) ?: return null
        val (sign, euros, decimals) = match.destructured
        val cents =
            when (decimals.length) {
                0 -> 0L
                1 -> decimals.toLong() * TENS
                else -> decimals.toLong()
            }
        val total = euros.toLong() * CENTS_PER_EURO + cents
        return EuroAmount(if (sign == "-") -total else total)
    }

    /** Amount typed as a positive number, used as a discount ("0,50" and "-0,50" are both a 0,50 € discount). */
    fun discount(text: String): EuroAmount? = amount(text)?.let { EuroAmount(-Math.absExact(it.cents)) }

    private val DATE = DateTimeFormatter.ofPattern("d/M/uuuu").withResolverStyle(ResolverStyle.STRICT)

    /** "20/11/2026" or "2/1/2026". */
    fun date(text: String): LocalDate? =
        try {
            LocalDate.parse(text.trim(), DATE)
        } catch (_: DateTimeParseException) {
            null
        }

    fun formatDate(date: LocalDate): String = DATE.format(date)

    /** A whole number of pieces, at least 1. */
    fun pieces(text: String): Int? = text.trim().toIntOrNull()?.takeIf { it >= 1 }
}
