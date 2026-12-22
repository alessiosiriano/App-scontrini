package io.github.alessiosiriano.scontrini.core.receipt

/**
 * The shop's VAT number ("P.IVA 01234567897"): eleven digits printed on nearly every receipt, the same on all those
 * of one shop even when its name cannot be read.
 */
internal object VatNumber {
    private const val DIGIT = "[${OcrText.DIGIT_LIKE}]"
    private const val LENGTH = 11

    /** Fewer real digits than this is a word, not a number with a few digits read as letters. */
    private const val MIN_REAL_DIGITS = 8

    /** After its label: trusted even with a wrong digit. The label may lose its end ("PI02275930233"). */
    private val LABELLED =
        Regex("""(?i:P\W{0,2}I\W{0,2}V\W{0,2}A|\bP\W{0,2}I|\bIVA)\W{0,3}($DIGIT{$LENGTH})(?!$DIGIT)""")

    /** Anywhere else: only when its check digit is right. */
    private val PLAIN = Regex("""(?<!$DIGIT)$DIGIT{$LENGTH}(?!$DIGIT)""")

    /** The first number of [lines]; one with a misread digit ([isValid] is false) only if no line has a right one. */
    fun find(lines: List<String>): String? {
        val labelled = lines.mapNotNull { line -> LABELLED.find(line)?.let { digits(it.groupValues[1]) } }
        val plain = lines.flatMap { line -> PLAIN.findAll(line).mapNotNull { digits(it.value) } }
        return (labelled + plain).firstOrNull(::isValid) ?: labelled.firstOrNull()
    }

    private fun digits(text: String): String? =
        OcrText.toDigits(text).takeIf { text.count(Char::isDigit) >= MIN_REAL_DIGITS }

    /** Checks the last digit (Luhn) and the three before it, which are the code of the issuing office. */
    fun isValid(number: String): Boolean {
        if (number.length != LENGTH || !number.all(Char::isDigit)) return false
        val sum =
            number.mapIndexed { index, char ->
                val digit = char.digitToInt()
                if (index % 2 == 0) digit else (digit * 2).let { if (it > MAX_DIGIT) it - MAX_DIGIT else it }
            }
        val office = number.substring(OFFICE_START, LENGTH - 1).toInt()
        return sum.sum() % TEN == 0 && (office in PROVINCES || office in OTHER_OFFICES)
    }

    private const val MAX_DIGIT = 9
    private const val TEN = 10
    private const val OFFICE_START = 7
    private val PROVINCES = 1..100
    private val OTHER_OFFICES = setOf(120, 121, 888, 999)
}
