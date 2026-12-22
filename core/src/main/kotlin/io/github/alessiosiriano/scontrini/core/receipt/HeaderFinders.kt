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

    /** Names of the same chain. */
    private val ALIASES = listOf("Coop" to "UNICOOP", "Coop" to "NOVACOOP", "Coop" to "SUPERCOOP")

    private val KEYS = BRANDS.map { it to OcrText.words(it).joinToString("") } + ALIASES

    /** The first lines name the store; below them are company names, addresses and numbers. */
    private const val NAME_LINES = 4

    /** Further down, where a logo or stray text pushed the name, only an exact brand counts ("TODI" is a town). */
    private const val HEADER_LINES = 8

    /** Long and unlike other words: two letters can be wrong. Not Eurospar, or "VIALE EUROPA" would be one. */
    private val TWO_MISTAKES = setOf("ITALMARK", "ESSELUNGA", "CARREFOUR")

    /** An address inside a shopping centre, which can have a supermarket's name. */
    private val SHOPPING_CENTRE = Regex("""\bC\s?\.\s?C\b|\bCENTRO\s+COMM""", RegexOption.IGNORE_CASE)

    fun find(header: List<String>): String? =
        header.take(HEADER_LINES).withIndex().firstNotNullOfOrNull { (index, line) ->
            if (index < NAME_LINES) {
                brandIn(line, exactOnly = false)
            } else {
                line.takeUnless(SHOPPING_CENTRE::containsMatchIn)?.let { brandIn(it, exactOnly = true) }
            }
        }

    /** The brand closest to a word of [line]. */
    private fun brandIn(
        line: String,
        exactOnly: Boolean,
    ): String? {
        val words = OcrText.words(line.replace(COOPERATIVE, " ")).map { it.replace("VV", "W") }
        // "PE WEX": a name split by the OCR.
        val joined = words.zipWithNext { a, b -> a + b }
        return KEYS
            .mapNotNull { (brand, key) ->
                val split = key.length >= MIN_SPLIT_BRAND && key in joined
                val mistakes = if (split) 0 else words.minOfOrNull { mistakes(it, key) }
                mistakes?.takeIf { it <= if (exactOnly) 0 else allowedMistakes(key) }?.let { brand to it }
            }.minByOrNull { it.second }
            ?.first
    }

    /** Between [word] and [key]; two only with the same last letter, or "ITALCAR" would be Italmark. */
    private fun mistakes(
        word: String,
        key: String,
    ): Int {
        val distance = OcrText.editDistance(word, key)
        return if (distance == 2 && word.last() != key.last()) distance + 1 else distance
    }

    private fun allowedMistakes(key: String): Int =
        when {
            key in TWO_MISTAKES -> 2
            key.length >= OcrText.FUZZY_MIN_LENGTH -> 1
            else -> 0
        }

    private const val MIN_SPLIT_BRAND = 5

    /** The legal form of many shops of other brands, not the Coop. */
    private val COOPERATIVE = Regex("""\bSOC(?:IET[AÀ]'?|\.)?\s*COOP\w*""", RegexOption.IGNORE_CASE)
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
