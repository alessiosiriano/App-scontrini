package io.github.alessiosiriano.scontrini.core.receipt

import java.time.DateTimeException
import java.time.LocalDate
import java.time.LocalTime

/** Recognizes the store brand in the receipt header. */
internal object StoreFinder {
    /** Canonical brand names; each is matched against single header words, tolerating one OCR mistake. */
    private val BRANDS =
        listOf(
            "Lidl",
            "Coop",
            "Ipercoop",
            "Italmark",
            "Esselunga",
            "Conad",
            "Carrefour",
            "Eurospin",
            "Penny",
            "Aldi",
            "Despar",
            "Interspar",
            "Eurospar",
            "Pam",
            "Iper",
            "Tigros",
            "Famila",
            "Bennet",
            "Unes",
            "Crai",
            "Sigma",
            "Simply",
            "Auchan",
            "Tuodi",
            "Prix",
            "MD",
            "Todis",
            "Basko",
            "Iperal",
            "Pewex",
        )

    /** Only the first header lines name the store; later ones are addresses and VAT numbers. */
    private const val HEADER_LINES = 4

    fun find(header: List<String>): String? =
        header.take(HEADER_LINES).firstNotNullOfOrNull { line ->
            val words = OcrText.words(line)
            BRANDS.firstOrNull { brand ->
                val key = OcrText.words(brand).joinToString("")
                words.any { OcrText.looksLike(it, key) }
            }
        }
}

/** Finds the purchase date and time, printed as "02-11-2026 13:18" or "30/05/14 13-27". */
internal object DateFinder {
    private val DATE =
        Regex("""(?<!\d)(\d{2})[/.-]\s?(\d{2})[/.-]\s?(\d{4}|\d{2})(?!\d)(?:\D{0,6}?(\d{2})[:.-](\d{2})(?!\d))?""")

    private const val CENTURY = 2000
    private const val FIRST_TIME_GROUP = 4

    fun find(lines: List<String>): Pair<LocalDate, LocalTime?>? =
        lines.firstNotNullOfOrNull { line ->
            DATE.findAll(line).firstNotNullOfOrNull { match ->
                val (day, month, year) = match.destructured
                val (hour, minute) = match.groupValues.drop(FIRST_TIME_GROUP)
                val fullYear = year.toInt().let { if (year.length == 2) CENTURY + it else it }
                date(fullYear, month.toInt(), day.toInt())?.let { it to time(hour, minute) }
            }
        }

    /** Receipts are from this century: anything else is a phone number or a code ("TEL 06-12-2345"). */
    private val PLAUSIBLE_YEARS = 2000..2099

    private fun date(
        year: Int,
        month: Int,
        day: Int,
    ): LocalDate? =
        if (year !in PLAUSIBLE_YEARS) {
            null
        } else {
            try {
                LocalDate.of(year, month, day)
            } catch (_: DateTimeException) {
                null
            }
        }

    private fun time(
        hour: String,
        minute: String,
    ): LocalTime? =
        if (hour.isEmpty()) {
            null
        } else {
            try {
                LocalTime.of(hour.toInt(), minute.toInt())
            } catch (_: DateTimeException) {
                null
            }
        }
}
